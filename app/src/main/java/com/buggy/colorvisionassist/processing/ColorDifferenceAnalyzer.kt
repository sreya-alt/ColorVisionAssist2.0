
package com.buggy.colorvisionassist.processing

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import kotlin.math.pow
import kotlin.math.sqrt

class ColorDifferenceAnalyzer {

    companion object {

        private const val TAG = "ColorDifferenceAnalyzer"

        // D65 reference white.

        private const val XN = 0.95047
        private const val YN = 1.00000
        private const val ZN = 1.08883

        private const val EPSILON = 0.008856451679
        private const val KAPPA = 903.296296296

        private const val MIN_BASELINE = 0.000001
    }

    // ----------------------------------------
    // DATA CLASSES
    // ----------------------------------------

    data class SamplePoint(
        val x: Int,
        val y: Int
    )

    data class LabColor(
        val l: Double,
        val a: Double,
        val b: Double
    )

    data class RegionSample(
        val lab: LabColor,
        val pixelCount: Int
    )

    data class EvaluationResult(

        val foregroundBefore: LabColor,
        val backgroundBefore: LabColor,

        val foregroundAfter: LabColor,
        val backgroundAfter: LabColor,

        val deltaEBefore: Double,
        val deltaEAfter: Double,

        val absoluteImprovement: Double,

        val percentageImprovement: Double?,

        val foregroundPoint: SamplePoint,
        val backgroundPoint: SamplePoint,

        val sampleRadius: Int
    )

    // ----------------------------------------
    // sRGB LOOKUP TABLE
    // ----------------------------------------

    private val linearTable = DoubleArray(256) {

        srgbToLinear(it / 255.0)
    }

    // ----------------------------------------
    // MAIN EVALUATION FUNCTION
    // ----------------------------------------

    fun evaluate(

        simulatedOriginal: Bitmap,

        simulatedEnhanced: Bitmap,

        foreground: SamplePoint,

        background: SamplePoint,

        sampleRadius: Int = 2

    ): EvaluationResult {

        val startTime = System.nanoTime()

        require(!simulatedOriginal.isRecycled) {
            "Simulated original bitmap is recycled"
        }

        require(!simulatedEnhanced.isRecycled) {
            "Simulated enhanced bitmap is recycled"
        }

        require(
            simulatedOriginal.width ==
                    simulatedEnhanced.width &&
                    simulatedOriginal.height ==
                    simulatedEnhanced.height
        ) {
            "Both images must have identical dimensions"
        }

        require(sampleRadius in 0..20) {
            "Sample radius must be between 0 and 20"
        }

        validatePoint(
            simulatedOriginal,
            foreground
        )

        validatePoint(
            simulatedOriginal,
            background
        )

        // Prevent overlapping sample regions.

        val dx = kotlin.math.abs(
            foreground.x - background.x
        )

        val dy = kotlin.math.abs(
            foreground.y - background.y
        )

        require(
            dx > sampleRadius * 2 ||
                    dy > sampleRadius * 2
        ) {
            "Foreground and background regions overlap"
        }

        // ------------------------------------
        // BEFORE ENHANCEMENT
        // ------------------------------------

        val foregroundBefore = sampleRegion(
            simulatedOriginal,
            foreground,
            sampleRadius
        )

        val backgroundBefore = sampleRegion(
            simulatedOriginal,
            background,
            sampleRadius
        )

        val deltaEBefore = deltaE76(
            foregroundBefore.lab,
            backgroundBefore.lab
        )

        // ------------------------------------
        // AFTER ENHANCEMENT
        // ------------------------------------

        val foregroundAfter = sampleRegion(
            simulatedEnhanced,
            foreground,
            sampleRadius
        )

        val backgroundAfter = sampleRegion(
            simulatedEnhanced,
            background,
            sampleRadius
        )

        val deltaEAfter = deltaE76(
            foregroundAfter.lab,
            backgroundAfter.lab
        )

        // ------------------------------------
        // IMPROVEMENT CALCULATION
        // ------------------------------------

        val absoluteImprovement =
            deltaEAfter - deltaEBefore

        val percentageImprovement =

            if (deltaEBefore > MIN_BASELINE) {

                absoluteImprovement /
                        deltaEBefore * 100.0

            } else {

                null
            }

        val result = EvaluationResult(

            foregroundBefore =
                foregroundBefore.lab,

            backgroundBefore =
                backgroundBefore.lab,

            foregroundAfter =
                foregroundAfter.lab,

            backgroundAfter =
                backgroundAfter.lab,

            deltaEBefore = deltaEBefore,

            deltaEAfter = deltaEAfter,

            absoluteImprovement =
                absoluteImprovement,

            percentageImprovement =
                percentageImprovement,

            foregroundPoint = foreground,

            backgroundPoint = background,

            sampleRadius = sampleRadius
        )

        val processingTime =
            (System.nanoTime() - startTime) /
                    1_000_000.0

        Log.d(
            TAG,

            "COLOR_EVALUATION_V1" +
                    " | Metric: CIE76" +
                    " | Foreground: $foreground" +
                    " | Background: $background" +
                    " | Radius: $sampleRadius" +
                    " | Foreground pixels: " +
                    foregroundBefore.pixelCount +
                    " | Background pixels: " +
                    backgroundBefore.pixelCount +
                    " | Delta E before: $deltaEBefore" +
                    " | Delta E after: $deltaEAfter" +
                    " | Absolute improvement: " +
                    absoluteImprovement +
                    " | Percentage improvement: " +
                    (percentageImprovement ?: "Undefined") +
                    " | Processing time: $processingTime ms"
        )

        return result
    }

