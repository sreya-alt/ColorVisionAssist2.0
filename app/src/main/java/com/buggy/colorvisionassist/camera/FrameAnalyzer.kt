package com.buggy.colorvisionassist.camera

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.buggy.colorvisionassist.detector.DetectionResult
import com.buggy.colorvisionassist.detector.ObjectDetectorHelper
import com.buggy.colorvisionassist.processing.Daltonizer
import com.buggy.colorvisionassist.utils.cropBitmap
import com.buggy.colorvisionassist.utils.toBitmap

class FrameAnalyzer(
    private val detector: ObjectDetectorHelper,
    private val onResult: (DetectionResult) -> Unit
) : ImageAnalysis.Analyzer {

    private val daltonizer = Daltonizer()

    override fun analyze(image: ImageProxy) {

        val bitmap = image.toBitmap()

        val resultBundle = detector.detectImage(bitmap)

        var roiRect: android.graphics.RectF? = null
        var enhancedBitmap: android.graphics.Bitmap? = null

        resultBundle?.results?.firstOrNull()?.detections()?.firstOrNull()?.let {

            roiRect = it.boundingBox()

            val cropped = cropBitmap(bitmap, roiRect!!)

            enhancedBitmap = daltonizer.enhance(cropped)
        }

        onResult(
            DetectionResult(
                bitmap = bitmap,
                resultBundle = resultBundle,
                enhancedBitmap = enhancedBitmap,
                roiRect = roiRect
            )
        )

        image.close()
    }
}