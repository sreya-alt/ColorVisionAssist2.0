package com.buggy.colorvisionassist.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.ui.viewinterop.AndroidView
import com.buggy.colorvisionassist.camera.CameraManager
import com.buggy.colorvisionassist.detector.DetectionResult
import androidx.compose.foundation.layout.height

@Composable
fun CameraScreen(
    onBack: () -> Unit = {},
            onOpenSettings: () -> Unit = {},
    detectionThreshold: Float = 0.60f,
    enhancementStrength: Float = 0.5f,
            protanopiaEnhancement: Boolean = true,
    autoEnhancement: Boolean = true
) {

    BackHandler {
        onBack()
    }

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

    val cameraManager = remember(
        detectionThreshold,
        enhancementStrength,
        protanopiaEnhancement,
        autoEnhancement
    ) {
        CameraManager(
            context = context,
            lifecycleOwner = lifecycleOwner,
            onResult = { result ->
                detectionResult = result
            },
            detectionThreshold = detectionThreshold,
            enhancementStrength = enhancementStrength,
            protanopiaEnhancement = protanopiaEnhancement,
            autoEnhancement = autoEnhancement
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            cameraManager.shutdown()
        }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            hasCameraPermission = granted
        }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    /*
     * ---------------------------------------------------------
     * CAMERA PERMISSION
     * ---------------------------------------------------------
     */

    if (!hasCameraPermission) {

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {

            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(48.dp)
                )

                Spacer(
                    modifier = Modifier.size(16.dp)
                )

                Text(
                    text = "Camera permission required",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(
                    modifier = Modifier.size(6.dp)
                )

                Text(
                    text = "Allow camera access to use ColorVision Assist",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp
                )
            }
        }

        return
    }

    /*
     * ---------------------------------------------------------
     * MAIN CAMERA SCREEN
     * ---------------------------------------------------------
     */

    Box(
        modifier = Modifier.fillMaxSize()
    ) {

        /*
         * -----------------------------------------------------
         * CAMERA PREVIEW
         * -----------------------------------------------------
         */

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = {
                PreviewView(context).apply {

                    scaleType =
                        PreviewView.ScaleType.FIT_CENTER

                    cameraManager.startCamera(this)
                }
            }
        )

        /*
         * -----------------------------------------------------
         * TOP BAR
         * -----------------------------------------------------
         */

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 12.dp,
                    vertical = 16.dp
                )
                .background(
                    color = Color.Black.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(18.dp)
                )
                .padding(
                    horizontal = 4.dp,
                    vertical = 4.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {

            IconButton(
                onClick = onOpenSettings
            ) {

                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    text = "ColorVision Assist",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    text = "Protanopia assistance",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp
                )
            }

            IconButton(
                onClick = {
                    // Settings navigation will be connected later.
                }
            ) {

                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = Color.White
                )
            }
        }

        /*
         * -----------------------------------------------------
         * DETECTION + ENHANCEMENT OVERLAY
         * -----------------------------------------------------
         */

        Canvas(
            modifier = Modifier.fillMaxSize()
        ) {

            val result = detectionResult
                ?: return@Canvas

            val bitmap = result.bitmap

            val imageWidth =
                bitmap.width.toFloat()

            val imageHeight =
                bitmap.height.toFloat()

            if (
                imageWidth <= 0f ||
                imageHeight <= 0f
            ) {
                return@Canvas
            }

            /*
             * -------------------------------------------------
             * MATCH PREVIEWVIEW FIT_CENTER
             * -------------------------------------------------
             */

            val scale = minOf(
                size.width / imageWidth,
                size.height / imageHeight
            )

            val displayedWidth =
                imageWidth * scale

            val displayedHeight =
                imageHeight * scale

            val offsetX =
                (size.width - displayedWidth) / 2f

            val offsetY =
                (size.height - displayedHeight) / 2f

            /*
             * -------------------------------------------------
             * DRAW ENHANCED ROI
             * -------------------------------------------------
             */

            result.enhancedBitmap?.let { enhancedBitmap ->

                result.roiRect?.let { roi ->

                    val destination = RectF(
                        roi.left * scale + offsetX,
                        roi.top * scale + offsetY,
                        roi.right * scale + offsetX,
                        roi.bottom * scale + offsetY
                    )

                    val paint = Paint().apply {
                        alpha = 180
                        isFilterBitmap = true
                    }

                    drawIntoCanvas { canvas ->

                        canvas.nativeCanvas.drawBitmap(
                            enhancedBitmap,
                            null,
                            destination,
                            paint
                        )
                    }
                }
            }

            /*
             * -------------------------------------------------
             * DRAW DETECTIONS
             * -------------------------------------------------
             */

            result.detections.forEach { detection ->

                val box =
                    detection.boundingBox

                val left =
                    box.left * scale + offsetX

                val top =
                    box.top * scale + offsetY

                val right =
                    box.right * scale + offsetX

                val bottom =
                    box.bottom * scale + offsetY

                /*
                 * Ignore invalid detections.
                 */

                if (
                    right <= left ||
                    bottom <= top
                ) {
                    return@forEach
                }

                /*
                 * Ignore boxes completely outside
                 * the visible camera area.
                 */

                if (
                    right < 0f ||
                    bottom < 0f ||
                    left > size.width ||
                    top > size.height
                ) {
                    return@forEach
                }

                /*
                 * -------------------------------------------------
                 * BOUNDING BOX
                 * -------------------------------------------------
                 */

                drawRect(
                    color = Color.White,
                    topLeft = Offset(
                        left,
                        top
                    ),
                    size = Size(
                        right - left,
                        bottom - top
                    ),
                    style = Stroke(
                        width = 4f
                    )
                )

                /*
                 * -------------------------------------------------
                 * OBJECT LABEL
                 * -------------------------------------------------
                 */

                drawIntoCanvas { canvas ->

                    val objectName =
                        detection.label
                            .ifBlank {
                                "Unknown"
                            }
                            .replaceFirstChar {
                                it.uppercase()
                            }

                    val confidence =
                        (
                                detection.confidence * 100
                                ).toInt()

                    val label =
                        "$objectName $confidence%"

                    val textPaint =
                        Paint().apply {

                            color =
                                android.graphics.Color.WHITE

                            textSize = 32f

                            isAntiAlias = true

                            typeface =
                                android.graphics.Typeface.DEFAULT_BOLD
                        }

                    val padding = 12f

                    val textWidth =
                        textPaint.measureText(label)

                    val textHeight = 40f

                    /*
                     * Keep label inside screen.
                     */

                    val labelLeft =
                        left.coerceIn(
                            0f,
                            (
                                    size.width -
                                            textWidth -
                                            padding * 2
                                    ).coerceAtLeast(0f)
                        )

                    /*
                     * Put label above box when possible.
                     */

                    val labelTop =
                        if (
                            top -
                            textHeight -
                            padding >= 0f
                        ) {

                            top -
                                    textHeight -
                                    padding

                        } else {

                            top
                        }

                    /*
                     * Label background.
                     */

                    val backgroundPaint =
                        Paint().apply {

                            color =
                                android.graphics.Color.argb(
                                    220,
                                    0,
                                    0,
                                    0
                                )

                            isAntiAlias = true
                        }

                    canvas.nativeCanvas.drawRoundRect(
                        RectF(
                            labelLeft,
                            labelTop,
                            labelLeft +
                                    textWidth +
                                    padding * 2,
                            labelTop +
                                    textHeight +
                                    padding
                        ),
                        10f,
                        10f,
                        backgroundPaint
                    )

                    /*
                     * Label text.
                     */

                    canvas.nativeCanvas.drawText(
                        label,
                        labelLeft + padding,
                        labelTop + textHeight,
                        textPaint
                    )
                }
            }
        }

        /*
         * ---------------------------------------------------------
         * PROTANOPIA MODE INDICATOR
         * ---------------------------------------------------------
         */

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(
                    start = 16.dp,
                    bottom = 24.dp
                )
                .background(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(18.dp)
                )
                .padding(
                    horizontal = 14.dp,
                    vertical = 9.dp
                )
        ) {

            Column {

                Text(
                    text = "PROTANOPIA MODE",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(
                    modifier = Modifier.height(2.dp)
                )

                Text(
                    text = "Active",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        /*
         * ---------------------------------------------------------
         * ENHANCEMENT STATUS
         * ---------------------------------------------------------
         */

        if (detectionResult?.enhancedBitmap != null) {

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = 16.dp,
                        bottom = 24.dp
                    )
                    .background(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .padding(
                        horizontal = 14.dp,
                        vertical = 9.dp
                    )
            ) {

                Row(
                    verticalAlignment =
                        Alignment.CenterVertically
                ) {

                    Text(
                        text = "✓",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(
                        modifier = Modifier.size(6.dp)
                    )

                    Text(
                        text = "Enhanced",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}