    // ----------------------------------------
    // REGION SAMPLING
    // ----------------------------------------

    fun sampleRegion(

        bitmap: Bitmap,

        point: SamplePoint,

        radius: Int = 2

    ): RegionSample {

        require(!bitmap.isRecycled)

        require(radius in 0..20)

        validatePoint(bitmap, point)

        require(
            bitmap.config != Bitmap.Config.HARDWARE
        ) {
            "A readable software bitmap is required"
        }

        val left =
            (point.x - radius).coerceAtLeast(0)

        val right =
            (point.x + radius)
                .coerceAtMost(bitmap.width - 1)

        val top =
            (point.y - radius).coerceAtLeast(0)

        val bottom =
            (point.y + radius)
                .coerceAtMost(bitmap.height - 1)

        val regionWidth = right - left + 1

        val regionHeight = bottom - top + 1

        val pixels = IntArray(
            regionWidth * regionHeight
        )

        bitmap.getPixels(
            pixels,
            0,
            regionWidth,
            left,
            top,
            regionWidth,
            regionHeight
        )

        var totalL = 0.0
        var totalA = 0.0
        var totalB = 0.0

        var validPixels = 0

        for (pixel in pixels) {

            // Ignore non-opaque pixels because their
            // displayed colour depends on the background.

            if (Color.alpha(pixel) != 255) {

                continue
            }

            val lab = rgbToLab(

                Color.red(pixel),

                Color.green(pixel),

                Color.blue(pixel)
            )

            totalL += lab.l
            totalA += lab.a
            totalB += lab.b

            validPixels++
        }

        require(validPixels > 0) {
            "Selected region has no opaque pixels"
        }

        return RegionSample(

            lab = LabColor(

                l = totalL / validPixels,

                a = totalA / validPixels,

                b = totalB / validPixels
            ),

            pixelCount = validPixels
        )
    }

    // ----------------------------------------
    // RGB TO CIE LAB
    // ----------------------------------------

    fun rgbToLab(

        red: Int,

        green: Int,

        blue: Int

    ): LabColor {

        // Step 1:
        // Convert sRGB to linear RGB.

        val r = linearTable[
            red.coerceIn(0, 255)
        ]

        val g = linearTable[
            green.coerceIn(0, 255)
        ]

        val b = linearTable[
            blue.coerceIn(0, 255)
        ]

        // Step 2:
        // Convert linear RGB to CIE XYZ.

        val x =
            0.4124564 * r +
                    0.3575761 * g +
                    0.1804375 * b

        val y =
            0.2126729 * r +
                    0.7151522 * g +
                    0.0721750 * b

        val z =
            0.0193339 * r +
                    0.1191920 * g +
                    0.9503041 * b

        // Step 3:
        // Normalize using D65 reference white.

        val fx = labFunction(x / XN)

        val fy = labFunction(y / YN)

        val fz = labFunction(z / ZN)

        // Step 4:
        // Calculate CIE Lab components.

        return LabColor(

            l = 116.0 * fy - 16.0,

            a = 500.0 * (fx - fy),

            b = 200.0 * (fy - fz)
        )
    }

    // ----------------------------------------
    // DELTA E76
    // ----------------------------------------

    fun deltaE76(

        first: LabColor,

        second: LabColor

    ): Double {

        val deltaL = first.l - second.l

        val deltaA = first.a - second.a

        val deltaB = first.b - second.b

        return sqrt(

            deltaL * deltaL +

                    deltaA * deltaA +

                    deltaB * deltaB
        )
    }

    // ----------------------------------------
    // HELPER FUNCTIONS
    // ----------------------------------------

    private fun validatePoint(

        bitmap: Bitmap,

        point: SamplePoint

    ) {

        require(

            point.x in 0 until bitmap.width &&

                    point.y in 0 until bitmap.height

        ) {
            "Selected point is outside the image"
        }
    }

    private fun srgbToLinear(
        value: Double
    ): Double {

        return if (value <= 0.04045) {

            value / 12.92

        } else {

            (
                    (value + 0.055) / 1.055
                    ).pow(2.4)
        }
    }

    private fun labFunction(
        value: Double
    ): Double {

        return if (value > EPSILON) {

            value.pow(1.0 / 3.0)

        } else {

            (KAPPA * value + 16.0) / 116.0
        }
    }
}
