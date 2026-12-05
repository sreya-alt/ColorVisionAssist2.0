
package com.buggy.colorvisionassist.processing

import android.graphics.Bitmap
import android.util.Log
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

class Daltonizer {

    companion object {

        private const val TAG = "Daltonizer"

        private const val LEVELS = 64

        private const val TABLE_SIZE =
            LEVELS * LEVELS * LEVELS

        private const val MAX_GAIN = 3.5f

        private const val GAMMA_LEVELS = 65536

        private const val GAMMA_MAX =
            GAMMA_LEVELS - 1

        private const val LOG_INTERVAL = 30

        // Rec.709 linear RGB luminance coefficients.

        private const val WR = 0.2126f
        private const val WG = 0.7152f
        private const val WB = 0.0722f
    }

    // Reusable colour correction tables.

    private val redTable =
        FloatArray(TABLE_SIZE)

    private val greenTable =
        FloatArray(TABLE_SIZE)

    private val blueTable =
        FloatArray(TABLE_SIZE)

    private var previousStrength = -1f

    private var pixelBuffer = IntArray(0)

    private var frameCount = 0

    // Performance statistics.

    private var sampleCount = 0

    private var processingSum = 0.0

    private var pixelCountSum = 0L

    private var minimumTime =
        Double.POSITIVE_INFINITY

    private var maximumTime = 0.0

    // Convert 8-bit sRGB to linear RGB.

    private val linearTable =
        FloatArray(256) { value ->

            srgbToLinear(value / 255f)
        }

    // Precompute linear RGB values for
    // the 64-level colour correction table.

    private val levelLinearTable =
        FloatArray(LEVELS) { value ->

            srgbToLinear(
                value.toFloat() / (LEVELS - 1)
            )
        }

    // Precompute colour table coordinates.

    private val quantizationTable =
        IntArray(256) { value ->

            (value * (LEVELS - 1) + 127) / 255
        }

    // Precompute red and green table offsets.

    private val redIndexTable =
        IntArray(256) { value ->

            quantizationTable[value] *
                    LEVELS * LEVELS
        }

    private val greenIndexTable =
        IntArray(256) { value ->

            quantizationTable[value] * LEVELS
        }

    // Precompute adaptive colour protection.

    private val colourWeightTable =
        FloatArray(256) { chroma ->

            ((chroma - 6f) / 30f)
                .coerceIn(0f, 1f)
        }

    // Precompute brightness protection.

    private val brightnessWeightTable =
        FloatArray(256) { brightness ->

            ((brightness - 10f) / 35f)
                .coerceIn(0f, 1f)
        }

    // Fast inverse gamma lookup table.
    //
    // Maps linear RGB directly to 8-bit sRGB.

    private val gammaTable =
        IntArray(GAMMA_LEVELS)

    private var gammaTableReady = false

    private fun srgbToLinear(
        value: Float
    ): Float {

        return if (value <= 0.04045f) {

            value / 12.92f

        } else {

            ((value + 0.055f) / 1.055f)
                .pow(2.4f)
        }
    }

    private fun linearToSrgb(
        value: Float
    ): Float {

        val safeValue =
            value.coerceIn(0f, 1f)

        return if (safeValue <= 0.0031308f) {

            12.92f * safeValue

        } else {

            1.055f *
                    safeValue.pow(1f / 2.4f) -
                    0.055f
        }
    }

    private fun initializeGammaTable() {

        if (gammaTableReady) {
            return
        }

        val startTime = System.nanoTime()

        for (i in 0 until GAMMA_LEVELS) {

            val linearValue =
                i.toFloat() / GAMMA_MAX

            gammaTable[i] =
                (linearToSrgb(linearValue) * 255f)
                    .roundToInt()
                    .coerceIn(0, 255)
        }

        gammaTableReady = true

        val elapsedMs =
            (System.nanoTime() - startTime) /
                    1_000_000.0

        Log.d(
            TAG,
            "GAMMA_READY_V4 | " +
                    "Entries: $GAMMA_LEVELS | " +
                    "Build time: $elapsedMs ms"
        )
    }

