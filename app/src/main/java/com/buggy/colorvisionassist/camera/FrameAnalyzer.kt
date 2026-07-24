package com.buggy.colorvisionassist.camera

import com.buggy.colorvisionassist.detector.DetectionResult
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.buggy.colorvisionassist.detector.ObjectDetectorHelper
import com.buggy.colorvisionassist.utils.toBitmap

class FrameAnalyzer(
    private val detector: ObjectDetectorHelper,
    private val onResult: (DetectionResult) -> Unit
) : ImageAnalysis.Analyzer {

    override fun analyze(image: ImageProxy) {

        val bitmap = image.toBitmap()

        val result = detector.detectImage(bitmap)

        onResult(
            DetectionResult(
                bitmap = bitmap,
                resultBundle = result
            )
        )

        image.close()
    }
}