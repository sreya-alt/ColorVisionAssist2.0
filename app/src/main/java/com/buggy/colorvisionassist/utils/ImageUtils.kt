package com.buggy.colorvisionassist.utils

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.util.Log
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream

fun ImageProxy.toBitmap(): Bitmap {

    val imageWidth = width
    val imageHeight = height

    val rotationDegrees =
        imageInfo.rotationDegrees

    require(format == ImageFormat.YUV_420_888) {
        "Unsupported camera image format: $format"
    }

    val yPlane = planes[0]
    val uPlane = planes[1]
    val vPlane = planes[2]

    val nv21 = ByteArray(
        imageWidth * imageHeight +
                imageWidth * imageHeight / 2
    )

    // COPY Y PLANE

    var outputOffset = 0

    val yBuffer = yPlane.buffer
    val yRowStride = yPlane.rowStride
    val yPixelStride = yPlane.pixelStride
    val yStart = yBuffer.position()

    for (row in 0 until imageHeight) {

        val rowStart = yStart + row * yRowStride

        for (col in 0 until imageWidth) {

            val index =
                rowStart + col * yPixelStride

            nv21[outputOffset++] =
                yBuffer.get(index)
        }
    }

    // COPY CHROMA PLANES IN NV21 FORMAT

    val chromaWidth = imageWidth / 2
    val chromaHeight = imageHeight / 2

    val uBuffer = uPlane.buffer
    val vBuffer = vPlane.buffer

    val uRowStride = uPlane.rowStride
    val vRowStride = vPlane.rowStride

    val uPixelStride = uPlane.pixelStride
    val vPixelStride = vPlane.pixelStride

    val uStart = uBuffer.position()
    val vStart = vBuffer.position()

    for (row in 0 until chromaHeight) {

        val uRowStart =
            uStart + row * uRowStride

        val vRowStart =
            vStart + row * vRowStride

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

    // CONVERT YUV IMAGE TO JPEG

    val yuvImage = YuvImage(
        nv21,
        ImageFormat.NV21,
        imageWidth,
        imageHeight,
        null
    )

    val jpegBytes = ByteArrayOutputStream().use {

        val success = yuvImage.compressToJpeg(
            Rect(
                0,
                0,
                imageWidth,
                imageHeight
            ),
            95,
            it
        )

        check(success) {
            "Camera JPEG conversion failed"
        }

        it.toByteArray()
    }

    // DECODE BITMAP

    val originalBitmap =
        BitmapFactory.decodeByteArray(
            jpegBytes,
            0,
            jpegBytes.size
        ) ?: throw IllegalStateException(
            "Unable to decode camera frame"
        )

    // APPLY CAMERAX ROTATION

    val correctedBitmap = if (
        rotationDegrees == 0
    ) {

        originalBitmap

    } else {

        val rotationMatrix = Matrix().apply {

            postRotate(
                rotationDegrees.toFloat()
            )
        }

        Bitmap.createBitmap(
            originalBitmap,
            0,
            0,
            originalBitmap.width,
            originalBitmap.height,
            rotationMatrix,
            true
        )
    }

    // VERIFY ROTATION

    Log.d(
        "ImageUtils",
        "ROTATION_CHECK | " +
                "Rotation: $rotationDegrees | " +
                "Before: ${originalBitmap.width}" +
                "x${originalBitmap.height} | " +
                "After: ${correctedBitmap.width}" +
                "x${correctedBitmap.height}"
    )

    if (correctedBitmap !== originalBitmap) {

        originalBitmap.recycle()
    }

    return correctedBitmap
}