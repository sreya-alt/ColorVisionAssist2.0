package com.buggy.colorvisionassist.detector

import android.graphics.Bitmap
import android.graphics.RectF
import com.buggy.colorvisionassist.model.Detection

data class DetectionResult(

    val bitmap: Bitmap,

    val resultBundle: ObjectDetectorHelper.ResultBundle?,

    // All detected objects in the current frame
    val detections: List<Detection> = emptyList(),

    // Kept temporarily for the existing enhancement pipeline
    val enhancedBitmap: Bitmap? = null,

    val roiRect: RectF? = null
)