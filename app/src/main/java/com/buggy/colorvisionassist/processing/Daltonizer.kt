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

        // LMS -> RGB (inverse of RGB_TO_LMS)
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

        private const val GAIN = 3.0
        private const val LUMINANCE_BOOST = 0.4
    }

    fun enhance(bitmap: Bitmap): Bitmap {

        val width = bitmap.width
        val height = bitmap.height

        val output = Bitmap.createBitmap(
            width,
            height,
            Bitmap.Config.ARGB_8888
        )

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

                // ---------------- Error ----------------

                val errL = l - simL
                val errM = m - simM
                val errS = s - simS

                // ---------------- LMS Error -> RGB Error ----------------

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

                var newR = r + GAIN * errR
                var newG = g + GAIN * errG
                var newB = b + GAIN * errB

                // ---------------- Brightness ----------------

                newR += LUMINANCE_BOOST * r
                newG += LUMINANCE_BOOST * g
                newB += LUMINANCE_BOOST * b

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