package com.buggy.colorvisionassist.detector

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import com.buggy.colorvisionassist.model.Detection
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.DataType
import org.tensorflow.lite.gpu.GpuDelegate
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class YOLODetector(
    private val context: Context,
    private val confidenceThreshold: Float = 0.50f,
    private val iouThreshold: Float = 0.45f
) {

    companion object {

        private const val TAG = "YOLODetector"

        private const val INPUT_SIZE = 512

        private const val STRIDE = 32

        private const val PIXEL_COUNT =
            INPUT_SIZE * INPUT_SIZE

        private const val NUM_PREDICTIONS = 5376

        private const val NUM_THREADS = 4

        private const val LOG_INTERVAL = 30

        private val LABELS = listOf(
            "ishihara_plate",
            "laptop_screen"
        )

        private val PADDING_COLOR =
            Color.rgb(114, 114, 114)
    }

    private var interpreter: Interpreter? = null
    private var gpuDelegate: GpuDelegate? = null
    private var backend = "UNINITIALIZED"
    private var ownerThread: Thread? = null
    private val preferGpu = true

    // Reusable native input buffer.

    private val inputBuffer =
        ByteBuffer.allocateDirect(
            PIXEL_COUNT * 3 * 4
        ).order(ByteOrder.nativeOrder())

    // Float view for bulk transfer.

    private val inputFloatBuffer =
        inputBuffer.asFloatBuffer()

    // Reusable NCHW input array.

    private val inputValues =
        FloatArray(PIXEL_COUNT * 3)

    // Precomputed RGB normalization.

    private val normalizationTable =
        FloatArray(256) { value ->
            value / 255.0f
        }

    private val pixels =
        IntArray(PIXEL_COUNT)

    private val output = Array(1) {
        Array(6) {
            FloatArray(NUM_PREDICTIONS)
        }
    }

    private val inputBitmap =
        Bitmap.createBitmap(
            INPUT_SIZE,
            INPUT_SIZE,
            Bitmap.Config.ARGB_8888
        )

    private val inputCanvas =
        Canvas(inputBitmap)

    private val paint =
        Paint(Paint.FILTER_BITMAP_FLAG)

    // Reusable destination rectangles.

    private val rectangularDestination =
        RectF()

    private val finalDestination =
        RectF(
            0f,
            0f,
            INPUT_SIZE.toFloat(),
            INPUT_SIZE.toFloat()
        )

    private var rectangularBitmap: Bitmap? = null

    private var rectangularCanvas: Canvas? = null

    private var frameCount = 0

    private var closed = false

    // Performance statistics.

    private var sampleCount = 0

    private var preprocessingSum = 0.0

    private var inferenceSum = 0.0

    private var decodingSum = 0.0

    private var totalSum = 0.0

    private var pixelConversionSum = 0.0

    private var lastPixelConversionTime = 0.0

    private data class LetterboxInfo(
        val scaleX: Float,
        val scaleY: Float,
        val padX: Float,
        val padY: Float,
        val rectangularWidth: Int,
        val rectangularHeight: Int
    )

    private fun createInterpreter(useGpu: Boolean): Interpreter {
        var candidate: Interpreter? = null
        var delegate: GpuDelegate? = null
        try {
            val options = Interpreter.Options().apply {
                setNumThreads(NUM_THREADS)
                setUseXNNPACK(!useGpu)
            }
            if (useGpu) {
                delegate = GpuDelegate()
                options.addDelegate(delegate)
            }
            val model = Interpreter(loadModelFile(context, "best.tflite"), options)
            candidate = model
            model.allocateTensors()
            require(model.getInputTensor(0).shape().contentEquals(intArrayOf(1, 3, 512, 512)))
            require(model.getOutputTensor(0).shape().contentEquals(intArrayOf(1, 6, 5376)))
            require(model.getInputTensor(0).dataType() == DataType.FLOAT32)
            require(model.getOutputTensor(0).dataType() == DataType.FLOAT32)
            gpuDelegate = delegate
            backend = if (useGpu) "GPU_DELEGATE" else "CPU_XNNPACK"
            Log.d(TAG, "MODEL_READY_V3 | Backend: $backend | Thread: ${Thread.currentThread().name} | Input: [1, 3, 512, 512] | Output: [1, 6, 5376] | Precision: FLOAT32")
            return model
        } catch (e: Throwable) {
            try { candidate?.close() } finally { delegate?.close() }
            throw e
        }
    }

    private fun ensureInterpreter(): Interpreter {
        val thread = Thread.currentThread()
        check(ownerThread == null || ownerThread === thread) { "Detector thread changed" }
        ownerThread = thread
        interpreter?.let { return it }
        val model = if (preferGpu) {
            try {
                createInterpreter(true)
            } catch (e: Exception) {
                Log.w(TAG, "GPU_INIT_FAILED_V3 | Falling back to CPU", e)
                createInterpreter(false)
            } catch (e: LinkageError) {
                Log.w(TAG, "GPU_INIT_FAILED_V3 | Native library unavailable", e)
                createInterpreter(false)
            }
        } else createInterpreter(false)
        interpreter = model
        return model
    }

    private fun releaseInterpreter() {
        try {
            interpreter?.close()
        } finally {
            interpreter = null
            try { gpuDelegate?.close() } finally { gpuDelegate = null }
        }
    }

    private fun runInference() {
        val model = ensureInterpreter()
        inputBuffer.rewind()
        try {
            model.run(inputBuffer, output)
        } catch (e: Exception) {
            if (backend != "GPU_DELEGATE") throw e
            Log.w(TAG, "GPU_RUN_FAILED_V3 | Falling back to CPU", e)
            releaseInterpreter()
            interpreter = createInterpreter(false)
            frameCount = 0
            sampleCount = 0
            preprocessingSum = 0.0
            inferenceSum = 0.0
            decodingSum = 0.0
            totalSum = 0.0
            pixelConversionSum = 0.0
            inputBuffer.rewind()
            requireNotNull(interpreter).run(inputBuffer, output)
        }
    }

    @Synchronized
    fun detect(bitmap: Bitmap): List<Detection> {

        if (closed || bitmap.isRecycled) {
            return emptyList()
        }

        ensureInterpreter()
        val startTime = System.nanoTime()

        // STEP 1: Preprocessing.

        val letterbox = preprocess(bitmap)

        val preprocessingTime =
            (System.nanoTime() - startTime) /
                    1_000_000.0

        // STEP 2: Model inference.

        val inferenceStart = System.nanoTime()

        runInference()

        val inferenceTime =
            (System.nanoTime() - inferenceStart) /
                    1_000_000.0

        // STEP 3: Decode model predictions.

        val decodingStart = System.nanoTime()

        val detections = decodeOutput(
            output,
            bitmap.width,
            bitmap.height,
            letterbox
        )

        val decodingTime =
            (System.nanoTime() - decodingStart) /
                    1_000_000.0

        val totalTime =
            (System.nanoTime() - startTime) /
                    1_000_000.0

        frameCount++

        // Exclude the first five warm-up frames
        // from the average performance statistics.

        if (frameCount > 5) {

            sampleCount++

            preprocessingSum += preprocessingTime

            inferenceSum += inferenceTime

            decodingSum += decodingTime

            totalSum += totalTime

            pixelConversionSum +=
                lastPixelConversionTime
        }

        if (frameCount % LOG_INTERVAL == 1) {

            val strongest =
                detections.maxByOrNull {
                    it.confidence
                }

            Log.d(
                TAG,
                "RECTANGULAR_CHECK_V3 | " +
                        "Original: ${bitmap.width}x${bitmap.height} | " +
                        "Intermediate: " +
                        "${letterbox.rectangularWidth}x" +
                        "${letterbox.rectangularHeight} | " +
                        "Final: ${INPUT_SIZE}x${INPUT_SIZE} | " +
                        "ScaleX: ${letterbox.scaleX} | " +
                        "ScaleY: ${letterbox.scaleY} | " +
                        "PadX: ${letterbox.padX} | " +
                        "PadY: ${letterbox.padY}"
            )

            Log.d(
                TAG,
                "YOLO_V3_RESULT | " +
                        "Format: NCHW | " +
                        "Mode: RECTANGULAR | " +
                        "Backend: $backend | CPU threads: $NUM_THREADS | " +
                        "Detections: ${detections.size} | " +
                        "Best object: " +
                        "${strongest?.label ?: "None"} | " +
                        "Confidence: " +
                        "${strongest?.confidence ?: 0f} | " +
                        "Box: ${strongest?.boundingBox} | " +
                        "Preprocessing: $preprocessingTime ms | " +
                        "Pixel conversion: $lastPixelConversionTime ms | " +
                        "Inference: $inferenceTime ms | " +
                        "Decoding: $decodingTime ms | " +
                        "Total: $totalTime ms"
            )
        }

        if (sampleCount >= LOG_INTERVAL) {

            logAveragePerformance()
        }

        return detections
    }

    private fun preprocess(
        bitmap: Bitmap
    ): LetterboxInfo {

        val originalWidth = bitmap.width

        val originalHeight = bitmap.height

        // STEP 1:
        // Preserve original aspect ratio.

        val scale = min(
            INPUT_SIZE.toFloat() / originalWidth,
            INPUT_SIZE.toFloat() / originalHeight
        )

        val resizedWidth =
            (originalWidth * scale)
                .roundToInt()
                .coerceIn(1, INPUT_SIZE)

        val resizedHeight =
            (originalHeight * scale)
                .roundToInt()
                .coerceIn(1, INPUT_SIZE)

        // STEP 2:
        // Minimum rectangular padding.
        // Preserve the original V1 geometry.

        val dw =
            (INPUT_SIZE - resizedWidth) % STRIDE

        val dh =
            (INPUT_SIZE - resizedHeight) % STRIDE

        val left = dw / 2

        val right = dw - left

        val top = dh / 2

        val bottom = dh - top

        val rectangularWidth =
            resizedWidth + left + right

        val rectangularHeight =
            resizedHeight + top + bottom

        // STEP 3:
        // Reuse intermediate bitmap.

        val existingBitmap = rectangularBitmap

        if (
            existingBitmap == null ||
            existingBitmap.width != rectangularWidth ||
            existingBitmap.height != rectangularHeight
        ) {

            rectangularCanvas = null

            existingBitmap?.recycle()

            rectangularBitmap =
                Bitmap.createBitmap(
                    rectangularWidth,
                    rectangularHeight,
                    Bitmap.Config.ARGB_8888
                )

            rectangularCanvas =
                Canvas(
                    requireNotNull(rectangularBitmap)
                )
        }

        val intermediateBitmap =
            requireNotNull(rectangularBitmap)

        val intermediateCanvas =
            requireNotNull(rectangularCanvas)

        intermediateCanvas.drawColor(
            PADDING_COLOR
        )

        // Reuse rectangle instead of allocating
        // a new RectF for every frame.

        rectangularDestination.set(
            left.toFloat(),
            top.toFloat(),
            (left + resizedWidth).toFloat(),
            (top + resizedHeight).toFloat()
        )

        intermediateCanvas.drawBitmap(
            bitmap,
            null,
            rectangularDestination,
            paint
        )

        // STEP 4:
        // Preserve the second resizing stage.

        inputCanvas.drawColor(
            PADDING_COLOR
        )

        inputCanvas.drawBitmap(
            intermediateBitmap,
            null,
            finalDestination,
            paint
        )

        // STEP 5:
        // Optimized RGB-to-NCHW conversion.

        val conversionStart = System.nanoTime()

        inputBitmap.getPixels(
            pixels,
            0,
            INPUT_SIZE,
            0,
            0,
            INPUT_SIZE,
            INPUT_SIZE
        )

        val greenOffset = PIXEL_COUNT

        val blueOffset = PIXEL_COUNT * 2

        val normalized = normalizationTable

        val values = inputValues

        // Extract all three channels in one loop.
        //
        // NCHW layout:
        // [all R][all G][all B]

        for (i in 0 until PIXEL_COUNT) {

            val pixel = pixels[i]

            val r = (pixel ushr 16) and 0xFF

            val g = (pixel ushr 8) and 0xFF

            val b = pixel and 0xFF

            values[i] =
                normalized[r]

            values[greenOffset + i] =
                normalized[g]

            values[blueOffset + i] =
                normalized[b]
        }

        // Transfer all float values in one
        // bulk operation.

        inputFloatBuffer.clear()

        inputFloatBuffer.put(values)

        inputBuffer.rewind()

        lastPixelConversionTime =
            (System.nanoTime() - conversionStart) /
                    1_000_000.0

        // STEP 6:
        // Preserve inverse coordinate mapping.

        val fx =
            INPUT_SIZE.toFloat() /
                    rectangularWidth

        val fy =
            INPUT_SIZE.toFloat() /
                    rectangularHeight

        return LetterboxInfo(

            scaleX =
                (resizedWidth.toFloat() /
                        originalWidth) * fx,

            scaleY =
                (resizedHeight.toFloat() /
                        originalHeight) * fy,

            padX = left * fx,

            padY = top * fy,

            rectangularWidth = rectangularWidth,

            rectangularHeight = rectangularHeight
        )
    }

    private fun decodeOutput(
        output: Array<Array<FloatArray>>,
        originalWidth: Int,
        originalHeight: Int,
        letterbox: LetterboxInfo
    ): List<Detection> {

        val detections =
            mutableListOf<Detection>()

        val predictions = output[0]

        val xValues = predictions[0]

        val yValues = predictions[1]

        val widthValues = predictions[2]

        val heightValues = predictions[3]

        val ishiharaScores = predictions[4]

        val laptopScores = predictions[5]

        val frameWidth = originalWidth.toFloat()

        val frameHeight = originalHeight.toFloat()

        for (prediction in 0 until NUM_PREDICTIONS) {

            var bestClass = -1

            var bestScore = 0f

            // Class 0: Ishihara plate.

            val ishiharaScore =
                ishiharaScores[prediction]

            if (
                ishiharaScore.isFinite() &&
                ishiharaScore > bestScore
            ) {

                bestClass = 0

                bestScore = ishiharaScore
            }

            // Class 1: Laptop screen.

            val laptopScore =
                laptopScores[prediction]

            if (
                laptopScore.isFinite() &&
                laptopScore > bestScore
            ) {

                bestClass = 1

                bestScore = laptopScore
            }

            if (
                bestClass == -1 ||
                bestScore < confidenceThreshold
            ) {
                continue
            }

            // Convert normalized coordinates
            // to model input pixel coordinates.

            val centerX =
                xValues[prediction] * INPUT_SIZE

            val centerY =
                yValues[prediction] * INPUT_SIZE

            val boxWidth =
                widthValues[prediction] * INPUT_SIZE

            val boxHeight =
                heightValues[prediction] * INPUT_SIZE

            if (
                !centerX.isFinite() ||
                !centerY.isFinite() ||
                !boxWidth.isFinite() ||
                !boxHeight.isFinite() ||
                boxWidth <= 0f ||
                boxHeight <= 0f
            ) {
                continue
            }

            // Reverse rectangular preprocessing.

            val left =
                (
                        centerX -
                                boxWidth / 2f -
                                letterbox.padX
                        ) / letterbox.scaleX

            val top =
                (
                        centerY -
                                boxHeight / 2f -
                                letterbox.padY
                        ) / letterbox.scaleY

            val right =
                (
                        centerX +
                                boxWidth / 2f -
                                letterbox.padX
                        ) / letterbox.scaleX

            val bottom =
                (
                        centerY +
                                boxHeight / 2f -
                                letterbox.padY
                        ) / letterbox.scaleY

            val box = RectF(

                left.coerceIn(
                    0f,
                    frameWidth
                ),

                top.coerceIn(
                    0f,
                    frameHeight
                ),

                right.coerceIn(
                    0f,
                    frameWidth
                ),

                bottom.coerceIn(
                    0f,
                    frameHeight
                )
            )

            if (
                box.width() <= 4f ||
                box.height() <= 4f
            ) {
                continue
            }

            detections.add(
                Detection(
                    classId = bestClass,
                    label = LABELS[bestClass],
                    confidence = bestScore,
                    boundingBox = box
                )
            )
        }

        return nonMaximumSuppression(
            detections
        )
    }

    private fun nonMaximumSuppression(
        detections: List<Detection>
    ): List<Detection> {

        // Avoid unnecessary sorting for
        // empty or single-detection results.

        if (detections.size <= 1) {
            return detections
        }

        val sorted =
            detections.sortedByDescending {
                it.confidence
            }

        val suppressed =
            BooleanArray(sorted.size)

        val selected =
            mutableListOf<Detection>()

        for (i in sorted.indices) {

            if (suppressed[i]) {
                continue
            }

            val current = sorted[i]

            selected.add(current)

            for (j in i + 1 until sorted.size) {

                if (suppressed[j]) {
                    continue
                }

                val candidate = sorted[j]

                if (
                    current.classId ==
                    candidate.classId &&

                    calculateIoU(
                        current.boundingBox,
                        candidate.boundingBox
                    ) > iouThreshold
                ) {

                    suppressed[j] = true
                }
            }
        }

        return selected
    }

    private fun calculateIoU(
        a: RectF,
        b: RectF
    ): Float {

        val left = max(a.left, b.left)

        val top = max(a.top, b.top)

        val right = min(a.right, b.right)

        val bottom = min(a.bottom, b.bottom)

        if (
            right <= left ||
            bottom <= top
        ) {
            return 0f
        }

        val intersection =
            (right - left) * (bottom - top)

        val areaA =
            a.width() * a.height()

        val areaB =
            b.width() * b.height()

        val union =
            areaA + areaB - intersection

        return if (union > 0f) {

            intersection / union

        } else {

            0f
        }
    }

    private fun logAveragePerformance() {

        if (sampleCount == 0) {
            return
        }

        val averagePreprocessing =
            preprocessingSum / sampleCount

        val averageInference =
            inferenceSum / sampleCount

        val averageDecoding =
            decodingSum / sampleCount

        val averageTotal =
            totalSum / sampleCount

        val averagePixelConversion =
            pixelConversionSum / sampleCount

        val estimatedFPS =
            if (averageTotal > 0.0) {
                1000.0 / averageTotal
            } else {
                0.0
            }

        Log.d(
            TAG,
            "YOLO_V3_AVERAGE | " +
                    "Samples: $sampleCount | " +
                    "Backend: $backend | CPU threads: $NUM_THREADS | " +
                    "Avg preprocessing: $averagePreprocessing ms | " +
                    "Avg pixel conversion: $averagePixelConversion ms | " +
                    "Avg inference: $averageInference ms | " +
                    "Avg decoding: $averageDecoding ms | " +
                    "Avg total: $averageTotal ms | " +
                    "Detector FPS: $estimatedFPS"
        )

        // Reset statistics for the next
        // 30-frame measurement window.

        sampleCount = 0

        preprocessingSum = 0.0

        inferenceSum = 0.0

        decodingSum = 0.0

        totalSum = 0.0

        pixelConversionSum = 0.0
    }

    @Synchronized
    fun close() {

        if (closed) {
            return
        }

        closed = true

        check(ownerThread == null || ownerThread === Thread.currentThread()) { "Detector must close on its inference thread" }
        releaseInterpreter()

        rectangularCanvas = null

        rectangularBitmap?.recycle()

        rectangularBitmap = null

        inputBitmap.recycle()
    }

    private fun loadModelFile(
        context: Context,
        modelName: String
    ): ByteBuffer {

        return context.assets.openFd(
            modelName
        ).use { descriptor ->

            FileInputStream(
                descriptor.fileDescriptor
            ).use { inputStream ->

                inputStream.channel.map(
                    FileChannel.MapMode.READ_ONLY,
                    descriptor.startOffset,
                    descriptor.declaredLength
                )
            }
        }
    }
}
