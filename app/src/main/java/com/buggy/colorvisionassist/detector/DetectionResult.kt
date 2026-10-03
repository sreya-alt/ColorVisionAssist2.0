
package com.buggy.colorvisionassist.detector

import android.graphics.Bitmap
import android.graphics.RectF
import com.buggy.colorvisionassist.model.Detection

data class DetectionResult(

    val bitmap: Bitmap,

    // All detected objects in the current frame
    val detections: List<Detection> = emptyList(),

    // Enhanced ROI bitmap
    val enhancedBitmap: Bitmap? = null,

    // Bounding box of the selected ROI
    val roiRect: RectF? = null
)
