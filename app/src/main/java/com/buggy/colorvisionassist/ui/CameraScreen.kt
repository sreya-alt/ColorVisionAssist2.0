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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.buggy.colorvisionassist.camera.CameraManager
import com.buggy.colorvisionassist.camera.ManualRegionController
import com.buggy.colorvisionassist.detector.DetectionResult
import com.buggy.colorvisionassist.processing.ColorAnalyzer
import com.buggy.colorvisionassist.processing.VoiceAssistant
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CameraScreen(
    onBack: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    detectionThreshold: Float = 0.50f,
    enhancementStrength: Float = 0.5f,
    protanopiaEnhancement: Boolean = true,
    autoEnhancement: Boolean = true,
    adaptiveEnhancement: Boolean = true,
    voiceAssistance: Boolean = true
) {

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val accentColor = Color(0xFF168B80)
    val panelColor = Color(0xFF181C20)
    val secondaryTextColor = Color(0xFFB8C1C8)

    // ----------------------------------------
    // MANUAL REGION STATE
    // ----------------------------------------

    val manualRegionController = remember {
        ManualRegionController()
    }

    var isSelecting by remember {
        mutableStateOf(false)
    }

    var isManualRegionActive by remember {
        mutableStateOf(false)
    }

    var dragStart by remember {
        mutableStateOf<Offset?>(null)
    }

    var dragEnd by remember {
        mutableStateOf<Offset?>(null)
    }

    var activeRegion by remember {
        mutableStateOf<RectF?>(null)
    }

    var selectionError by remember {
        mutableStateOf<String?>(null)
    }

    val colorAnalyzer = remember { ColorAnalyzer() }
    val voiceAssistant = remember(context) { VoiceAssistant(context) }
    val currentVoiceEnabled by rememberUpdatedState(voiceAssistance)
    var colorResult by remember { mutableStateOf<ColorAnalyzer.ColorResult?>(null) }
    var colorError by remember { mutableStateOf<String?>(null) }
    var colorPoint by remember { mutableStateOf<Offset?>(null) }

    DisposableEffect(voiceAssistant) {
        onDispose { voiceAssistant.release() }
    }

    LaunchedEffect(voiceAssistant, voiceAssistance) {
        voiceAssistant.setEnabled(voiceAssistance)
    }

    fun dismissColor() {
        colorResult = null
        colorError = null
        colorPoint = null
        voiceAssistant.stop()
    }

    fun clearManualRegion() {

        manualRegionController.clearRegion()

        isSelecting = false

        isManualRegionActive = false

        dragStart = null

        dragEnd = null

        activeRegion = null

        selectionError = null
    }

    fun startManualSelection() {

        dismissColor()

        manualRegionController.startSelection()

        isSelecting = true

        isManualRegionActive = false

        dragStart = null

        dragEnd = null

        activeRegion = null

        selectionError = null
    }

    fun applyManualRegion() {

        val start = dragStart
        val end = dragEnd

        if (start == null || end == null) {

            selectionError =
                "Drag over the region you want to enhance."

            return
        }

        val success =
            manualRegionController.setRegion(
                left = start.x,
                top = start.y,
                right = end.x,
                bottom = end.y
            )

        if (success) {

            activeRegion =
                manualRegionController.getState().region

            isSelecting = false

            isManualRegionActive = true

            dragStart = null

            dragEnd = null

            selectionError = null

        } else {

            selectionError =
                "Region is too small. Select a larger area."
        }
    }

    BackHandler {

        if (isSelecting) {

            clearManualRegion()

        } else {

            onBack()
        }
    }

    // ----------------------------------------
    // CAMERA PERMISSION
    // ----------------------------------------

    var hasCameraPermission by remember {

        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val safeThreshold =

        if (detectionThreshold.isFinite()) {

            detectionThreshold.coerceIn(0f, 1f)

        } else {

            0.50f
        }

    val safeStrength =

        if (enhancementStrength.isFinite()) {

            enhancementStrength.coerceIn(0f, 1f)

        } else {

            0.5f
        }

    val strengthEnabled =
        adaptiveEnhancement || safeStrength > 0f

    val assistanceEnabled =

        protanopiaEnhancement &&
                strengthEnabled &&
                !isSelecting &&
                (isManualRegionActive || autoEnhancement)

    // ----------------------------------------
    // FRAME STATE
    // ----------------------------------------

    val resultState = remember(
        context,
        lifecycleOwner,
        safeThreshold,
        safeStrength,
        protanopiaEnhancement,
        autoEnhancement,
        adaptiveEnhancement
    ) {
        mutableStateOf<DetectionResult?>(null)
    }

    val detectionResult = resultState.value

    val mainExecutor = remember(context) {

        ContextCompat.getMainExecutor(context)
    }

    val bitmapPaint = remember {

        Paint(
            Paint.ANTI_ALIAS_FLAG or
                    Paint.FILTER_BITMAP_FLAG
        ).apply {

            alpha = 255
        }
    }

    // ----------------------------------------
    // CAMERA MANAGER V3
    // ----------------------------------------

    val cameraManager = remember(
        context,
        lifecycleOwner,
        safeThreshold,
        safeStrength,
        protanopiaEnhancement,
        autoEnhancement,
        adaptiveEnhancement,
        manualRegionController
    ) {

        CameraManager(

            context = context,

            lifecycleOwner = lifecycleOwner,

            onResult = { result ->

                mainExecutor.execute {

                    resultState.value = result
                }
            },

            detectionThreshold = safeThreshold,

            enhancementStrength = safeStrength,

            protanopiaEnhancement =
                protanopiaEnhancement,

            autoEnhancement =
                autoEnhancement,

            adaptiveEnhancement =
                adaptiveEnhancement,

            manualRegionController =
                manualRegionController
        )
    }

    DisposableEffect(cameraManager) {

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

            permissionLauncher.launch(
                Manifest.permission.CAMERA
            )
        }
    }

    // ----------------------------------------
    // CAMERA PERMISSION SCREEN
    // ----------------------------------------

    if (!hasCameraPermission) {

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .safeDrawingPadding()
                .padding(24.dp),

            contentAlignment = Alignment.Center
        ) {

            Column(
                horizontalAlignment =
                    Alignment.CenterHorizontally
            ) {

                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .background(
                            color = panelColor,
                            shape = CircleShape
                        ),

                    contentAlignment = Alignment.Center
                ) {

                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                }

                Spacer(Modifier.height(24.dp))

                Text(
                    text = "Camera permission required",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    text = "Allow camera access to use live colour vision assistance.",
                    color = secondaryTextColor,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(24.dp))

                Button(
                    onClick = {

                        permissionLauncher.launch(
                            Manifest.permission.CAMERA
                        )
                    }
                ) {

                    Text("Allow camera")
                }

                Spacer(Modifier.height(12.dp))

                IconButton(onClick = onBack) {

                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Go back",
                        tint = Color.White
                    )
                }
            }
        }

        return
    }

    // ----------------------------------------
    // MAIN CAMERA SCREEN
    // ----------------------------------------

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {

        // Keep CameraX preview connected.

        key(cameraManager) {

            AndroidView(
                modifier = Modifier.fillMaxSize(),

                factory = { viewContext ->

                    PreviewView(viewContext).apply {

                        implementationMode =
                            PreviewView
                                .ImplementationMode
                                .COMPATIBLE

                        scaleType =
                            PreviewView
                                .ScaleType
                                .FIT_CENTER

                        cameraManager.startCamera(this)
                    }
                }
            )
        }

        // ----------------------------------------
        // SINGLE FRAME RENDERING
        // ----------------------------------------

        Canvas(
            modifier = Modifier.fillMaxSize().then(
                if (isSelecting) Modifier else Modifier.pointerInput(resultState, voiceAssistant) {
                    detectTapGestures { position ->
                        val bitmap = resultState.value?.bitmap
                            ?: return@detectTapGestures
                        if (bitmap.isRecycled) return@detectTapGestures
                        val frame = calculateFrameDestination(
                            size.width.toFloat(), size.height.toFloat(),
                            bitmap.width, bitmap.height
                        ) ?: return@detectTapGestures
                        if (!frame.contains(position.x, position.y)) return@detectTapGestures
                        val point = normalizePosition(position, frame)
                        val x = (point.x * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
                        val y = (point.y * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
                        try {
                            val identified = colorAnalyzer.analyzeColor(bitmap, x, y)
                            colorResult = identified
                            colorPoint = point
                            colorError = null
                            if (currentVoiceEnabled) voiceAssistant.speakColor(identified)
                        } catch (e: Exception) {
                            dismissColor()
                            colorError = "Unable to identify colour. Try again."
                            android.util.Log.e("CameraScreen", "COLOR_ID_FAILED", e)
                        }
                    }
                }
            )
        ) {

            val result =
                resultState.value ?: return@Canvas

            val originalBitmap = result.bitmap

            if (originalBitmap.isRecycled) {

                return@Canvas
            }

            val frameDestination =
                calculateFrameDestination(
                    canvasWidth = size.width,
                    canvasHeight = size.height,
                    imageWidth = originalBitmap.width,
                    imageHeight = originalBitmap.height
                ) ?: return@Canvas

            val scale =
                frameDestination.width() /
                        originalBitmap.width.toFloat()

            val offsetX = frameDestination.left

            val offsetY = frameDestination.top

            drawRect(color = Color.Black)

            drawIntoCanvas { canvas ->

                val nativeCanvas = canvas.nativeCanvas

                // Draw original frame.

                nativeCanvas.drawBitmap(
                    originalBitmap,
                    null,
                    frameDestination,
                    bitmapPaint
                )

                val enhancedBitmap =
                    result.enhancedBitmap

                val roi =
                    result.roiRect

                // Validate ROI against the current
                // selection mode before rendering.

                val validRegion =
                    isResultRegionValid(
                        result = result,
                        manualMode = isManualRegionActive,
                        selectedRegion = activeRegion
                    )

                if (
                    assistanceEnabled &&
                    validRegion &&
                    enhancedBitmap != null &&
                    !enhancedBitmap.isRecycled &&
                    roi != null &&
                    roi.width() > 0f &&
                    roi.height() > 0f
                ) {

                    val enhancedDestination = RectF(

                        roi.left * scale + offsetX,

                        roi.top * scale + offsetY,

                        roi.right * scale + offsetX,

                        roi.bottom * scale + offsetY
                    )

                    val savedState =
                        nativeCanvas.save()

                    try {

                        nativeCanvas.clipRect(
                            frameDestination
                        )

                        nativeCanvas.clipRect(
                            enhancedDestination
                        )

                        nativeCanvas.drawBitmap(
                            enhancedBitmap,
                            null,
                            enhancedDestination,
                            bitmapPaint
                        )

                    } finally {

                        nativeCanvas.restoreToCount(
                            savedState
                        )
                    }
                }
            }
        }

        // Marker for the last sampled screen position (not object tracking).
        if (!isSelecting) {
            Canvas(Modifier.fillMaxSize()) {
                val point = colorPoint ?: return@Canvas
                val bitmap = resultState.value?.bitmap ?: return@Canvas
                if (bitmap.isRecycled) return@Canvas
                val frame = calculateFrameDestination(size.width, size.height,
                    bitmap.width, bitmap.height) ?: return@Canvas
                val center = Offset(frame.left + point.x * frame.width(),
                    frame.top + point.y * frame.height())
                drawCircle(Color.Black, 12.dp.toPx(), center, style = Stroke(4.dp.toPx()))
                drawCircle(Color.White, 12.dp.toPx(), center, style = Stroke(2.dp.toPx()))
            }
        }

        // ----------------------------------------
        // MANUAL REGION SELECTION OVERLAY
        // ----------------------------------------

        if (isSelecting) {

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(resultState) {

                        var gestureFrame: RectF? = null

                        var gesturePosition = Offset.Zero

                        detectDragGestures(

                            onDragStart = { position ->

                                val bitmap =
                                    resultState.value?.bitmap

                                val frame =

                                    if (
                                        bitmap != null &&
                                        !bitmap.isRecycled
                                    ) {

                                        calculateFrameDestination(
                                            canvasWidth =
                                                size.width.toFloat(),

                                            canvasHeight =
                                                size.height.toFloat(),

                                            imageWidth =
                                                bitmap.width,

                                            imageHeight =
                                                bitmap.height
                                        )

                                    } else {

                                        null
                                    }

                                gestureFrame = null

                                if (
                                    frame != null &&
                                    frame.contains(
                                        position.x,
                                        position.y
                                    )
                                ) {

                                    gestureFrame = frame

                                    gesturePosition = position

                                    val normalized =
                                        normalizePosition(
                                            position,
                                            frame
                                        )

                                    dragStart = normalized

                                    dragEnd = normalized

                                    selectionError = null

                                } else {

                                    dragStart = null

                                    dragEnd = null

                                    selectionError =
                                        "Start dragging inside the camera image."
                                }
                            },

                            onDrag = { change, dragAmount ->

                                change.consume()

                                val frame = gestureFrame

                                if (frame != null) {

                                    gesturePosition +=
                                        dragAmount

                                    dragEnd =
                                        normalizePosition(
                                            gesturePosition,
                                            frame
                                        )
                                }
                            },

                            onDragEnd = {

                                gestureFrame = null
                            },

                            onDragCancel = {

                                gestureFrame = null

                                dragStart = null

                                dragEnd = null
                            }
                        )
                    }
            ) {

                val bitmap =
                    resultState.value?.bitmap

                if (
                    bitmap == null ||
                    bitmap.isRecycled
                ) {

                    return@Canvas
                }

                val frame =
                    calculateFrameDestination(
                        canvasWidth = size.width,
                        canvasHeight = size.height,
                        imageWidth = bitmap.width,
                        imageHeight = bitmap.height
                    ) ?: return@Canvas

                val start = dragStart

                val end = dragEnd

                if (start != null && end != null) {

                    val left =
                        minOf(start.x, end.x) *
                                frame.width() +
                                frame.left

                    val top =
                        minOf(start.y, end.y) *
                                frame.height() +
                                frame.top

                    val right =
                        maxOf(start.x, end.x) *
                                frame.width() +
                                frame.left

                    val bottom =
                        maxOf(start.y, end.y) *
                                frame.height() +
                                frame.top

                    val selectionWidth =
                        right - left

                    val selectionHeight =
                        bottom - top

                    if (
                        selectionWidth > 0f &&
                        selectionHeight > 0f
                    ) {

                        val selectionOffset =
                            Offset(left, top)

                        val selectionSize =
                            Size(
                                selectionWidth,
                                selectionHeight
                            )

                        // Light selection tint.

                        drawRect(
                            color = accentColor.copy(
                                alpha = 0.18f
                            ),

                            topLeft = selectionOffset,

                            size = selectionSize
                        )

                        // Visible border only while
                        // the user selects a region.

                        drawRect(
                            color = Color.White,

                            topLeft = selectionOffset,

                            size = selectionSize,

                            style = Stroke(
                                width = 2.dp.toPx()
                            )
                        )

                        val handleRadius =
                            4.dp.toPx()

                        val corners = listOf(

                            Offset(left, top),

                            Offset(right, top),

                            Offset(left, bottom),

                            Offset(right, bottom)
                        )

                        corners.forEach { corner ->

                            drawCircle(
                                color = Color.White,

                                radius = handleRadius,

                                center = corner
                            )
                        }
                    }
                }
            }
        }

        // ----------------------------------------
        // TOP NAVIGATION BAR
        // ----------------------------------------

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(
                    horizontal = 16.dp,
                    vertical = 10.dp
                )
                .background(
                    color = panelColor.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(22.dp)
                )
                .padding(
                    horizontal = 8.dp,
                    vertical = 8.dp
                ),

            verticalAlignment = Alignment.CenterVertically
        ) {

            IconButton(
                onClick = {

                    if (isSelecting) {

                        clearManualRegion()

                    } else {

                        onBack()
                    }
                },

                modifier = Modifier
                    .size(48.dp)
                    .background(
                        color = Color.White.copy(
                            alpha = 0.08f
                        ),
                        shape = CircleShape
                    )
            ) {

                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "Go back",
                    tint = Color.White
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    text = "ColorVision Assist",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(3.dp))

                Text(
                    text = when {

                        isSelecting ->
                            "Drag to select a region"

                        isManualRegionActive ->
                            "Manual region assistance"

                        else ->
                            "Live colour vision assistance"
                    },

                    color = secondaryTextColor,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            IconButton(
                onClick = {

                    if (isSelecting) {

                        clearManualRegion()
                    }

                    onOpenSettings()
                },

                modifier = Modifier
                    .size(48.dp)
                    .background(
                        color = Color.White.copy(
                            alpha = 0.08f
                        ),
                        shape = CircleShape
                    )
            ) {

                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Open camera settings",
                    tint = Color.White
                )
            }
        }

        // ----------------------------------------
        // CAMERA STATUS
        // ----------------------------------------

        val isEnhanced =

            assistanceEnabled &&

                    detectionResult != null &&

                    detectionResult.enhancedBitmap
                        ?.isRecycled == false &&

                    isResultRegionValid(
                        result = detectionResult,
                        manualMode = isManualRegionActive,
                        selectedRegion = activeRegion
                    )

        val status = when {

            detectionResult == null ->
                "Starting"

            isSelecting ->
                "Selecting"

            isEnhanced ->
                "Enhanced"

            else ->
                "Live"
        }

        val modeText = when {

            isSelecting ->
                "Select region"

            !protanopiaEnhancement ->
                "Normal mode"

            isManualRegionActive ->
                "Manual region"

            !autoEnhancement ->
                "Auto enhancement off"

            !strengthEnabled ->
                "Enhancement off"

            else ->
                "Automatic region"
        }

        val modeDescription = when {

            isSelecting ->
                "Drag across the object, then tap Apply"

            !assistanceEnabled ->
                "Original camera colours"

            adaptiveEnhancement ->
                "Protanopia - adaptive strength"

            else ->
                "Protanopia - ${(safeStrength * 100).roundToInt()}% strength"
        }

        val statusDotColor = when {

            detectionResult == null ||
                    isSelecting ->
                Color(0xFFF4C76B)

            isEnhanced ->
                Color(0xFF8EF0CF)

            else ->
                secondaryTextColor
        }

        // ----------------------------------------
        // BOTTOM CONTROL PANEL
        // ----------------------------------------

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(
                    horizontal = 16.dp,
                    vertical = 12.dp
                )
                .background(
                    color = panelColor.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(20.dp)
                )
                .padding(
                    horizontal = 16.dp,
                    vertical = 12.dp
                )
        ) {

            Row(
                verticalAlignment =
                    Alignment.CenterVertically
            ) {

                Column(
                    modifier = Modifier.weight(1f)
                ) {

                    Text(
                        text = modeText,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(4.dp))

                    Text(
                        text = modeDescription,
                        color = secondaryTextColor,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(8.dp))

                Row(
                    modifier = Modifier
                        .background(
                            color = if (isEnhanced) {

                                accentColor

                            } else {

                                Color.White.copy(
                                    alpha = 0.08f
                                )
                            },

                            shape = RoundedCornerShape(50)
                        )
                        .padding(
                            horizontal = 12.dp,
                            vertical = 10.dp
                        ),

                    verticalAlignment =
                        Alignment.CenterVertically
                ) {

                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                color = statusDotColor,
                                shape = CircleShape
                            )
                    )

                    Spacer(Modifier.width(7.dp))

                    Text(
                        text = status,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (!isSelecting) {
                colorResult?.let { identified ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(36.dp)
                            .background(Color(identified.colorInt), RoundedCornerShape(8.dp))
                            .border(1.dp, Color.White, RoundedCornerShape(8.dp)))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(identified.colorName, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(identified.rgbText, color = secondaryTextColor, fontSize = 11.sp)
                            Text(identified.hex, color = secondaryTextColor, fontSize = 11.sp)
                        }
                        if (voiceAssistance) {
                            androidx.compose.material3.TextButton(onClick = {
                                voiceAssistant.speakColor(identified)
                            }) { Text("Speak", color = Color.White) }
                        }
                        androidx.compose.material3.TextButton(onClick = { dismissColor() }) {
                            Text("Clear", color = Color.White)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Text(colorError ?: "Tap the camera image to identify a colour",
                    color = secondaryTextColor, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
            }

            if (isSelecting) {

                selectionError?.let { message ->

                    Text(
                        text = message,
                        color = Color(0xFFF4C76B),
                        fontSize = 12.sp
                    )

                    Spacer(Modifier.height(8.dp))
                }

                val start = dragStart

                val end = dragEnd

                val validSelection =

                    start != null &&
                            end != null &&
                            abs(end.x - start.x) >= 0.03f &&
                            abs(end.y - start.y) >= 0.03f

                Row(
                    modifier = Modifier.fillMaxWidth(),

                    horizontalArrangement =
                        Arrangement.spacedBy(8.dp)
                ) {

                    OutlinedButton(
                        onClick = {
                            clearManualRegion()
                        },

                        modifier = Modifier.weight(1f),

                        colors = ButtonDefaults
                            .outlinedButtonColors(
                                contentColor = Color.White
                            )
                    ) {

                        Text("Cancel")
                    }

                    Button(
                        onClick = {
                            applyManualRegion()
                        },

                        enabled = validSelection,

                        modifier = Modifier.weight(1f),

                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color.White
                        )
                    ) {

                        Text("Apply")
                    }
                }

            } else if (isManualRegionActive) {

                Row(
                    modifier = Modifier.fillMaxWidth(),

                    horizontalArrangement =
                        Arrangement.spacedBy(8.dp)
                ) {

                    OutlinedButton(
                        onClick = {

                            clearManualRegion()
                        },

                        modifier = Modifier.weight(1f),

                        colors = ButtonDefaults
                            .outlinedButtonColors(
                                contentColor = Color.White
                            )
                    ) {

                        Text("Clear Region")
                    }

                    Button(
                        onClick = {

                            startManualSelection()
                        },

                        enabled = protanopiaEnhancement &&
                                strengthEnabled,

                        modifier = Modifier.weight(1f),

                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color.White
                        )
                    ) {

                        Text("Reselect")
                    }
                }

            } else {

                Button(
                    onClick = {

                        startManualSelection()
                    },

                    enabled =
                        detectionResult != null &&
                                protanopiaEnhancement &&
                                strengthEnabled,

                    modifier = Modifier.fillMaxWidth(),

                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = Color.White
                    )
                ) {

                    Text("Select Region")
                }
            }
        }
    }
}

