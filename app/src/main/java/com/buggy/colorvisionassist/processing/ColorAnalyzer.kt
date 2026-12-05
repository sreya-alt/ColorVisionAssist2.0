
package com.buggy.colorvisionassist.processing

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import java.util.Locale
import kotlin.math.roundToInt

class ColorAnalyzer {

    companion object {

        private const val TAG = "ColorAnalyzer"

        // Radius 5 produces an 11 x 11 sampling region.
        private const val DEFAULT_SAMPLE_RADIUS = 5

        private const val MAX_SAMPLE_RADIUS = 20
    }

    // ----------------------------------------
    // COLOUR IDENTIFICATION RESULT
    // ----------------------------------------

    data class ColorResult(

        val colorName: String,

        val red: Int,
        val green: Int,
        val blue: Int,

        val hex: String,

        val hue: Float,
        val saturation: Float,
        val brightness: Float,

        val sampledPixels: Int,

        val x: Int,
        val y: Int,

        val processingTimeMs: Double

    ) {

        val rgbText: String
            get() = "RGB: $red, $green, $blue"

        val colorInt: Int
            get() = Color.rgb(red, green, blue)

        val spokenText: String
            get() = "The selected colour is $colorName."
    }

    // ----------------------------------------
    // ANALYSE SELECTED CAMERA REGION
    // ----------------------------------------

    fun analyzeColor(
        bitmap: Bitmap,
        x: Int,
        y: Int,
        sampleRadius: Int = DEFAULT_SAMPLE_RADIUS
    ): ColorResult {

        val startTime = System.nanoTime()

        require(!bitmap.isRecycled) {
            "Bitmap has already been recycled."
        }

        require(bitmap.width > 0 && bitmap.height > 0) {
            "Invalid bitmap dimensions."
        }

        require(x in 0 until bitmap.width) {
            "Selected X coordinate is outside the bitmap."
        }

        require(y in 0 until bitmap.height) {
            "Selected Y coordinate is outside the bitmap."
        }

        require(sampleRadius in 0..MAX_SAMPLE_RADIUS) {
            "Invalid sample radius."
        }

        // Hardware bitmaps cannot be sampled directly.

        val readableBitmap =
            if (bitmap.config == Bitmap.Config.HARDWARE) {

                bitmap.copy(Bitmap.Config.ARGB_8888, false)
                    ?: error("Unable to copy hardware bitmap.")

            } else {

                bitmap
            }

        try {

            // ----------------------------------------
            // CALCULATE SAMPLING BOUNDARIES
            // ----------------------------------------

            val left =
                (x - sampleRadius).coerceAtLeast(0)

            val top =
                (y - sampleRadius).coerceAtLeast(0)

            val right =
                (x + sampleRadius)
                    .coerceAtMost(readableBitmap.width - 1)

            val bottom =
                (y + sampleRadius)
                    .coerceAtMost(readableBitmap.height - 1)

            val sampleWidth = right - left + 1

            val sampleHeight = bottom - top + 1

            val pixels =
                IntArray(sampleWidth * sampleHeight)

            readableBitmap.getPixels(
                pixels,
                0,
                sampleWidth,
                left,
                top,
                sampleWidth,
                sampleHeight
            )

            // ----------------------------------------
            // CALCULATE AVERAGE RGB
            // ----------------------------------------

            var redSum = 0L
            var greenSum = 0L
            var blueSum = 0L

            var validPixelCount = 0

            for (pixel in pixels) {

                // Ignore transparent pixels.

                if (Color.alpha(pixel) != 255) {
                    continue
                }

                redSum += Color.red(pixel)
                greenSum += Color.green(pixel)
                blueSum += Color.blue(pixel)

                validPixelCount++
            }

            require(validPixelCount > 0) {
                "No valid pixels found in selected region."
            }

            val averageRed =
                (redSum.toDouble() / validPixelCount)
                    .roundToInt()
                    .coerceIn(0, 255)

            val averageGreen =
                (greenSum.toDouble() / validPixelCount)
                    .roundToInt()
                    .coerceIn(0, 255)

            val averageBlue =
                (blueSum.toDouble() / validPixelCount)
                    .roundToInt()
                    .coerceIn(0, 255)

            // ----------------------------------------
            // CONVERT RGB TO HSV
            // ----------------------------------------

            val hsv = FloatArray(3)

            Color.RGBToHSV(
                averageRed,
                averageGreen,
                averageBlue,
                hsv
            )

            val hue = hsv[0]

            val saturation = hsv[1]

            val brightness = hsv[2]

            // ----------------------------------------
            // IDENTIFY COLOUR NAME
            // ----------------------------------------

            val colorName = classifyColor(
                hue = hue,
                saturation = saturation,
                brightness = brightness
            )

            // ----------------------------------------
            // GENERATE HEX VALUE
            // ----------------------------------------

            val hex = String.format(
                Locale.US,
                "#%02X%02X%02X",
                averageRed,
                averageGreen,
                averageBlue
            )

            val processingTimeMs =
                (System.nanoTime() - startTime) / 1_000_000.0

            val result = ColorResult(

                colorName = colorName,

                red = averageRed,
                green = averageGreen,
                blue = averageBlue,

                hex = hex,

                hue = hue,
                saturation = saturation,
                brightness = brightness,

                sampledPixels = validPixelCount,

                x = x,
                y = y,

                processingTimeMs = processingTimeMs
            )

            // ----------------------------------------
            // PERFORMANCE AND EVALUATION LOG
            // ----------------------------------------

            Log.d(
                TAG,

                "COLOR_ID_V1_RESULT" +
                        " | Colour: ${result.colorName}" +
                        " | RGB: (${result.red}, " +
                        "${result.green}, ${result.blue})" +
                        " | HEX: ${result.hex}" +
                        " | Hue: ${result.hue}" +
                        " | Saturation: ${result.saturation}" +
                        " | Brightness: ${result.brightness}" +
                        " | Sampled pixels: ${result.sampledPixels}" +
                        " | Position: (${result.x}, ${result.y})" +
                        " | Processing time: " +
                        "${result.processingTimeMs} ms"
            )

            return result

        } finally {

            // Recycle only a temporary hardware bitmap copy.
            // Never recycle the original camera bitmap.

            if (readableBitmap !== bitmap) {

                readableBitmap.recycle()
            }
        }
    }