    // Fast gamma conversion.
    // No pow() operation inside the pixel loop.

    private fun fastLinearToRgb(
        value: Float
    ): Int {

        val safeValue =
            value.coerceIn(0f, 1f)

        val index =
            (safeValue * GAMMA_MAX + 0.5f)
                .toInt()
                .coerceIn(0, GAMMA_MAX)

        return gammaTable[index]
    }

    private fun updateLookupTables(
        strength: Float
    ) {

        if (strength == previousStrength) {
            return
        }

        val startTime = System.nanoTime()

        val gain = MAX_GAIN * strength

        var index = 0

        for (ri in 0 until LEVELS) {

            val linearR =
                levelLinearTable[ri]

            for (gi in 0 until LEVELS) {

                val linearG =
                    levelLinearTable[gi]

                for (bi in 0 until LEVELS) {

                    val linearB =
                        levelLinearTable[bi]

                    // RGB to LMS conversion.
                    // Same coefficients as V3.

                    val l =
                        17.8824f * linearR +
                                43.5161f * linearG +
                                4.11935f * linearB

                    val m =
                        3.45565f * linearR +
                                27.1554f * linearG +
                                3.86714f * linearB

                    val s =
                        0.0299566f * linearR +
                                0.184309f * linearG +
                                1.46709f * linearB

                    // Protanopia approximation.

                    val simulatedL =
                        2.02344f * m -
                                2.52581f * s

                    // Lost colour information.

                    val errorL =
                        l - simulatedL

                    val redError =
                        0.08094445f * errorL

                    // Preserve V3 redistribution weights.

                    var deltaR = 0f

                    var deltaG =
                        -0.10f * gain * redError

                    var deltaB =
                        1.50f * gain * redError

                    // Preserve original linear luminance.

                    val luminanceChange =
                        WR * deltaR +
                                WG * deltaG +
                                WB * deltaB

                    deltaR -= luminanceChange

                    deltaG -= luminanceChange

                    deltaB -= luminanceChange

                    redTable[index] = deltaR

                    greenTable[index] = deltaG

                    blueTable[index] = deltaB

                    index++
                }
            }
        }

        previousStrength = strength

        val elapsedMs =
            (System.nanoTime() - startTime) /
                    1_000_000.0

        Log.d(
            TAG,
            "LUT_READY_V4 | " +
                    "Entries: $TABLE_SIZE | " +
                    "Strength: $strength | " +
                    "Gain: $gain | " +
                    "Build time: $elapsedMs ms"
        )
    }

    private fun gamutScale(
        value: Float,
        delta: Float
    ): Float {

        return when {

            delta > 0f ->
                (1f - value) / delta

            delta < 0f ->
                value / -delta

            else -> 1f
        }
    }

