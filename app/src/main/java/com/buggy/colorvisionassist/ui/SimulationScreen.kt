
package com.buggy.colorvisionassist.ui

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.buggy.colorvisionassist.processing.ColorDifferenceAnalyzer
import com.buggy.colorvisionassist.processing.Daltonizer
import com.buggy.colorvisionassist.processing.ProtanopiaSimulator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

private const val TAG = "SimulationScreen"
private const val SAMPLE_RADIUS = 2
private const val MAX_IMAGE_DIMENSION = 1024

private data class ComparisonImages(
    val original: Bitmap,
    val simulatedOriginal: Bitmap,
    val enhanced: Bitmap,
    val simulatedEnhanced: Bitmap,
    val strength: Float
)

private data class EnlargedImage(
    val title: String,
    val bitmap: Bitmap,
    val allowSelection: Boolean = false
)

@Composable
fun SimulationScreen(
    onBack: () -> Unit = {},
    initialStrength: Float = 0.5f
) {

    val context = LocalContext.current

    val simulator = remember {
        ProtanopiaSimulator()
    }

    val daltonizer = remember {
        Daltonizer()
    }

    val analyzer = remember {
        ColorDifferenceAnalyzer()
    }

    var selectedUri by remember {
        mutableStateOf<Uri?>(null)
    }

    var originalBitmap by remember {
        mutableStateOf<Bitmap?>(null)
    }

    var comparison by remember {
        mutableStateOf<ComparisonImages?>(null)
    }

    var strength by remember {
        mutableStateOf(
            if (initialStrength.isFinite()) {
                initialStrength.coerceIn(0f, 1f)
            } else {
                0.5f
            }
        )
    }

    var appliedStrength by remember {
        mutableStateOf(strength)
    }

    var selectionVersion by remember {
        mutableStateOf(0)
    }

    var processingVersion by remember {
        mutableStateOf(0)
    }

    var isLoading by remember {
        mutableStateOf(false)
    }

    var isProcessing by remember {
        mutableStateOf(false)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    var evaluationError by remember {
        mutableStateOf<String?>(null)
    }

    var foregroundPoint by remember {
        mutableStateOf<
                ColorDifferenceAnalyzer.SamplePoint?
                >(null)
    }

    var backgroundPoint by remember {
        mutableStateOf<
                ColorDifferenceAnalyzer.SamplePoint?
                >(null)
    }

    var evaluation by remember {
        mutableStateOf<
                ColorDifferenceAnalyzer.EvaluationResult?
                >(null)
    }

    var enlargedImage by remember {
        mutableStateOf<EnlargedImage?>(null)
    }

    val busy = isLoading || isProcessing

    BackHandler {

        if (enlargedImage != null) {
            enlargedImage = null
        } else {
            onBack()
        }
    }

    // ----------------------------------------
    // RESET EVALUATION
    // ----------------------------------------

    fun resetPoints() {

        foregroundPoint = null
        backgroundPoint = null
        evaluation = null
        evaluationError = null
    }

    // ----------------------------------------
    // GALLERY IMAGE PICKER
    // ----------------------------------------

    val imagePicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri ->

            if (uri != null) {

                originalBitmap = null
                comparison = null
                enlargedImage = null

                resetPoints()

                errorMessage = null
                isLoading = true

                selectedUri = uri
                selectionVersion++
            }
        }

    // ----------------------------------------
    // LOAD SELECTED IMAGE
    // ----------------------------------------

    LaunchedEffect(
        selectedUri,
        selectionVersion
    ) {

        val uri = selectedUri
            ?: return@LaunchedEffect

        isLoading = true
        errorMessage = null

        try {

            val loadedBitmap = withContext(
                Dispatchers.IO
            ) {

                val source =
                    ImageDecoder.createSource(
                        context.contentResolver,
                        uri
                    )

                ImageDecoder.decodeBitmap(source) {
                        decoder, info, _ ->

                    decoder.allocator =
                        ImageDecoder.ALLOCATOR_SOFTWARE

                    decoder.setTargetColorSpace(
                        ColorSpace.get(
                            ColorSpace.Named.SRGB
                        )
                    )

                    val width = info.size.width
                    val height = info.size.height

                    val largestDimension =
                        maxOf(width, height)

                    if (
                        largestDimension >
                        MAX_IMAGE_DIMENSION
                    ) {

                        val scale =
                            MAX_IMAGE_DIMENSION.toFloat() /
                                    largestDimension

                        val targetWidth =
                            (width * scale)
                                .roundToInt()
                                .coerceAtLeast(1)

                        val targetHeight =
                            (height * scale)
                                .roundToInt()
                                .coerceAtLeast(1)

                        decoder.setTargetSize(
                            targetWidth,
                            targetHeight
                        )
                    }
                }
            }

            appliedStrength = strength

            isProcessing = true

            originalBitmap = loadedBitmap

            Log.d(
                TAG,
                "SIMULATION_IMAGE_LOADED_V2" +
                        " | Width: ${loadedBitmap.width}" +
                        " | Height: ${loadedBitmap.height}"
            )

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            isProcessing = false

            errorMessage =
                "Unable to load the selected image."

            Log.e(
                TAG,
                "SIMULATION_IMAGE_LOAD_FAILED",
                e
            )

        } finally {

            isLoading = false
        }
    }

    // ----------------------------------------
    // GENERATE COMPARISON IMAGES
    // ----------------------------------------

    LaunchedEffect(
        originalBitmap,
        appliedStrength,
        processingVersion
    ) {

        val original = originalBitmap
            ?: return@LaunchedEffect

        val currentStrength = appliedStrength

        isProcessing = true
        errorMessage = null

        evaluation = null
        evaluationError = null

        try {

            val result = withContext(
                Dispatchers.Default
            ) {

                val startTime = System.nanoTime()

                val simulatedOriginal =
                    simulator.simulate(original)

                val enhanced =
                    daltonizer.enhance(
                        original,
                        currentStrength
                    )

                val simulatedEnhanced =
                    if (enhanced === original) {

                        simulatedOriginal

                    } else {

                        simulator.simulate(enhanced)
                    }

                val totalTime =
                    (System.nanoTime() - startTime) /
                            1_000_000.0

                Log.d(
                    TAG,
                    "SIMULATION_COMPARISON_V2" +
                            " | Strength: $currentStrength" +
                            " | Width: ${original.width}" +
                            " | Height: ${original.height}" +
                            " | Total time: $totalTime ms"
                )

                ComparisonImages(
                    original = original,
                    simulatedOriginal =
                        simulatedOriginal,
                    enhanced = enhanced,
                    simulatedEnhanced =
                        simulatedEnhanced,
                    strength = currentStrength
                )
            }

            comparison = result

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            comparison = null

            errorMessage =
                "Image processing failed. Please try again."

            Log.e(
                TAG,
                "SIMULATION_COMPARISON_FAILED",
                e
            )

        } finally {

            isProcessing = false
        }
    }

    // ----------------------------------------
    // AUTOMATIC COLOUR EVALUATION
    // ----------------------------------------

    LaunchedEffect(
        comparison,
        foregroundPoint,
        backgroundPoint,
        busy
    ) {

        evaluation = null
        evaluationError = null

        if (busy) {
            return@LaunchedEffect
        }

        val images = comparison
            ?: return@LaunchedEffect

        val foreground = foregroundPoint
            ?: return@LaunchedEffect

        val background = backgroundPoint
            ?: return@LaunchedEffect

        try {

            val result = withContext(
                Dispatchers.Default
            ) {

                analyzer.evaluate(

                    simulatedOriginal =
                        images.simulatedOriginal,

                    simulatedEnhanced =
                        images.simulatedEnhanced,

                    foreground = foreground,

                    background = background,

                    sampleRadius = SAMPLE_RADIUS
                )
            }

            evaluation = result

            Log.d(
                TAG,
                "SIMULATION_EVALUATION_V2" +
                        " | Strength: ${images.strength}" +
                        " | Image: ${images.original.width}" +
                        "x${images.original.height}" +
                        " | Foreground: $foreground" +
                        " | Background: $background" +
                        " | Radius: $SAMPLE_RADIUS" +
                        " | Delta E before: " +
                        result.deltaEBefore +
                        " | Delta E after: " +
                        result.deltaEAfter +
                        " | Absolute improvement: " +
                        result.absoluteImprovement +
                        " | Percentage improvement: " +
                        (
                                result.percentageImprovement
                                    ?: "Undefined"
                                )
            )

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            evaluationError =
                e.message ?: "Colour evaluation failed."

            Log.e(
                TAG,
                "SIMULATION_EVALUATION_FAILED",
                e
            )
        }
    }

    // ----------------------------------------
    // MAIN SCREEN
    // ----------------------------------------

    Surface(
        modifier = Modifier.fillMaxSize(),

        color = MaterialTheme.colorScheme.background,

        contentColor =
            MaterialTheme.colorScheme.onBackground
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {

            // TOP NAVIGATION

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = 12.dp,
                        vertical = 8.dp
                    ),

                verticalAlignment =
                    Alignment.CenterVertically
            ) {

                IconButton(
                    onClick = onBack
                ) {

                    Icon(
                        imageVector =
                            Icons.Default.ArrowBack,

                        contentDescription = "Go back",

                        tint = MaterialTheme
                            .colorScheme
                            .onBackground
                    )
                }

                Column(
                    modifier = Modifier.weight(1f)
                ) {

                    Text(
                        text = "Vision comparison",

                        fontSize = 22.sp,

                        fontWeight = FontWeight.Bold,

                        color = MaterialTheme
                            .colorScheme
                            .onBackground
                    )

                    Text(
                        text = "Protanopia simulation",

                        fontSize = 13.sp,

                        color = MaterialTheme
                            .colorScheme
                            .onSurfaceVariant
                    )
                }
            }

            HorizontalDivider()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(
                        rememberScrollState()
                    )
                    .padding(16.dp),

                verticalArrangement =
                    Arrangement.spacedBy(16.dp)
            ) {

                // GALLERY BUTTON

                Button(
                    onClick = {
                        imagePicker.launch("image/*")
                    },

                    enabled = !busy,

                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),

                    shape = RoundedCornerShape(16.dp)
                ) {

                    Text(
                        text = if (selectedUri == null) {
                            "Select image from gallery"
                        } else {
                            "Choose another image"
                        },

                        fontWeight = FontWeight.SemiBold
                    )
                }

                // LOADING INDICATOR

                if (busy) {

                    Card(
                        modifier = Modifier.fillMaxWidth()
                    ) {

                        Row(
                            modifier = Modifier.padding(16.dp),

                            verticalAlignment =
                                Alignment.CenterVertically
                        ) {

                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp
                            )

                            Spacer(Modifier.width(14.dp))

                            Text(
                                text = if (isLoading) {
                                    "Loading image..."
                                } else {
                                    "Generating comparison..."
                                }
                            )
                        }
                    }
                }

                errorMessage?.let { message ->

                    Text(
                        text = message,

                        color = MaterialTheme
                            .colorScheme
                            .error,

                        fontSize = 14.sp
                    )
                }

                // EMPTY STATE

                if (
                    comparison == null &&
                    !busy &&
                    errorMessage == null
                ) {

                    Card(
                        modifier = Modifier.fillMaxWidth(),

                        shape = RoundedCornerShape(18.dp)
                    ) {

                        Column(
                            modifier = Modifier.padding(24.dp),

                            horizontalAlignment =
                                Alignment.CenterHorizontally
                        ) {

                            Text(
                                text = "Compare colour perception",

                                fontSize = 18.sp,

                                fontWeight = FontWeight.Bold,

                                textAlign = TextAlign.Center
                            )

                            Spacer(Modifier.height(12.dp))

                            Text(
                                text = "Select an Ishihara plate, chart, map or another colourful image.",

                                fontSize = 14.sp,

                                lineHeight = 21.sp,

                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // --------------------------------
                // FOUR IMAGE COMPARISON
                // --------------------------------

                comparison?.let { images ->

                    SectionHeading(
                        text = "Before enhancement"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),

                        horizontalArrangement =
                            Arrangement.spacedBy(10.dp)
                    ) {

                        ComparisonImageCard(
                            title = "Original",

                            bitmap = images.original,

                            modifier = Modifier.weight(1f),

                            enabled = !busy,

                            onClick = {

                                enlargedImage =
                                    EnlargedImage(
                                        title = "Original",
                                        bitmap = images.original
                                    )
                            }
                        )

                        ComparisonImageCard(
                            title = "Simulated original",

                            bitmap =
                                images.simulatedOriginal,

                            modifier = Modifier.weight(1f),

                            enabled = !busy,

                            onClick = {

                                enlargedImage =
                                    EnlargedImage(
                                        title =
                                            "Simulated original",

                                        bitmap =
                                            images.simulatedOriginal
                                    )
                            }
                        )
                    }

                    SectionHeading(
                        text = "After enhancement"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),

                        horizontalArrangement =
                            Arrangement.spacedBy(10.dp)
                    ) {

                        ComparisonImageCard(
                            title = "Enhanced",

                            bitmap = images.enhanced,

                            modifier = Modifier.weight(1f),

                            enabled = !busy,

                            onClick = {

                                enlargedImage =
                                    EnlargedImage(
                                        title = "Enhanced",

                                        bitmap = images.enhanced
                                    )
                            }
                        )

                        ComparisonImageCard(
                            title = "Simulated enhanced",

                            bitmap =
                                images.simulatedEnhanced,

                            modifier = Modifier.weight(1f),

                            enabled = !busy,

                            onClick = {

                                enlargedImage =
                                    EnlargedImage(
                                        title =
                                            "Simulated enhanced",

                                        bitmap =
                                            images.simulatedEnhanced
                                    )
                            }
                        )
                    }

                    Text(
                        text = "Tap any image to enlarge it.",

                        fontSize = 12.sp,

                        color = MaterialTheme
                            .colorScheme
                            .onSurfaceVariant
                    )

                    Text(
                        text = "Applied strength: " +
                                "${(images.strength * 100).roundToInt()}%",

                        fontSize = 13.sp,

                        color = MaterialTheme
                            .colorScheme
                            .onSurfaceVariant
                    )
                }

                // --------------------------------
                // ENHANCEMENT STRENGTH
                // --------------------------------

                if (originalBitmap != null) {

                    Card(
                        modifier = Modifier.fillMaxWidth(),

                        shape = RoundedCornerShape(18.dp)
                    ) {

                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {

                            Row(
                                modifier = Modifier.fillMaxWidth(),

                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {

                                Text(
                                    text = "Enhancement strength",

                                    modifier = Modifier.weight(1f),

                                    fontWeight = FontWeight.SemiBold
                                )

                                Text(
                                    text =
                                        "${(strength * 100).roundToInt()}%",

                                    color = MaterialTheme
                                        .colorScheme
                                        .primary,

                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Slider(
                                value = strength,

                                onValueChange = {
                                    strength = it
                                },

                                valueRange = 0f..1f,

                                enabled = !busy
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),

                                horizontalArrangement =
                                    Arrangement.SpaceBetween
                            ) {

                                Text(
                                    text = "0%",
                                    fontSize = 12.sp
                                )

                                Text(
                                    text = "100%",
                                    fontSize = 12.sp
                                )
                            }

                            Spacer(Modifier.height(12.dp))

                            Button(
                                onClick = {

                                    evaluation = null
                                    evaluationError = null

                                    isProcessing = true

                                    appliedStrength = strength

                                    processingVersion++
                                },

                                enabled = !busy,

                                modifier = Modifier.fillMaxWidth()
                            ) {

                                Text("Apply enhancement")
                            }

                            Spacer(Modifier.height(8.dp))

                            Text(
                                text = "Selected sample points are preserved when strength changes.",

                                fontSize = 12.sp,

                                color = MaterialTheme
                                    .colorScheme
                                    .onSurfaceVariant
                            )
                        }
                    }
                }

                // --------------------------------
                // QUANTITATIVE EVALUATION
                // --------------------------------

                comparison?.let { images ->

                    SectionHeading(
                        text = "Colour difference evaluation"
                    )

                    Card(
                        modifier = Modifier.fillMaxWidth(),

                        shape = RoundedCornerShape(18.dp)
                    ) {

                        Column(
                            modifier = Modifier.padding(16.dp),

                            verticalArrangement =
                                Arrangement.spacedBy(12.dp)
                        ) {

                            Text(
                                text = "Select two sample regions",

                                fontSize = 17.sp,

                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                text = "Choose a foreground colour and a nearby background colour from the original image.",

                                fontSize = 13.sp,

                                lineHeight = 19.sp
                            )

                            Button(
                                onClick = {

                                    enlargedImage =
                                        EnlargedImage(
                                            title =
                                                "Select sample points",

                                            bitmap =
                                                images.original,

                                            allowSelection = true
                                        )
                                },

                                enabled = !busy,

                                modifier = Modifier.fillMaxWidth()
                            ) {

                                Text(
                                    if (
                                        foregroundPoint == null ||
                                        backgroundPoint == null
                                    ) {
                                        "Select sample points"
                                    } else {
                                        "Change sample points"
                                    }
                                )
                            }

                            SamplePointStatus(
                                label = "A — Foreground",

                                point = foregroundPoint,

                                markerColor =
                                    Color(0xFF2979FF)
                            )

                            SamplePointStatus(
                                label = "B — Background",

                                point = backgroundPoint,

                                markerColor =
                                    Color(0xFF00BFA5)
                            )

                            OutlinedButton(
                                onClick = {
                                    resetPoints()
                                },

                                enabled =
                                    !busy &&
                                            (
                                                    foregroundPoint != null ||
                                                            backgroundPoint != null
                                                    ),

                                modifier = Modifier.fillMaxWidth()
                            ) {

                                Text("Reset sample points")
                            }

                            Text(
                                text = "Sampling window: 5 × 5 pixels",

                                fontSize = 12.sp,

                                color = MaterialTheme
                                    .colorScheme
                                    .onSurfaceVariant
                            )
                        }
                    }

                    evaluationError?.let { message ->

                        Text(
                            text = message,

                            color = MaterialTheme
                                .colorScheme
                                .error,

                            fontSize = 13.sp
                        )
                    }

                    if (!busy) {

                        evaluation?.let { result ->

                            EvaluationResultCard(
                                result = result,

                                strength = images.strength
                            )
                        }
                    }
                }

                // --------------------------------
                // SIMULATION INFORMATION
                // --------------------------------

                Card(
                    modifier = Modifier.fillMaxWidth(),

                    shape = RoundedCornerShape(16.dp),

                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme
                            .colorScheme
                            .secondaryContainer,

                        contentColor = MaterialTheme
                            .colorScheme
                            .onSecondaryContainer
                    )
                ) {

                    Column(
                        modifier = Modifier.padding(16.dp),

                        verticalArrangement =
                            Arrangement.spacedBy(10.dp)
                    ) {

                        Text(
                            text = "About this comparison",

                            fontWeight = FontWeight.Bold,

                            fontSize = 15.sp
                        )

                        Text(
                            text = "Simulation: Machado 2009\n" +
                                    "Protanopia severity: 100%\n" +
                                    "Enhancement: Daltonizer V4\n" +
                                    "Evaluation metric: CIE76\n" +
                                    "Reference white: D65",

                            fontSize = 13.sp,

                            lineHeight = 21.sp
                        )

                        Text(
                            text = "Delta E measures colour separation between the selected regions in the simulated images.",

                            fontSize = 13.sp,

                            lineHeight = 19.sp
                        )

                        Text(
                            text = "This is an approximate simulation, not a medical diagnosis. Full-image enhancement is used for evaluation only. Live camera enhancement remains selective.",

                            fontSize = 12.sp,

                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }
    }

    // ----------------------------------------
    // FULL-SCREEN IMAGE DIALOG
    // ----------------------------------------

    enlargedImage?.let { image ->

        EnlargedImageDialog(
            image = image,

            foregroundPoint = foregroundPoint,

            backgroundPoint = backgroundPoint,

            onPointSelected = { point ->

                when {

                    foregroundPoint == null -> {

                        foregroundPoint = point
                        backgroundPoint = null
                    }

                    backgroundPoint == null -> {

                        backgroundPoint = point
                    }

                    else -> {

                        // Begin a new pair.

                        foregroundPoint = point
                        backgroundPoint = null
                    }
                }
            },

            onReset = {
                resetPoints()
            },

            onDismiss = {
                enlargedImage = null
            }
        )
    }
}

// --------------------------------------------
// SECTION HEADING
// --------------------------------------------

@Composable
private fun SectionHeading(
    text: String
) {

    Text(
        text = text,

        fontSize = 17.sp,

        fontWeight = FontWeight.SemiBold,

        color = MaterialTheme
            .colorScheme
            .onBackground
    )
}

// --------------------------------------------
// COMPARISON IMAGE CARD
// --------------------------------------------

@Composable
private fun ComparisonImageCard(
    title: String,
    bitmap: Bitmap,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {

    val imageBitmap = remember(bitmap) {
        bitmap.asImageBitmap()
    }

    Card(
        modifier = modifier.clickable(
            enabled = enabled,
            onClick = onClick
        ),

        shape = RoundedCornerShape(14.dp),

        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme
                .colorScheme
                .surfaceVariant,

            contentColor = MaterialTheme
                .colorScheme
                .onSurfaceVariant
        )
    ) {

        Column(
            modifier = Modifier.padding(8.dp),

            horizontalAlignment =
                Alignment.CenterHorizontally
        ) {

            Image(
                bitmap = imageBitmap,

                contentDescription = title,

                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),

                contentScale = ContentScale.Fit
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = title,

                fontSize = 12.sp,

                fontWeight = FontWeight.Medium,

                textAlign = TextAlign.Center,

                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 36.dp)
            )
        }
    }
}

// --------------------------------------------
// SAMPLE POINT STATUS
// --------------------------------------------

@Composable
private fun SamplePointStatus(
    label: String,
    point: ColorDifferenceAnalyzer.SamplePoint?,
    markerColor: Color
) {

    Row(
        modifier = Modifier.fillMaxWidth(),

        verticalAlignment =
            Alignment.CenterVertically
    ) {

        Box(
            modifier = Modifier
                .size(14.dp)
                .background(
                    color = markerColor,
                    shape = RoundedCornerShape(4.dp)
                )
        )

        Spacer(Modifier.width(10.dp))

        Column(
            modifier = Modifier.weight(1f)
        ) {

            Text(
                text = label,

                fontWeight = FontWeight.SemiBold,

                fontSize = 14.sp
            )

            Text(
                text = if (point == null) {
                    "Not selected"
                } else {
                    "X: ${point.x}, Y: ${point.y}"
                },

                fontSize = 12.sp,

                color = MaterialTheme
                    .colorScheme
                    .onSurfaceVariant
            )
        }
    }
}

// --------------------------------------------
// FULL-SCREEN IMAGE VIEWER
// --------------------------------------------

@Composable
private fun EnlargedImageDialog(
    image: EnlargedImage,

    foregroundPoint:
    ColorDifferenceAnalyzer.SamplePoint?,

    backgroundPoint:
    ColorDifferenceAnalyzer.SamplePoint?,

    onPointSelected:
        (ColorDifferenceAnalyzer.SamplePoint) -> Unit,

    onReset: () -> Unit,

    onDismiss: () -> Unit
) {

    Dialog(
        onDismissRequest = onDismiss,

        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = true
        )
    ) {

        Surface(
            modifier = Modifier.fillMaxSize(),

            color = MaterialTheme.colorScheme.background,

            contentColor = MaterialTheme
                .colorScheme
                .onBackground
        ) {

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
            ) {

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),

                    verticalAlignment =
                        Alignment.CenterVertically
                ) {

                    IconButton(
                        onClick = onDismiss
                    ) {

                        Icon(
                            imageVector =
                                Icons.Default.ArrowBack,

                            contentDescription = "Close image",

                            tint = MaterialTheme
                                .colorScheme
                                .onBackground
                        )
                    }

                    Text(
                        text = image.title,

                        modifier = Modifier.weight(1f),

                        fontSize = 20.sp,

                        fontWeight = FontWeight.Bold
                    )
                }

                if (image.allowSelection) {

                    Text(
                        text = when {

                            foregroundPoint == null ->
                                "Tap a foreground colour (A)."

                            backgroundPoint == null ->
                                "Tap a background colour (B)."

                            else ->
                                "Both points selected. Tap again to start a new pair."
                        },

                        modifier = Modifier.padding(
                            horizontal = 16.dp,
                            vertical = 8.dp
                        ),

                        fontSize = 14.sp,

                        color = MaterialTheme
                            .colorScheme
                            .onBackground
                    )
                }

                // The image and marker overlay share
                // the same fitted image dimensions.

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.Black),

                    contentAlignment = Alignment.Center
                ) {

                    InteractiveBitmap(
                        bitmap = image.bitmap,

                        allowSelection =
                            image.allowSelection,

                        foregroundPoint =
                            if (image.allowSelection) {
                                foregroundPoint
                            } else {
                                null
                            },

                        backgroundPoint =
                            if (image.allowSelection) {
                                backgroundPoint
                            } else {
                                null
                            },

                        onPointSelected = onPointSelected
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp),

                    verticalArrangement =
                        Arrangement.spacedBy(8.dp)
                ) {

                    if (image.allowSelection) {

                        SamplePointStatus(
                            label = "A — Foreground",

                            point = foregroundPoint,

                            markerColor =
                                Color(0xFF2979FF)
                        )

                        SamplePointStatus(
                            label = "B — Background",

                            point = backgroundPoint,

                            markerColor =
                                Color(0xFF00BFA5)
                        )

                        OutlinedButton(
                            onClick = onReset,

                            modifier = Modifier.fillMaxWidth()
                        ) {

                            Text("Reset points")
                        }
                    }

                    Button(
                        onClick = onDismiss,

                        modifier = Modifier.fillMaxWidth(),

                        enabled =
                            !image.allowSelection ||
                                    (
                                            foregroundPoint != null &&
                                                    backgroundPoint != null
                                            )
                    ) {

                        Text(
                            if (image.allowSelection) {
                                "Confirm points"
                            } else {
                                "Close image"
                            }
                        )
                    }
                }
            }
        }
    }
}

