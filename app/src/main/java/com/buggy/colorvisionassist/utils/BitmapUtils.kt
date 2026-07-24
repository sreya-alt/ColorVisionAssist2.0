package com.buggy.colorvisionassist.utils

import android.graphics.Bitmap
import android.graphics.RectF

fun cropBitmap(bitmap: Bitmap, rect: RectF): Bitmap {

    val left = rect.left.toInt().coerceAtLeast(0)
    val top = rect.top.toInt().coerceAtLeast(0)

    val right = rect.right.toInt().coerceAtMost(bitmap.width)
    val bottom = rect.bottom.toInt().coerceAtMost(bitmap.height)

    val width = right - left
    val height = bottom - top

    if (width <= 0 || height <= 0) {
        return bitmap
    }

    return Bitmap.createBitmap(
        bitmap,
        left,
        top,
        width,
        height
    )
}