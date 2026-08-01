package com.buggy.colorvisionassist.processing

import android.graphics.Bitmap
import android.graphics.Color

class Daltonizer {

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

                // ---------- RGB → LMS ----------

                val l =
                    17.8824 * r +
                            43.5161 * g +
                            4.11935 * b

                val m =
                    3.45565 * r +
                            27.1554 * g +
                            3.86714 * b

                val s =
                    0.0299566 * r +
                            0.184309 * g +
                            1.46709 * b

                // ----------------------------------------------------------------
                // For now, we DO NOT perform protanopia simulation.
                // We simply keep the original RGB values.
                // The LMS values are computed so we can use them in the next step.
                // ----------------------------------------------------------------

                output.setPixel(
                    x,
                    y,
                    Color.rgb(
                        r.toInt().coerceIn(0, 255),
                        g.toInt().coerceIn(0, 255),
                        b.toInt().coerceIn(0, 255)
                    )
                )
            }
        }

        return output
    }
}