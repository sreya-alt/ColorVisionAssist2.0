package com.buggy.colorvisionassist.processing

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.roundToInt

class Daltonizer {

    companion object {

        // RGB -> LMS
        private val RGB_TO_LMS = arrayOf(
            doubleArrayOf(17.8824, 43.5161, 4.11935),
            doubleArrayOf(3.45565, 27.1554, 3.86714),
            doubleArrayOf(0.0299566, 0.184309, 1.46709)
        )

        // LMS -> RGB
        private val LMS_TO_RGB = arrayOf(
            doubleArrayOf(0.0809444479, -0.130504409, 0.116721066),
            doubleArrayOf(-0.0102485335, 0.0540193266, -0.113614708),
            doubleArrayOf(-0.000365296938, -0.00412161469, 0.693511405)
        )

        // Protanopia simulation
        private val SIM_MATRIX = arrayOf(
            doubleArrayOf(0.0, 2.02344, -2.52581),
            doubleArrayOf(0.0, 1.0, 0.0),
            doubleArrayOf(0.0, 0.0, 1.0)
        )

        // Default values used by the current implementation.
        const val DEFAULT_GAIN = 1.0
        const val DEFAULT_LUMINANCE_BOOST = 0.08
    }

    fun enhance(
        bitmap: Bitmap,
        strength: Float = 0.5f
    ): Bitmap {

        val width = bitmap.width
        val height = bitmap.height

        val output = Bitmap.createBitmap(
            width,
            height,
            Bitmap.Config.ARGB_8888
        )

        val safeStrength = strength.coerceIn(0f, 1f)

        /*
         * Enhancement strength.
         *
         * 0.0 = normal/default correction
         * 0.5 = medium
         * 1.0 = strong
         */
        val correctionStrength =
            0.8 + (safeStrength * 2.2)

        val luminanceBoost =
            0.04 + (safeStrength * 0.12)

        for (y in 0 until height) {

            for (x in 0 until width) {

                val pixel = bitmap.getPixel(x, y)

                val r = Color.red(pixel).toDouble()
                val g = Color.green(pixel).toDouble()
                val b = Color.blue(pixel).toDouble()

                // ---------------- RGB -> LMS ----------------

                val l =
                    RGB_TO_LMS[0][0] * r +
                            RGB_TO_LMS[0][1] * g +
                            RGB_TO_LMS[0][2] * b

                val m =
                    RGB_TO_LMS[1][0] * r +
                            RGB_TO_LMS[1][1] * g +
                            RGB_TO_LMS[1][2] * b

                val s =
                    RGB_TO_LMS[2][0] * r +
                            RGB_TO_LMS[2][1] * g +
                            RGB_TO_LMS[2][2] * b

                // ---------------- Simulate Protanopia ----------------

                val simL =
                    SIM_MATRIX[0][0] * l +
                            SIM_MATRIX[0][1] * m +
                            SIM_MATRIX[0][2] * s

                val simM =
                    SIM_MATRIX[1][0] * l +
                            SIM_MATRIX[1][1] * m +
                            SIM_MATRIX[1][2] * s

                val simS =
                    SIM_MATRIX[2][0] * l +
                            SIM_MATRIX[2][1] * m +
                            SIM_MATRIX[2][2] * s

                // ---------------- LMS Error ----------------

                val errL = l - simL
                val errM = m - simM
                val errS = s - simS

                // ---------------- LMS Error -> RGB ----------------

                val errR =
                    LMS_TO_RGB[0][0] * errL +
                            LMS_TO_RGB[0][1] * errM +
                            LMS_TO_RGB[0][2] * errS

                val errG =
                    LMS_TO_RGB[1][0] * errL +
                            LMS_TO_RGB[1][1] * errM +
                            LMS_TO_RGB[1][2] * errS

                val errB =
                    LMS_TO_RGB[2][0] * errL +
                            LMS_TO_RGB[2][1] * errM +
                            LMS_TO_RGB[2][2] * errS

                // ---------------- Daltonization ----------------

                var newR =
                    r + correctionStrength * errR

                var newG =
                    g + correctionStrength * errG

                var newB =
                    b + correctionStrength * errB

                /*
                 * Additional separation between
                 * red-sensitive and green channels.
                 *
                 * This makes the correction more
                 * visually noticeable for protanopia.
                 */
                val redGreenDifference = r - g

                newR += redGreenDifference * safeStrength * 0.15
                newG -= redGreenDifference * safeStrength * 0.10

                // ---------------- Brightness ----------------

                newR += luminanceBoost * r
                newG += luminanceBoost * g
                newB += luminanceBoost * b

                // ---------------- Clamp ----------------

                newR = newR.coerceIn(0.0, 255.0)
                newG = newG.coerceIn(0.0, 255.0)
                newB = newB.coerceIn(0.0, 255.0)

                output.setPixel(
                    x,
                    y,
                    Color.rgb(
                        newR.roundToInt(),
                        newG.roundToInt(),
                        newB.roundToInt()
                    )
                )
            }
        }

        return output
    }
}