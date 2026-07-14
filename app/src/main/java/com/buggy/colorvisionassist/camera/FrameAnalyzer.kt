package com.buggy.colorvisionassist.camera

import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.buggy.colorvisionassist.utils.toBitmap

class FrameAnalyzer : ImageAnalysis.Analyzer {

    override fun analyze(image: ImageProxy) {

        val bitmap = image.toBitmap()

        Log.d(
            "FrameAnalyzer",
            "Bitmap: ${bitmap.width} x ${bitmap.height}"
        )

        image.close()
    }
}