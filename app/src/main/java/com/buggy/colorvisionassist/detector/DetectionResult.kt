package com.buggy.colorvisionassist.detector

import android.graphics.Bitmap

data class DetectionResult(
    val bitmap: Bitmap,
    val resultBundle: ObjectDetectorHelper.ResultBundle?
)