    // ----------------------------------------
    // HSV-BASED COLOUR CLASSIFICATION
    // ----------------------------------------

    private fun classifyColor(
        hue: Float,
        saturation: Float,
        brightness: Float
    ): String {

        // Black and very dark colours.

        if (brightness <= 0.12f) {

            return "Black"
        }

        // Achromatic colours.

        if (saturation <= 0.12f) {

            return when {

                brightness >= 0.85f ->
                    "White"

                brightness >= 0.65f ->
                    "Light Gray"

                brightness >= 0.35f ->
                    "Gray"

                else ->
                    "Dark Gray"
            }
        }

        // Beige and cream.

        if (
            hue in 20f..65f &&
            saturation < 0.35f &&
            brightness >= 0.75f
        ) {

            return "Beige"
        }

        // Brown: darker orange and yellow-orange.

        if (
            hue >= 10f &&
            hue < 50f &&
            saturation >= 0.25f &&
            brightness < 0.65f
        ) {

            return "Brown"
        }

        // Olive.

        if (
            hue >= 50f &&
            hue < 85f &&
            brightness < 0.65f
        ) {

            return "Olive"
        }

        // Pink: bright red or magenta with lower saturation.

        if (
            (hue < 15f || hue >= 320f) &&
            saturation < 0.65f &&
            brightness >= 0.70f
        ) {

            return "Pink"
        }

        // Main hue classification.

        val baseColor = when {

            hue < 15f || hue >= 345f ->
                "Red"

            hue < 45f ->
                "Orange"

            hue < 70f ->
                "Yellow"

            hue < 90f ->
                "Yellow Green"

            hue < 160f ->
                "Green"

            hue < 190f ->
                "Cyan"

            hue < 250f ->
                "Blue"

            hue < 290f ->
                "Purple"

            hue < 330f ->
                "Magenta"

            else ->
                "Pink"
        }

        // Add useful light and dark descriptions.

        return when {

            brightness < 0.40f ->

                "Dark $baseColor"

            brightness >= 0.75f &&
                    saturation < 0.40f ->

                "Light $baseColor"

            else ->

                baseColor
        }
    }
}