    @Synchronized
    fun enhance(
        bitmap: Bitmap,
        strength: Float = 0.5f
    ): Bitmap {

        val startTime = System.nanoTime()

        val safeStrength =
            if (strength.isFinite()) {

                strength.coerceIn(0f, 1f)

            } else {

                0f
            }

        // Zero strength preserves the original image.

        if (safeStrength == 0f) {
            return bitmap
        }

        val requiresInitialization =
            !gammaTableReady ||
                    safeStrength != previousStrength

        // Initialize only when required.

        initializeGammaTable()

        updateLookupTables(safeStrength)

        val initializationTime =
            (System.nanoTime() - startTime) /
                    1_000_000.0

        val processingStart = System.nanoTime()

        val width = bitmap.width

        val height = bitmap.height

        val pixelCount = width * height

        // Reuse the pixel buffer.

        if (pixelBuffer.size < pixelCount) {

            pixelBuffer = IntArray(pixelCount)
        }

        bitmap.getPixels(
            pixelBuffer,
            0,
            width,
            0,
            0,
            width,
            height
        )

        frameCount++

        val shouldLog =
            frameCount % LOG_INTERVAL == 1

        var changedPixels = 0

        var significantPixels = 0

        var protectedPixels = 0

        var limitedPixels = 0

        var totalDifference = 0L

        var maximumDifference = 0

        var luminanceError = 0.0

        val centerIndex =
            (height / 2) * width + width / 2

        val originalCenter =
            pixelBuffer[centerIndex]

        val pixelLoopStart = System.nanoTime()

        for (i in 0 until pixelCount) {

            val pixel = pixelBuffer[i]

            val alpha =
                pixel and 0xFF000000.toInt()

            val r =
                (pixel ushr 16) and 0xFF

            val g =
                (pixel ushr 8) and 0xFF

            val b =
                pixel and 0xFF

            val maximum = maxOf(r, g, b)

            val minimum = minOf(r, g, b)

            val chroma = maximum - minimum

            // Preserve black, white and near-grey pixels.

            if (chroma <= 6 || maximum <= 10) {

                if (shouldLog) {
                    protectedPixels++
                }

                continue
            }

            val linearR = linearTable[r]

            val linearG = linearTable[g]

            val linearB = linearTable[b]

            // Optimized 3D lookup table indexing.
            // No repeated quantization arithmetic.

            val index =
                redIndexTable[r] +
                        greenIndexTable[g] +
                        quantizationTable[b]

            // Optimized adaptive colour protection.

            val adaptiveWeight =
                colourWeightTable[chroma] *
                        brightnessWeightTable[maximum]

            val deltaR =
                redTable[index] * adaptiveWeight

            val deltaG =
                greenTable[index] * adaptiveWeight

            val deltaB =
                blueTable[index] * adaptiveWeight

            // Preserve V3 gamut protection.

            var scale = 1f

            scale = min(
                scale,
                gamutScale(linearR, deltaR)
            )

            scale = min(
                scale,
                gamutScale(linearG, deltaG)
            )

            scale = min(
                scale,
                gamutScale(linearB, deltaB)
            )

            scale =
                scale.coerceIn(0f, 1f)

            val correctedR =
                linearR + deltaR * scale

            val correctedG =
                linearG + deltaG * scale

            val correctedB =
                linearB + deltaB * scale

            // Fast inverse gamma conversion.

            val finalR =
                fastLinearToRgb(correctedR)

            val finalG =
                fastLinearToRgb(correctedG)

            val finalB =
                fastLinearToRgb(correctedB)

            // Detailed diagnostics only once
            // every 30 enhanced frames.

            if (shouldLog) {

                val difference =
                    abs(finalR - r) +
                            abs(finalG - g) +
                            abs(finalB - b)

                if (difference > 0) {

                    changedPixels++
                }

                if (difference >= 15) {

                    significantPixels++
                }

                if (scale < 0.999f) {

                    limitedPixels++
                }

                totalDifference +=
                    difference.toLong()

                maximumDifference =
                    maxOf(
                        maximumDifference,
                        difference
                    )

                // Measure luminance error after rounding.

                val originalY =
                    WR * linearR +
                            WG * linearG +
                            WB * linearB

                val enhancedY =
                    WR * linearTable[finalR] +
                            WG * linearTable[finalG] +
                            WB * linearTable[finalB]

                luminanceError +=
                    abs(enhancedY - originalY)
                        .toDouble()
            }

            // Preserve the original alpha channel.

            pixelBuffer[i] =
                alpha or
                        (finalR shl 16) or
                        (finalG shl 8) or
                        finalB
        }

        val pixelLoopTime =
            (System.nanoTime() - pixelLoopStart) /
                    1_000_000.0

        val enhancedCenter =
            pixelBuffer[centerIndex]

        // Create an independent output bitmap.
        // Avoid overwriting a bitmap still used by the UI.

        val output = Bitmap.createBitmap(
            pixelBuffer,
            width,
            height,
            Bitmap.Config.ARGB_8888
        )

        val processingTime =
            (System.nanoTime() - processingStart) /
                    1_000_000.0

        val totalTime =
            (System.nanoTime() - startTime) /
                    1_000_000.0

        // Exclude warm-up, initialization and detailed
        // diagnostic frames from steady-state averages.

        if (
            frameCount > 5 &&
            !requiresInitialization &&
            !shouldLog
        ) {

            sampleCount++

            processingSum += processingTime

            pixelCountSum += pixelCount.toLong()

            minimumTime =
                minOf(minimumTime, processingTime)

            maximumTime =
                maxOf(maximumTime, processingTime)
        }

        if (shouldLog) {

            val changedPercentage =
                changedPixels * 100.0 / pixelCount

            val significantPercentage =
                significantPixels * 100.0 / pixelCount

            val protectedPercentage =
                protectedPixels * 100.0 / pixelCount

            val limitedPercentage =
                limitedPixels * 100.0 / pixelCount

            val averageDifference =
                totalDifference.toDouble() /
                        (pixelCount * 3.0)

            val averageLuminanceError =
                luminanceError / pixelCount

            Log.d(
                TAG,
                "DALTONIZER_V4_RESULT | " +
                        "Size: ${width}x${height} | " +
                        "Strength: $safeStrength | " +
                        "Gain: ${MAX_GAIN * safeStrength} | " +
                        "Changed pixels: $changedPercentage% | " +
                        "Significant pixels: $significantPercentage% | " +
                        "Protected pixels: $protectedPercentage% | " +
                        "Average RGB difference: $averageDifference | " +
                        "Maximum pixel difference: $maximumDifference | " +
                        "Limited pixels: $limitedPercentage% | " +
                        "Average luminance error: $averageLuminanceError | " +
                        "Initialization time: $initializationTime ms | " +
                        "Pixel loop time: $pixelLoopTime ms | " +
                        "Processing time: $processingTime ms | " +
                        "Total time: $totalTime ms"
            )

            Log.d(
                TAG,
                "CENTER_PIXEL_V4 | " +
                        "Original: ${rgbString(originalCenter)} | " +
                        "Enhanced: ${rgbString(enhancedCenter)}"
            )
        }

        if (sampleCount >= LOG_INTERVAL) {

            logAveragePerformance()
        }

        return output
    }

