package com.buggy.colorvisionassist.camera

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.buggy.colorvisionassist.detector.DetectionResult
import com.buggy.colorvisionassist.detector.ObjectDetectorHelper
import java.util.concurrent.Executors

class CameraManager(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val onResult: (DetectionResult) -> Unit,
    private val detectionThreshold: Float =
        ObjectDetectorHelper.THRESHOLD_DEFAULT,
    private val enhancementStrength: Float = 0.5f,
    private val protanopiaEnhancement: Boolean = true,
    private val autoEnhancement: Boolean = true
) {

    private val cameraExecutor =
        Executors.newSingleThreadExecutor()

    fun startCamera(
        previewView: PreviewView
    ) {

        val cameraProviderFuture =
            ProcessCameraProvider.getInstance(context)

        cameraProviderFuture.addListener({

            val cameraProvider =
                cameraProviderFuture.get()

            val rotation =
                previewView.display.rotation

            /*
             * --------------------------------------------------
             * Preview
             * --------------------------------------------------
             */

            val preview =
                Preview.Builder()
                    .setTargetRotation(rotation)
                    .build()
                    .also {

                        it.surfaceProvider =
                            previewView.surfaceProvider
                    }

            /*
             * --------------------------------------------------
             * Image Analysis
             * --------------------------------------------------
             */

            val imageAnalysis =
                ImageAnalysis.Builder()
                    .setTargetRotation(rotation)
                    .setBackpressureStrategy(
                        ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                    )
                    .build()

            /*
             * --------------------------------------------------
             * Detector
             * --------------------------------------------------
             */

            val detector =
                ObjectDetectorHelper(
                    context = context,
                    threshold = detectionThreshold
                )

            /*
             * --------------------------------------------------
             * Analyzer
             * --------------------------------------------------
             */

            imageAnalysis.setAnalyzer(
                cameraExecutor,
                FrameAnalyzer(
                    detector = detector,
                    onResult = onResult,
                    detectionThreshold = detectionThreshold,
                    enhancementStrength = enhancementStrength,
                    protanopiaEnhancement = protanopiaEnhancement,
                    autoEnhancement = autoEnhancement
                )
            )

            /*
             * --------------------------------------------------
             * Bind camera
             * --------------------------------------------------
             */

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