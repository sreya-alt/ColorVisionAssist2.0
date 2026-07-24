package com.buggy.colorvisionassist.ui

import com.buggy.colorvisionassist.utils.cropBitmap
import com.buggy.colorvisionassist.detector.DetectionResult
import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.buggy.colorvisionassist.camera.CameraManager
import com.buggy.colorvisionassist.detector.ObjectDetectorHelper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke

@Composable
fun CameraScreen() {

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var detectionResult by remember {
        mutableStateOf<DetectionResult?>(null)
    }

    val cameraManager = remember {
        CameraManager(
            context = context,
            lifecycleOwner = lifecycleOwner,
            onResult = { result ->
                detectionResult = result
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            cameraManager.shutdown()
        }
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    if (hasCameraPermission) {

        Box(
            modifier = Modifier.fillMaxSize()
        ) {

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = {

                    val previewView = PreviewView(context)

                    previewView.layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )

                    cameraManager.startCamera(previewView)

                    previewView
                }
            )

            Canvas(
                modifier = Modifier.fillMaxSize()
            ) {

                val bundle = detectionResult?.resultBundle ?: return@Canvas

                val detectorWidth = bundle.inputImageWidth.toFloat()
                val detectorHeight = bundle.inputImageHeight.toFloat()

                val scaleX = size.width / detectorWidth
                val scaleY = size.height / detectorHeight

                bundle.results.forEach { result ->

                    result.detections().forEach { detection ->

                        val box = detection.boundingBox()

                        val bitmap = detectionResult?.bitmap

                        if (bitmap != null) {
                            val croppedBitmap = cropBitmap(bitmap, box)

                            android.util.Log.d(
                                "ROI",
                                "Cropped bitmap: ${croppedBitmap.width} x ${croppedBitmap.height}"
                            )
                        }

                        drawRect(
                            color = Color.Red,
                            topLeft = Offset(
                                x = box.left * scaleX,
                                y = box.top * scaleY
                            ),
                            size = Size(
                                width = box.width() * scaleX,
                                height = box.height() * scaleY
                            ),
                            style = Stroke(width = 4f)
                        )
                    }
                }
            }
        }

    } else {

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Camera permission required")
        }
    }
}