
package com.buggy.colorvisionassist.processing

import android.graphics.Bitmap
import android.util.Log
import kotlin.math.pow
import kotlin.math.roundToInt

class ProtanopiaSimulator {

    companion object {

        private const val TAG = "ProtanopiaSimulator"

        private const val GAMMA_LEVELS = 65536
        private const val GAMMA_MAX = GAMMA_LEVELS - 1

        // Machado et al. (2009)
        // Protanopia simulation matrix
        // Severity = 1.0

        private const val M00 = 0.152286f
        private const val M01 = 1.052583f
        private const val M02 = -0.204868f

        private const val M10 = 0.114503f
        private const val M11 = 0.786281f
        private const val M12 = 0.099216f

        private const val M20 = -0.003882f
        private const val M21 = -0.048116f
        private const val M22 = 1.051998f
    }

    // Convert 8-bit sRGB values to linear RGB.

    private val linearTable = FloatArray(256) { value ->

        srgbToLinear(value / 255f)
    }

    // Fast conversion from linear RGB to sRGB.

    private val gammaTable by lazy {

        IntArray(GAMMA_LEVELS) { index ->

            val linearValue =
                index.toFloat() / GAMMA_MAX

            (
                    linearToSrgb(linearValue) * 255f
                    ).roundToInt().coerceIn(0, 255)
        }
    }

    private var pixelBuffer = IntArray(0)

    // ----------------------------------------
    // MAIN SIMULATION FUNCTION
    // ----------------------------------------

    @Synchronized
    fun simulate(bitmap: Bitmap): Bitmap {

        require(!bitmap.isRecycled) {
            "Input bitmap has been recycled"
        }

        val startTime = System.nanoTime()

        val width = bitmap.width
        val height = bitmap.height

        require(width > 0 && height > 0) {
            "Invalid bitmap dimensions"
        }

        val pixelCount = width * height

        // Hardware bitmaps do not support getPixels.

        val readableBitmap =
            if (bitmap.config == Bitmap.Config.HARDWARE) {

                requireNotNull(
                    bitmap.copy(
                        Bitmap.Config.ARGB_8888,
                        false
                    )
                )

            } else {

                bitmap
            }

        try {

            if (pixelBuffer.size < pixelCount) {

                pixelBuffer = IntArray(pixelCount)
            }

            readableBitmap.getPixels(
                pixelBuffer,
                0,
                width,
                0,
                0,
                width,
                height
            )

            // Initialize gamma lookup table once.

            val gamma = gammaTable

            var changedPixels = 0
            var totalDifference = 0L

            // --------------------------------
            // PIXEL PROCESSING
            // --------------------------------

            for (i in 0 until pixelCount) {

                val pixel = pixelBuffer[i]

                val alpha =
                    pixel ushr 24 and 0xFF

                val red =
                    pixel ushr 16 and 0xFF

                val green =
                    pixel ushr 8 and 0xFF

                val blue =
                    pixel and 0xFF

                // Step 1:
                // Convert sRGB to linear RGB.

                val r = linearTable[red]
                val g = linearTable[green]
                val b = linearTable[blue]

                // Step 2:
                // Apply protanopia simulation.

                val simulatedR =
                    M00 * r +
                            M01 * g +
                            M02 * b

                val simulatedG =
                    M10 * r +
                            M11 * g +
                            M12 * b

                val simulatedB =
                    M20 * r +
                            M21 * g +
                            M22 * b

                // Step 3:
                // Convert back to displayable sRGB.

                val outputR =
                    fastLinearToRgb(simulatedR, gamma)

                val outputG =
                    fastLinearToRgb(simulatedG, gamma)

                val outputB =
                    fastLinearToRgb(simulatedB, gamma)

                // Step 4:
                // Preserve original alpha channel.

                pixelBuffer[i] =
                    (alpha shl 24) or
                            (outputR shl 16) or
                            (outputG shl 8) or
                            outputB

                // Diagnostic measurements.

                val difference =
                    kotlin.math.abs(outputR - red) +
                            kotlin.math.abs(outputG - green) +
                            kotlin.math.abs(outputB - blue)

                if (difference > 0) {

                    changedPixels++
                }

                totalDifference += difference.toLong()
            }

            // Create independent output bitmap.
            // Original input remains unchanged.

            val outputBitmap = Bitmap.createBitmap(
                pixelBuffer,
                0,
                width,
                width,
                height,
                Bitmap.Config.ARGB_8888
            )

            val processingTime =
                (System.nanoTime() - startTime) /
                        1_000_000.0

            val changedPercentage =
                changedPixels * 100.0 / pixelCount

            val averageDifference =
                totalDifference / (pixelCount * 3.0)

            Log.d(
                TAG,

                "PROTANOPIA_SIM_V1_RESULT" +
                        " | Model: Machado2009" +
                        " | Severity: 1.0" +
                        " | Size: ${width}x${height}" +
                        " | Pixels: $pixelCount" +
                        " | Changed pixels: $changedPercentage%" +
                        " | Avg RGB difference: $averageDifference" +
                        " | Processing time: $processingTime ms"
            )

            return outputBitmap

        } finally {

            // Recycle only our temporary copy.

            if (readableBitmap !== bitmap) {

                readableBitmap.recycle()
            }
        }
    }

    // ----------------------------------------
    // GAMMA LOOKUP
    // ----------------------------------------

    private fun fastLinearToRgb(
        value: Float,
        gamma: IntArray
    ): Int {

        val safeValue =
            value.coerceIn(0f, 1f)

        val index =
            (safeValue * GAMMA_MAX + 0.5f)
                .toInt()
                .coerceIn(0, GAMMA_MAX)

        return gamma[index]
    }

    // ----------------------------------------
    // sRGB TO LINEAR RGB
    // ----------------------------------------

    private fun srgbToLinear(
        value: Float
    ): Float {

        return if (value <= 0.04045f) {

            value / 12.92f

        } else {

            (
                    (value + 0.055f) / 1.055f
                    ).pow(2.4f)
        }
    }

    // ----------------------------------------
    // LINEAR RGB TO sRGB
    // ----------------------------------------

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
}
