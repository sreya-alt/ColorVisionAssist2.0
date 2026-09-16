package com.buggy.colorvisionassist.utils

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream

fun ImageProxy.toBitmap(): Bitmap {

    val imageWidth = width
    val imageHeight = height

    val yPlane = planes[0]
    val uPlane = planes[1]
    val vPlane = planes[2]

    val nv21 = ByteArray(
        imageWidth * imageHeight +
                imageWidth * imageHeight / 2
    )

    /*
     * Copy Y plane.
     */
    var outputOffset = 0

    val yBuffer = yPlane.buffer
    val yRowStride = yPlane.rowStride
    val yPixelStride = yPlane.pixelStride

    for (row in 0 until imageHeight) {

        val rowStart = row * yRowStride

        for (col in 0 until imageWidth) {

            val index =
                rowStart + col * yPixelStride

            nv21[outputOffset++] =
                yBuffer.get(index)
        }
    }

    /*
     * Copy V and U planes as NV21 VU VU VU...
     */
    val chromaWidth = imageWidth / 2
    val chromaHeight = imageHeight / 2

    val uBuffer = uPlane.buffer
    val vBuffer = vPlane.buffer

    val uRowStride = uPlane.rowStride
    val vRowStride = vPlane.rowStride

    val uPixelStride = uPlane.pixelStride
    val vPixelStride = vPlane.pixelStride

    for (row in 0 until chromaHeight) {

        val uRowStart = row * uRowStride
        val vRowStart = row * vRowStride

        for (col in 0 until chromaWidth) {

            val uIndex =
                uRowStart + col * uPixelStride

            val vIndex =
                vRowStart + col * vPixelStride

            nv21[outputOffset++] =
                vBuffer.get(vIndex)

            nv21[outputOffset++] =
                uBuffer.get(uIndex)
        }
    }

    val yuvImage = YuvImage(
        nv21,
        ImageFormat.NV21,
        imageWidth,
        imageHeight,
        null
    )

    val outputStream =
        ByteArrayOutputStream()

    yuvImage.compressToJpeg(
        Rect(
            0,
            0,
            imageWidth,
            imageHeight
        ),
        95,
        outputStream
    )

    val jpegBytes =
        outputStream.toByteArray()

    val bitmap =
        BitmapFactory.decodeByteArray(
            jpegBytes,
            0,
            jpegBytes.size
        )
            ?: throw IllegalStateException(
                "Unable to convert camera frame to Bitmap"
            )

    /*
     * CameraX tells us how much the image needs to be
     * rotated to match the display.
     */
    val rotation =
        imageInfo.rotationDegrees

    if (rotation == 0) {
        return bitmap
    }

    val matrix =
        Matrix().apply {
            postRotate(rotation.toFloat())
        }

    return Bitmap.createBitmap(
        bitmap,
        0,
        0,
        bitmap.width,
        bitmap.height,
        matrix,
        true
    )
}