// ----------------------------------------
// CALCULATE DISPLAYED CAMERA FRAME
// ----------------------------------------

private fun calculateFrameDestination(
    canvasWidth: Float,
    canvasHeight: Float,
    imageWidth: Int,
    imageHeight: Int
): RectF? {

    if (
        canvasWidth <= 0f ||
        canvasHeight <= 0f ||
        imageWidth <= 0 ||
        imageHeight <= 0
    ) {

        return null
    }

    val scale = minOf(

        canvasWidth / imageWidth.toFloat(),

        canvasHeight / imageHeight.toFloat()
    )

    val displayedWidth =
        imageWidth * scale

    val displayedHeight =
        imageHeight * scale

    val offsetX =
        (canvasWidth - displayedWidth) / 2f

    val offsetY =
        (canvasHeight - displayedHeight) / 2f

    return RectF(

        offsetX,

        offsetY,

        offsetX + displayedWidth,

        offsetY + displayedHeight
    )
}

// ----------------------------------------
// CONVERT SCREEN POSITION TO NORMALIZED ROI
// ----------------------------------------

private fun normalizePosition(
    position: Offset,
    frame: RectF
): Offset {

    val normalizedX =

        (
                (position.x - frame.left) /
                        frame.width()
                ).coerceIn(0f, 1f)

    val normalizedY =

        (
                (position.y - frame.top) /
                        frame.height()
                ).coerceIn(0f, 1f)

    return Offset(
        normalizedX,
        normalizedY
    )
}

// ----------------------------------------
// VALIDATE ENHANCED REGION
// ----------------------------------------

private fun isResultRegionValid(
    result: DetectionResult,
    manualMode: Boolean,
    selectedRegion: RectF?
): Boolean {

    val roi =
        result.roiRect ?: return false

    if (
        roi.width() <= 0f ||
        roi.height() <= 0f
    ) {

        return false
    }

    if (!manualMode) {

        // Automatic results must contain
        // at least one supported detection.

        return result.detections.isNotEmpty()
    }

    // Manual results must not contain
    // automatic object detections.

    if (result.detections.isNotEmpty()) {

        return false
    }

    val region =
        selectedRegion ?: return false

    val expectedLeft =
        region.left * result.bitmap.width

    val expectedTop =
        region.top * result.bitmap.height

    val expectedRight =
        region.right * result.bitmap.width

    val expectedBottom =
        region.bottom * result.bitmap.height

    // Allow minor differences caused by
    // floor and ceil operations during cropping.

    val tolerance = 2f

    return abs(roi.left - expectedLeft) <= tolerance &&
            abs(roi.top - expectedTop) <= tolerance &&
            abs(roi.right - expectedRight) <= tolerance &&
            abs(roi.bottom - expectedBottom) <= tolerance
}