// --------------------------------------------
// BITMAP COORDINATE MAPPING
// --------------------------------------------

@Composable
private fun InteractiveBitmap(
    bitmap: Bitmap,

    allowSelection: Boolean,

    foregroundPoint:
    ColorDifferenceAnalyzer.SamplePoint?,

    backgroundPoint:
    ColorDifferenceAnalyzer.SamplePoint?,

    onPointSelected:
        (ColorDifferenceAnalyzer.SamplePoint) -> Unit
) {

    val imageBitmap = remember(bitmap) {
        bitmap.asImageBitmap()
    }

    val latestOnPointSelected by rememberUpdatedState(
        onPointSelected
    )

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),

        contentAlignment = Alignment.Center
    ) {

        val imageAspectRatio =
            bitmap.width.toFloat() /
                    bitmap.height.toFloat()

        val availableAspectRatio =
            maxWidth.value /
                    maxHeight.value.coerceAtLeast(1f)

        val displayWidth =
            if (
                imageAspectRatio >
                availableAspectRatio
            ) {

                maxWidth

            } else {

                maxHeight * imageAspectRatio
            }

        val displayHeight =
            if (
                imageAspectRatio >
                availableAspectRatio
            ) {

                maxWidth / imageAspectRatio

            } else {

                maxHeight
            }

        val touchModifier =
            if (allowSelection) {

                Modifier.pointerInput(bitmap) {

                    detectTapGestures { offset ->

                        if (
                            size.width <= 0 ||
                            size.height <= 0
                        ) {
                            return@detectTapGestures
                        }

                        val bitmapX = floor(
                            offset.x /
                                    size.width *
                                    bitmap.width
                        ).toInt().coerceIn(
                            0,
                            bitmap.width - 1
                        )

                        val bitmapY = floor(
                            offset.y /
                                    size.height *
                                    bitmap.height
                        ).toInt().coerceIn(
                            0,
                            bitmap.height - 1
                        )

                        latestOnPointSelected(
                            ColorDifferenceAnalyzer.SamplePoint(
                                x = bitmapX,
                                y = bitmapY
                            )
                        )
                    }
                }

            } else {

                Modifier
            }

        Box(
            modifier = Modifier
                .size(
                    width = displayWidth,
                    height = displayHeight
                )
                .then(touchModifier)
        ) {

            Image(
                bitmap = imageBitmap,

                contentDescription =
                    if (allowSelection) {
                        "Tap image to select colour samples"
                    } else {
                        "Enlarged comparison image"
                    },

                modifier = Modifier.fillMaxSize(),

                contentScale = ContentScale.FillBounds
            )

            if (allowSelection) {

                Canvas(
                    modifier = Modifier.matchParentSize()
                ) {

                    foregroundPoint?.let { point ->

                        val center = Offset(

                            x = (point.x + 0.5f) /
                                    bitmap.width *
                                    size.width,

                            y = (point.y + 0.5f) /
                                    bitmap.height *
                                    size.height
                        )

                        drawCircle(
                            color = Color.White,

                            radius = 9.dp.toPx(),

                            center = center,

                            style = Stroke(
                                width = 3.dp.toPx()
                            )
                        )

                        drawCircle(
                            color = Color(0xFF2979FF),

                            radius = 12.dp.toPx(),

                            center = center,

                            style = Stroke(
                                width = 3.dp.toPx()
                            )
                        )
                    }

                    backgroundPoint?.let { point ->

                        val center = Offset(

                            x = (point.x + 0.5f) /
                                    bitmap.width *
                                    size.width,

                            y = (point.y + 0.5f) /
                                    bitmap.height *
                                    size.height
                        )

                        drawCircle(
                            color = Color.White,

                            radius = 9.dp.toPx(),

                            center = center,

                            style = Stroke(
                                width = 3.dp.toPx()
                            )
                        )

                        drawCircle(
                            color = Color(0xFF00BFA5),

                            radius = 12.dp.toPx(),

                            center = center,

                            style = Stroke(
                                width = 3.dp.toPx()
                            )
                        )
                    }
                }
            }
        }
    }
}

