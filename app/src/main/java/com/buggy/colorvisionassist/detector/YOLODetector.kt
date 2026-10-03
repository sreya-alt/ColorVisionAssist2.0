package com.buggy.colorvisionassist.detector

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.util.Log
import com.buggy.colorvisionassist.model.Detection
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min

class YOLODetector(
    private val context: Context,
    private val confidenceThreshold: Float = 0.25f,
    private val iouThreshold: Float = 0.45f
) {

    companion object {
        private const val TAG = "YOLODetector"

        private const val INPUT_SIZE = 512

        private val LABELS = listOf(
            "ishihara_plate",
            "laptop_screen"
        )
    }

    private val interpreter: Interpreter

    init {
        interpreter = Interpreter(
            loadModelFile(context, "best.tflite")
        )

        Log.d(TAG, "YOLO model loaded")

        val inputTensor = interpreter.getInputTensor(0)
        val outputTensor = interpreter.getOutputTensor(0)

        Log.d(
            TAG,
            "Input shape: ${inputTensor.shape().contentToString()}"
        )

        Log.d(
            TAG,
            "Input type: ${inputTensor.dataType()}"
        )

        Log.d(
            TAG,
            "Output shape: ${outputTensor.shape().contentToString()}"
        )

        Log.d(
            TAG,
            "Output type: ${outputTensor.dataType()}"
        )
    }

    fun detect(bitmap: Bitmap): List<Detection> {

        val inputBuffer = preprocess(bitmap)

        val outputTensor = interpreter.getOutputTensor(0)
        val outputShape = outputTensor.shape()

        Log.d(
            TAG,
            "Running inference. Output shape=${outputShape.contentToString()}"
        )

        /*
         * YOLO11 TFLite output is normally:
         *
         * [1, 6, 5376]
         *
         * where:
         *
         * 0 = x
         * 1 = y
         * 2 = width
         * 3 = height
         * 4... = class scores
         *
         * Your model has 2 classes, so there are 6 values.
         */

        val output = Array(
            outputShape[0]
        ) {
            Array(
                outputShape[1]
            ) {
                FloatArray(outputShape[2])
            }
        }

        interpreter.run(inputBuffer, output)

        return decodeOutput(
            output,
            bitmap.width,
            bitmap.height
        )
    }

    private fun preprocess(bitmap: Bitmap): ByteBuffer {

        val resized = Bitmap.createScaledBitmap(
            bitmap,
            INPUT_SIZE,
            INPUT_SIZE,
            true
        )

        val inputBuffer = ByteBuffer.allocateDirect(
            1 *
                    INPUT_SIZE *
                    INPUT_SIZE *
                    3 *
                    4
        )

        inputBuffer.order(ByteOrder.nativeOrder())

        val pixels = IntArray(
            INPUT_SIZE * INPUT_SIZE
        )

        resized.getPixels(
            pixels,
            0,
            INPUT_SIZE,
            0,
            0,
            INPUT_SIZE,
            INPUT_SIZE
        )

        for (pixel in pixels) {

            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF

            inputBuffer.putFloat(r / 255.0f)
            inputBuffer.putFloat(g / 255.0f)
            inputBuffer.putFloat(b / 255.0f)
        }

        inputBuffer.rewind()

        return inputBuffer
    }

    private fun decodeOutput(
        output: Array<Array<FloatArray>>,
        originalWidth: Int,
        originalHeight: Int
    ): List<Detection> {

        val detections = mutableListOf<Detection>()

        val numPredictions = output[0][0].size

        for (prediction in 0 until numPredictions) {

            // YOLO output coordinates are normalized from 0.0 to 1.0
            val xCenter = output[0][0][prediction]
            val yCenter = output[0][1][prediction]
            val width = output[0][2][prediction]
            val height = output[0][3][prediction]

            var bestClass = -1
            var bestScore = 0f

            for (classIndex in LABELS.indices) {
                val score = output[0][4 + classIndex][prediction]

                if (score > bestScore) {
                    bestScore = score
                    bestClass = classIndex
                }
            }

            if (bestClass == -1) continue
            if (bestScore < confidenceThreshold) continue

            // Convert normalized coordinates to original bitmap coordinates
            val centerX = xCenter * originalWidth
            val centerY = yCenter * originalHeight
            val boxWidth = width * originalWidth
            val boxHeight = height * originalHeight

            val left = centerX - boxWidth / 2f
            val top = centerY - boxHeight / 2f
            val right = centerX + boxWidth / 2f
            val bottom = centerY + boxHeight / 2f

            val box = RectF(
                max(0f, left),
                max(0f, top),
                min(originalWidth.toFloat(), right),
                min(originalHeight.toFloat(), bottom)
            )

            if (box.width() <= 4f || box.height() <= 4f) continue

            detections.add(
                Detection(
                    classId = bestClass,
                    label = LABELS[bestClass],
                    confidence = bestScore,
                    boundingBox = box
                )
            )
        }

        return nonMaximumSuppression(detections)
    }

    private fun nonMaximumSuppression(
        detections: List<Detection>
    ): List<Detection> {

        val sorted =
            detections.sortedByDescending {
                it.confidence
            }.toMutableList()

        val selected = mutableListOf<Detection>()

        while (sorted.isNotEmpty()) {

            val current = sorted.removeAt(0)

            selected.add(current)

            val iterator = sorted.iterator()

            while (iterator.hasNext()) {

                val candidate = iterator.next()

                if (
                    current.classId == candidate.classId &&
                    calculateIoU(
                        current.boundingBox,
                        candidate.boundingBox
                    ) > iouThreshold
                ) {
                    iterator.remove()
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

        if (right <= left || bottom <= top) {
            return 0f
        }

        val intersection =
            (right - left) * (bottom - top)

        val areaA =
            a.width() * a.height()

        val areaB =
            b.width() * b.height()

        return intersection /
                (areaA + areaB - intersection)
    }

    fun close() {
        interpreter.close()
    }

    private fun loadModelFile(
        context: Context,
        modelName: String
    ): ByteBuffer {

        val fileDescriptor =
            context.assets.openFd(modelName)

        val inputStream =
            FileInputStream(fileDescriptor.fileDescriptor)

        val fileChannel =
            inputStream.channel

        return fileChannel.map(
            FileChannel.MapMode.READ_ONLY,
            fileDescriptor.startOffset,
            fileDescriptor.declaredLength
        )
    }
}