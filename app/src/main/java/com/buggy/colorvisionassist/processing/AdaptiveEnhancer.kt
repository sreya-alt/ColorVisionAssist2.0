
package com.buggy.colorvisionassist.processing

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

class AdaptiveEnhancer {

    companion object {

        private const val TAG = "AdaptiveEnhancer"

        // Maximum sampling grid: 32 x 32.

        private const val SAMPLE_GRID = 32

        // Adaptive strength limits.

        private const val MIN_STRENGTH = 0.25f

        private const val MAX_STRENGTH = 1.0f

        // Ignore nearly neutral and very dark pixels.

        private const val MIN_CHROMA = 12

        private const val MIN_BRIGHTNESS = 20

        // Temporal smoothing.

        private const val SMOOTHING_ALPHA = 0.20f

        // Quantized strength levels.

        private const val STRENGTH_STEP = 0.05f

        private const val STRENGTH_HYSTERESIS = 0.04f

        // Minimum interval between strength updates.

        private const val UPDATE_INTERVAL = 5

        private const val LOG_INTERVAL = 30
    }

    // ----------------------------------------
    // ADAPTIVE ANALYSIS RESULT
    // ----------------------------------------

    data class AdaptiveResult(

        val sampledPixels: Int,

        val chromaticPixels: Int,

        val chromaticRatio: Float,

        val averageColorLoss: Float,

        val riskScore: Float,

        val targetStrength: Float,

        val smoothedStrength: Float,

        val appliedStrength: Float,

        val processingTimeMs: Double
    )

    // ----------------------------------------
    // REUSABLE STATE
    // ----------------------------------------

    private var previousSmoothedStrength: Float? = null

    private var previousAppliedStrength: Float? = null

    private var frameCount = 0

    private var framesSinceUpdate = UPDATE_INTERVAL

    // sRGB to linear RGB lookup table.

    private val linearTable = FloatArray(256) {

        val value = it / 255.0

        if (value <= 0.04045) {

            (value / 12.92).toFloat()

        } else {

            (
                    (value + 0.055) / 1.055
                    ).pow(2.4).toFloat()
        }
    }

    // ----------------------------------------
    // MAIN ADAPTIVE STRENGTH ESTIMATOR
    // ----------------------------------------