// --------------------------------------------
// QUANTITATIVE EVALUATION RESULTS
// --------------------------------------------

@Composable
private fun EvaluationResultCard(
    result: ColorDifferenceAnalyzer.EvaluationResult,

    strength: Float
) {

    val improvementColor =
        when {

            result.absoluteImprovement > 0.000001 ->

                MaterialTheme.colorScheme.primary

            result.absoluteImprovement < -0.000001 ->

                MaterialTheme.colorScheme.error

            else ->

                MaterialTheme.colorScheme.onSurfaceVariant
        }

    val interpretation =
        when {

            result.absoluteImprovement > 0.000001 ->

                "Increased colour separation"

            result.absoluteImprovement < -0.000001 ->

                "Reduced colour separation"

            else ->

                "No change in colour separation"
        }

    val maxDeltaE = maxOf(
        result.deltaEBefore,
        result.deltaEAfter,
        0.000001
    )

    Card(
        modifier = Modifier.fillMaxWidth(),

        shape = RoundedCornerShape(18.dp),

        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surface,

            contentColor =
                MaterialTheme.colorScheme.onSurface
        ),

        elevation = CardDefaults.cardElevation(
            defaultElevation = 2.dp
        )
    ) {

        Column(
            modifier = Modifier.padding(16.dp),

            verticalArrangement =
                Arrangement.spacedBy(14.dp)
        ) {

            Text(
                text = "Evaluation results",

                fontSize = 19.sp,

                fontWeight = FontWeight.Bold
            )

            Text(
                text = "CIE76 • Strength: " +
                        "${(strength * 100).roundToInt()}%",

                fontSize = 13.sp,

                color = MaterialTheme
                    .colorScheme
                    .onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),

                horizontalArrangement =
                    Arrangement.spacedBy(12.dp)
            ) {

                Column(
                    modifier = Modifier.weight(1f)
                ) {

                    Text(
                        text = "Delta E before",

                        fontSize = 13.sp
                    )

                    Text(
                        text = formatNumber(
                            result.deltaEBefore
                        ),

                        fontSize = 27.sp,

                        fontWeight = FontWeight.Bold
                    )
                }

                Column(
                    modifier = Modifier.weight(1f)
                ) {

                    Text(
                        text = "Delta E after",

                        fontSize = 13.sp
                    )

                    Text(
                        text = formatNumber(
                            result.deltaEAfter
                        ),

                        fontSize = 27.sp,

                        fontWeight = FontWeight.Bold,

                        color = MaterialTheme
                            .colorScheme
                            .primary
                    )
                }
            }

            // RELATIVE BAR COMPARISON

            EvaluationBar(
                label = "Before enhancement",

                value = result.deltaEBefore,

                maximum = maxDeltaE,

                barColor = MaterialTheme
                    .colorScheme
                    .outline
            )

            EvaluationBar(
                label = "After enhancement",

                value = result.deltaEAfter,

                maximum = maxDeltaE,

                barColor = MaterialTheme
                    .colorScheme
                    .primary
            )

            HorizontalDivider()

            Text(
                text = "Absolute improvement",

                fontSize = 13.sp
            )

            Text(
                text = formatSignedNumber(
                    result.absoluteImprovement
                ),

                fontSize = 26.sp,

                fontWeight = FontWeight.Bold,

                color = improvementColor
            )

            Text(
                text = "Percentage improvement",

                fontSize = 13.sp
            )

            Text(
                text =
                    result.percentageImprovement?.let {

                        formatSignedNumber(it) + "%"

                    } ?: "Undefined",

                fontSize = 26.sp,

                fontWeight = FontWeight.Bold,

                color = improvementColor
            )

            if (
                result.percentageImprovement == null
            ) {

                Text(
                    text = "Percentage improvement cannot be calculated because the baseline colour separation is zero or extremely small.",

                    fontSize = 12.sp,

                    lineHeight = 18.sp
                )
            }

            HorizontalDivider()

            Text(
                text = interpretation,

                fontWeight = FontWeight.SemiBold,

                color = improvementColor,

                fontSize = 15.sp
            )

            Text(
                text = "Foreground: (${result.foregroundPoint.x}, ${result.foregroundPoint.y})\n" +
                        "Background: (${result.backgroundPoint.x}, ${result.backgroundPoint.y})",

                fontSize = 12.sp,

                lineHeight = 19.sp,

                color = MaterialTheme
                    .colorScheme
                    .onSurfaceVariant
            )

            Text(
                text = "Results represent the selected colour regions under simulation, not overall image readability or clinical effectiveness.",

                fontSize = 12.sp,

                lineHeight = 18.sp,

                color = MaterialTheme
                    .colorScheme
                    .onSurfaceVariant
            )
        }
    }
}