    private fun logAveragePerformance() {

        if (sampleCount == 0) {
            return
        }

        val averageProcessing =
            processingSum / sampleCount

        val averagePixels =
            pixelCountSum.toDouble() / sampleCount

        val millisecondsPer100kPixels =
            if (pixelCountSum > 0L) {

                processingSum * 100000.0 /
                        pixelCountSum

            } else {

                0.0
            }

        Log.d(
            TAG,
            "DALTONIZER_V4_AVERAGE | " +
                    "Samples: $sampleCount | " +
                    "Strength: $previousStrength | " +
                    "Avg ROI pixels: $averagePixels | " +
                    "Avg processing: $averageProcessing ms | " +
                    "Min processing: $minimumTime ms | " +
                    "Max processing: $maximumTime ms | " +
                    "Time per 100k pixels: " +
                    "$millisecondsPer100kPixels ms"
        )

        // Reset measurement window.

        sampleCount = 0

        processingSum = 0.0

        pixelCountSum = 0L

        minimumTime =
            Double.POSITIVE_INFINITY

        maximumTime = 0.0
    }

    private fun rgbString(
        pixel: Int
    ): String {

        val r =
            (pixel ushr 16) and 0xFF

        val g =
            (pixel ushr 8) and 0xFF

        val b =
            pixel and 0xFF

        return "RGB($r, $g, $b)"
    }
}
