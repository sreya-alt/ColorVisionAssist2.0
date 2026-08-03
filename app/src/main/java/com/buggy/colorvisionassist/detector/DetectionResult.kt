package com.buggy.colorvisionassist.detector

import android.graphics.Bitmap
import android.graphics.RectF

data class DetectionResult(

    val bitmap: Bitmap,

    val resultBundle: ObjectDetectorHelper.ResultBundle?,

    val enhancedBitmap: Bitmap? = null,

    val roiRect: RectF? = null
)