// --------------------------------------------
// EVALUATION BAR
// --------------------------------------------

@Composable
private fun EvaluationBar(
    label: String,

    value: Double,

    maximum: Double,

    barColor: Color
) {

    val fraction =
        (value / maximum)
            .toFloat()
            .coerceIn(0f, 1f)

    Column {

        Row(
            modifier = Modifier.fillMaxWidth(),

            horizontalArrangement =
                Arrangement.SpaceBetween
        ) {

            Text(
                text = label,

                fontSize = 12.sp
            )

            Text(
                text = formatNumber(value),

                fontSize = 12.sp,

                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .background(
                    color = MaterialTheme
                        .colorScheme
                        .surfaceVariant,

                    shape = RoundedCornerShape(6.dp)
                )
        ) {

            if (fraction > 0f) {

                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .background(
                            color = barColor,

                            shape = RoundedCornerShape(6.dp)
                        )
                )
            }
        }
    }
}

// --------------------------------------------
// NUMBER FORMATTING
// --------------------------------------------

private fun formatNumber(
    value: Double
): String {

    return String.format(
        Locale.US,
        "%.2f",
        value
    )
}

private fun formatSignedNumber(
    value: Double
): String {

    val normalizedValue =
        if (kotlin.math.abs(value) < 0.005) {
            0.0
        } else {
            value
        }

    return if (normalizedValue > 0.0) {

        "+" + formatNumber(normalizedValue)

    } else {

        formatNumber(normalizedValue)
    }
}
