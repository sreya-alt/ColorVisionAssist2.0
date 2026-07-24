package com.buggy.colorvisionassist.camera

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.buggy.colorvisionassist.detector.ObjectDetectorHelper
import java.util.concurrent.Executors
import com.buggy.colorvisionassist.detector.DetectionResult

class CameraManager(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val onResult: (DetectionResult) -> Unit
) {

    // Background thread for image analysis
    private val cameraExecutor = Executors.newSingleThreadExecutor()

    fun startCamera(previewView: PreviewView) {

        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

        cameraProviderFuture.addListener({

            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder()
                .build()
                .also {
                    it.surfaceProvider = previewView.surfaceProvider
                }

            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(
                    ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                )
                .build()

            val detector = ObjectDetectorHelper(
                context = context
            )

            imageAnalysis.setAnalyzer(
                cameraExecutor,
                FrameAnalyzer(
                    detector = detector,
                    onResult = onResult
                )
            )

            cameraProvider.unbindAll()

            cameraProvider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                imageAnalysis
            )

        }, ContextCompat.getMainExecutor(context))
    }

    fun shutdown() {
        cameraExecutor.shutdown()
    }
}