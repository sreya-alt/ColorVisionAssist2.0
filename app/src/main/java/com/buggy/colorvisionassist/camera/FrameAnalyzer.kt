package com.buggy.colorvisionassist.camera

import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.buggy.colorvisionassist.detector.ObjectDetectorHelper
import com.buggy.colorvisionassist.utils.toBitmap

class FrameAnalyzer(
    private val detector: ObjectDetectorHelper,
    private val onResult: (ObjectDetectorHelper.ResultBundle?) -> Unit
) : ImageAnalysis.Analyzer {

    override fun analyze(image: ImageProxy) {

        val bitmap = image.toBitmap()

        val result = detector.detectImage(bitmap)

        onResult(result)

        image.close()
    }
}