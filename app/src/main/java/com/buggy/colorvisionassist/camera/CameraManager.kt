
package com.buggy.colorvisionassist.camera

import android.content.Context
import android.util.Log
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.buggy.colorvisionassist.detector.DetectionResult
import com.buggy.colorvisionassist.detector.YOLODetector
import java.util.concurrent.Executors

class CameraManager(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val onResult: (DetectionResult) -> Unit,
    private val detectionThreshold: Float = 0.50f,
    private val enhancementStrength: Float = 0.5f,
    private val protanopiaEnhancement: Boolean = true,
    private val autoEnhancement: Boolean = true,
    private val adaptiveEnhancement: Boolean = true,
    private val manualRegionController: ManualRegionController =
        ManualRegionController()
) {

    companion object {

        private const val TAG = "CameraManager"
    }

    private val cameraExecutor =
        Executors.newSingleThreadExecutor()

    private val mainExecutor =
        ContextCompat.getMainExecutor(context)

    private var cameraProvider:
            ProcessCameraProvider? = null

    private var detector:
            YOLODetector? = null

    private var previewUseCase:
            Preview? = null

    private var analysisUseCase:
            ImageAnalysis? = null

    @Volatile
    private var isShutdown = false

    private var isStarting = false

    fun startCamera(
        previewView: PreviewView
    ) {

        if (
            isShutdown ||
            isStarting ||
            analysisUseCase != null
        ) {
            return
        }

        isStarting = true

        val cameraProviderFuture =
            ProcessCameraProvider.getInstance(context)

        cameraProviderFuture.addListener({

            if (isShutdown) {

                isStarting = false

                return@addListener
            }

            try {

                val provider =
                    cameraProviderFuture.get()

                cameraProvider = provider

                val rotation =
                    previewView.display?.rotation
                        ?: Surface.ROTATION_0

                val safeThreshold =

                    if (detectionThreshold.isFinite()) {

                        detectionThreshold.coerceIn(
                            0f,
                            1f
                        )

                    } else {

                        0.50f
                    }

                val safeStrength =

                    if (enhancementStrength.isFinite()) {

                        enhancementStrength.coerceIn(
                            0f,
                            1f
                        )

                    } else {

                        0.5f
                    }

                // STEP 1:
                // Configure camera preview.

                val preview =
                    Preview.Builder()
                        .setTargetRotation(rotation)
                        .build()
                        .also {

                            it.surfaceProvider =
                                previewView.surfaceProvider
                        }

                previewUseCase = preview

                // STEP 2:
                // Configure image analysis.

                val imageAnalysis =
                    ImageAnalysis.Builder()
                        .setTargetRotation(rotation)
                        .setBackpressureStrategy(
                            ImageAnalysis
                                .STRATEGY_KEEP_ONLY_LATEST
                        )
                        .build()

                analysisUseCase = imageAnalysis

                // STEP 3:
                // Initialize trained YOLOv8n model.

                val yoloDetector =
                    YOLODetector(
                        context = context,

                        confidenceThreshold =
                            safeThreshold,

                        iouThreshold = 0.45f
                    )

                detector = yoloDetector

                // STEP 4:
                // Initialize FrameAnalyzer V3.
                //
                // The same ManualRegionController
                // is shared with the camera UI.

                val frameAnalyzer =
                    FrameAnalyzer(

                        detector = yoloDetector,

                        onResult = { result ->

                            if (!isShutdown) {

                                onResult(result)
                            }
                        },

                        detectionThreshold =
                            safeThreshold,

                        enhancementStrength =
                            safeStrength,

                        protanopiaEnhancement =
                            protanopiaEnhancement,

                        autoEnhancement =
                            autoEnhancement,

                        adaptiveEnhancement =
                            adaptiveEnhancement,

                        manualRegionController =
                            manualRegionController
                    )

                imageAnalysis.setAnalyzer(
                    cameraExecutor,
                    frameAnalyzer
                )

                // STEP 5:
                // Bind preview and analysis.

                provider.unbindAll()

                provider.bindToLifecycle(
                    lifecycleOwner,

                    CameraSelector.DEFAULT_BACK_CAMERA,

                    preview,

                    imageAnalysis
                )

                // STEP 6:
                // Read initial region configuration.

                val regionState =
                    manualRegionController.getState()

                val regionMode = when {

                    !regionState.manualMode ->
                        "AUTO"

                    regionState.region == null ->
                        "MANUAL_PENDING"

                    else ->
                        "MANUAL"
                }

                // STEP 7:
                // Log camera configuration.

                Log.d(
                    TAG,

                    "CAMERA_READY_V3 | " +

                            "Threshold: $safeThreshold | " +

                            "NMS: 0.45 | " +

                            "Manual strength: $safeStrength | " +

                            "Protanopia: $protanopiaEnhancement | " +

                            "Auto enhancement: $autoEnhancement | " +

                            "Adaptive mode: $adaptiveEnhancement | " +

                            "Region mode: $regionMode | " +

                            "Region revision: ${regionState.revision} | " +

                            "Rotation: $rotation | " +

                            "Camera: BACK | " +

                            "Strategy: KEEP_ONLY_LATEST"
                )

            } catch (e: Exception) {

                Log.e(
                    TAG,
                    "CAMERA_START_FAILED",
                    e
                )

                releaseCameraResources()

            } finally {

                isStarting = false
            }

        }, mainExecutor)
    }

    // ----------------------------------------
    // RELEASE CAMERA RESOURCES
    // ----------------------------------------

    private fun releaseCameraResources() {

        // Stop receiving new frames.

        analysisUseCase?.clearAnalyzer()

        // Unbind only this manager's use cases.

        val preview = previewUseCase

        val analysis = analysisUseCase

        try {

            if (
                preview != null &&
                analysis != null
            ) {

                cameraProvider?.unbind(
                    preview,
                    analysis
                )

            } else if (preview != null) {

                cameraProvider?.unbind(preview)

            } else if (analysis != null) {

                cameraProvider?.unbind(analysis)
            }

        } catch (e: Exception) {

            Log.e(
                TAG,
                "CAMERA_UNBIND_FAILED",
                e
            )
        }

        // Release references.

        previewUseCase = null

        analysisUseCase = null

        cameraProvider = null

        // Close detector after queued analysis
        // operations finish.

        val oldDetector = detector

        detector = null

        if (oldDetector != null) {

            if (!cameraExecutor.isShutdown) {

                cameraExecutor.execute {

                    try {

                        oldDetector.close()

                    } catch (e: Exception) {

                        Log.e(
                            TAG,
                            "DETECTOR_CLOSE_FAILED",
                            e
                        )
                    }
                }

            } else {

                try {

                    oldDetector.close()

                } catch (e: Exception) {

                    Log.e(
                        TAG,
                        "DETECTOR_CLOSE_FAILED",
                        e
                    )
                }
            }
        }
    }

    // ----------------------------------------
    // CAMERA SHUTDOWN
    // ----------------------------------------

    fun shutdown() {

        if (isShutdown) {

            return
        }

        isShutdown = true

        mainExecutor.execute {

            releaseCameraResources()

            cameraExecutor.shutdown()

            Log.d(
                TAG,
                "CAMERA_SHUTDOWN_COMPLETED"
            )
        }
    }
}
