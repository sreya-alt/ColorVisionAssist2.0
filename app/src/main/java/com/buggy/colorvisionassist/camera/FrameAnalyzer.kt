package com.buggy.colorvisionassist.camera

import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy

class FrameAnalyzer : ImageAnalysis.Analyzer {

    override fun analyze(image: ImageProxy) {

        Log.d(
            "FrameAnalyzer",
            "Frame: ${image.width} x ${image.height}"
        )

        image.close()
    }
}