    @Synchronized
    fun estimateStrength(
        bitmap: Bitmap
    ): AdaptiveResult {

        val startTime = System.nanoTime()

        require(!bitmap.isRecycled) {
            "Input bitmap is recycled"
        }

        require(
            bitmap.width > 0 &&
                    bitmap.height > 0
        ) {
            "Invalid bitmap dimensions"
        }

        require(
            bitmap.config != Bitmap.Config.HARDWARE
        ) {
            "A software bitmap is required"
        }

        frameCount++

        framesSinceUpdate++

        val width = bitmap.width

        val height = bitmap.height

        val columns = minOf(
            SAMPLE_GRID,
            width
        )

        val rows = minOf(
            SAMPLE_GRID,
            height
        )

        var sampledPixels = 0

        var chromaticPixels = 0

        var totalColorLoss = 0.0

        // ------------------------------------
        // STEP 1:
        // Uniformly sample the detected ROI.
        // ------------------------------------

        for (row in 0 until rows) {

            val y = (
                    (row + 0.5f) *
                            height / rows
                    ).toInt().coerceIn(
                    0,
                    height - 1
                )

            for (column in 0 until columns) {

                val x = (
                        (column + 0.5f) *
                                width / columns
                        ).toInt().coerceIn(
                        0,
                        width - 1
                    )

                val pixel = bitmap.getPixel(
                    x,
                    y
                )

                if (Color.alpha(pixel) != 255) {

                    continue
                }

                sampledPixels++

                val red = Color.red(pixel)

                val green = Color.green(pixel)

                val blue = Color.blue(pixel)

                val maximum = maxOf(
                    red,
                    green,
                    blue
                )

                val minimum = minOf(
                    red,
                    green,
                    blue
                )

                val chroma =
                    maximum - minimum

                // Ignore neutral and dark colours.

                if (
                    chroma < MIN_CHROMA ||
                    maximum < MIN_BRIGHTNESS
                ) {

                    continue
                }

                chromaticPixels++

                // Convert to linear RGB.

                val r = linearTable[red]

                val g = linearTable[green]

                val b = linearTable[blue]

                // --------------------------------
                // STEP 2:
                // Machado 2009 protanopia matrix.
                // Severity: 100%.
                // --------------------------------

                val simulatedR = (

                        0.152286f * r +

                                1.052583f * g -

                                0.204868f * b

                        ).coerceIn(0f, 1f)

                val simulatedG = (

                        0.114503f * r +

                                0.786281f * g +

                                0.099216f * b

                        ).coerceIn(0f, 1f)

                val simulatedB = (

                        -0.003882f * r -

                                0.048116f * g +

                                1.051998f * b

                        ).coerceIn(0f, 1f)

                // --------------------------------
                // STEP 3:
                // Estimate colour alteration
                // caused by simulated protanopia.
                // --------------------------------

                val errorR =
                    r - simulatedR

                val errorG =
                    g - simulatedG

                val errorB =
                    b - simulatedB

                val colorLoss = sqrt(

                    (
                            errorR * errorR +

                                    errorG * errorG +

                                    errorB * errorB

                            ).toDouble() / 3.0
                )

                totalColorLoss += colorLoss
            }
        }

        // ------------------------------------
        // STEP 4:
        // Calculate region statistics.
        // ------------------------------------

        val chromaticRatio =

            if (sampledPixels > 0) {

                chromaticPixels.toFloat() /
                        sampledPixels

            } else {

                0f
            }

        val averageColorLoss =

            if (chromaticPixels > 0) {

                (
                        totalColorLoss /
                                chromaticPixels
                        ).toFloat()

            } else {

                0f
            }

        // Normalize estimated colour loss.

        val normalizedLoss = (

                averageColorLoss / 0.20f

                ).coerceIn(0f, 1f)

        // Reduce the score when only a small
        // portion of the region is chromatic.

        val coverageWeight = sqrt(
            chromaticRatio
        )

        val riskScore = (

                normalizedLoss *
                        coverageWeight

                ).coerceIn(0f, 1f)

        // ------------------------------------
        // STEP 5:
        // Map score to enhancement strength.
        // ------------------------------------

        val targetStrength =

            if (
                chromaticPixels == 0 ||
                chromaticRatio < 0.01f
            ) {

                0f

            } else {

                MIN_STRENGTH +

                        (
                                MAX_STRENGTH -
                                        MIN_STRENGTH
                                ) * riskScore
            }

        // ------------------------------------
        // STEP 6:
        // Temporal smoothing.
        // ------------------------------------

        val previous =
            previousSmoothedStrength

        val smoothedStrength =

            if (previous == null) {

                targetStrength

            } else {

                previous +

                        SMOOTHING_ALPHA *

                        (
                                targetStrength -
                                        previous
                                )
            }

        val safeSmoothedStrength =
            smoothedStrength.coerceIn(
                0f,
                1f
            )

        previousSmoothedStrength =
            safeSmoothedStrength

        // ------------------------------------
        // STEP 7:
        // Quantize enhancement strength.
        //
        // Daltonizer V4 regenerates its lookup
        // tables when strength changes.
        //
        // Quantization, hysteresis and update
        // intervals reduce unnecessary rebuilds.
        // ------------------------------------

        val quantizedStrength = (

                (
                        safeSmoothedStrength /
                                STRENGTH_STEP
                        ).roundToInt() *
                        STRENGTH_STEP

                ).coerceIn(0f, 1f)

        val previousApplied =
            previousAppliedStrength

        val appliedStrength = when {

            previousApplied == null -> {

                framesSinceUpdate = 0

                quantizedStrength
            }

            targetStrength == 0f &&
                    safeSmoothedStrength < 0.025f -> {

                framesSinceUpdate = 0

                0f
            }

            framesSinceUpdate >= UPDATE_INTERVAL &&

                    abs(
                        safeSmoothedStrength -
                                previousApplied
                    ) >= STRENGTH_HYSTERESIS -> {

                framesSinceUpdate = 0

                quantizedStrength
            }

            else -> {

                previousApplied
            }
        }

        previousAppliedStrength =
            appliedStrength

        // ------------------------------------
        // STEP 8:
        // Return analysis results.
        // ------------------------------------

        val processingTime =

            (System.nanoTime() - startTime) /
                    1_000_000.0

        val result = AdaptiveResult(

            sampledPixels = sampledPixels,

            chromaticPixels = chromaticPixels,

            chromaticRatio = chromaticRatio,

            averageColorLoss = averageColorLoss,

            riskScore = riskScore,

            targetStrength = targetStrength,

            smoothedStrength =
                safeSmoothedStrength,

            appliedStrength = appliedStrength,

            processingTimeMs = processingTime
        )

        // ------------------------------------
        // STEP 9:
        // Diagnostic logging.
        // ------------------------------------

        if (frameCount % LOG_INTERVAL == 1) {

            Log.d(
                TAG,

                "ADAPTIVE_V1_RESULT" +

                        " | ROI: ${width}x${height}" +

                        " | Sampled pixels: " +
                        result.sampledPixels +

                        " | Chromatic pixels: " +
                        result.chromaticPixels +

                        " | Chromatic ratio: " +
                        result.chromaticRatio +

                        " | Average color loss: " +
                        result.averageColorLoss +

                        " | Risk score: " +
                        result.riskScore +

                        " | Target strength: " +
                        result.targetStrength +

                        " | Smoothed strength: " +
                        result.smoothedStrength +

                        " | Applied strength: " +
                        result.appliedStrength +

                        " | Processing time: " +
                        result.processingTimeMs +
                        " ms"
            )
        }

        return result
    }

    // ----------------------------------------
    // RESET TEMPORAL STATE
    // ----------------------------------------

    @Synchronized
    fun reset() {

        previousSmoothedStrength = null

        previousAppliedStrength = null

        framesSinceUpdate = UPDATE_INTERVAL
    }
}
