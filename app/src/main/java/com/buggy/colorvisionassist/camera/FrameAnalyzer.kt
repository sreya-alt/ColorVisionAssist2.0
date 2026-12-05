
package com.buggy.colorvisionassist.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.RectF
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.buggy.colorvisionassist.detector.DetectionResult
import com.buggy.colorvisionassist.detector.YOLODetector
import com.buggy.colorvisionassist.processing.Daltonizer
import com.buggy.colorvisionassist.processing.AdaptiveEnhancer
import kotlin.math.floor
import kotlin.math.ceil

class FrameAnalyzer(
    private val detector: YOLODetector,
    private val onResult: (DetectionResult) -> Unit,
    private val detectionThreshold: Float = 0.50f,
    private val enhancementStrength: Float = 0.5f,
    private val protanopiaEnhancement: Boolean = true,
    private val autoEnhancement: Boolean = true,
    private val adaptiveEnhancement: Boolean = true,
    private val manualRegionController: ManualRegionController =
        ManualRegionController()
) : ImageAnalysis.Analyzer {

    private val daltonizer = Daltonizer()

    private val adaptiveEnhancer = AdaptiveEnhancer()

    private var frameCount = 0

    private var previousObjectLabel: String? = null

    private var previousObjectRect: RectF? = null

    private var previousRegionRevision = -1L

    override fun analyze(image: ImageProxy) {

        try {

            val startTime = System.nanoTime()

            // STEP 1:
            // Convert camera image to bitmap.

            val rawBitmap = image.toBitmap()

            // STEP 2:
            // Correct camera orientation.

            val rotation =
                image.imageInfo.rotationDegrees

            val bitmap = rotateBitmap(
                rawBitmap,
                rotation
            )

            if (bitmap !== rawBitmap) {

                rawBitmap.recycle()
            }

            frameCount++

            val shouldLog =
                frameCount % 30 == 1

            // STEP 3:
            // Read manual region state.

            val regionState =
                manualRegionController.getState()

            val manualMode =
                regionState.manualMode

            val manualRegion =
                regionState.region

            // Reset adaptive smoothing whenever
            // the user changes the selected region.

            if (
                regionState.revision !=
                previousRegionRevision
            ) {

                resetAdaptiveState()

                previousRegionRevision =
                    regionState.revision
            }

            val selectionMode = when {

                !manualMode ->
                    "AUTO"

                manualRegion == null ->
                    "MANUAL_PENDING"

                else ->
                    "MANUAL"
            }

            // STEP 4:
            // Run YOLO only in automatic region mode.

            val detectionStart =
                System.nanoTime()

            val detections = if (!manualMode) {

                try {

                    detector.detect(bitmap)
                        .filter { detection ->

                            detection.confidence >=
                                    detectionThreshold &&

                                    detection.label in
                                    SUPPORTED_OBJECTS
                        }

                } catch (e: Exception) {

                    Log.e(
                        TAG,
                        "DETECTION_FAILED",
                        e
                    )

                    emptyList()
                }

            } else {

                emptyList()
            }

            val detectionTime =

                if (!manualMode) {

                    (
                            System.nanoTime() -
                                    detectionStart
                            ) / 1_000_000.0

                } else {

                    0.0
                }

            val selectedDetection =
                detections.maxByOrNull {

                    it.confidence
                }

            // STEP 5:
            // Select automatic or manual ROI.

            val selectedBox: RectF? =

                if (manualMode) {

                    manualRegion?.let { region ->

                        RectF(
                            region.left * bitmap.width,
                            region.top * bitmap.height,
                            region.right * bitmap.width,
                            region.bottom * bitmap.height
                        )
                    }

                } else {

                    selectedDetection?.boundingBox
                }

            val selectedLabel =

                if (manualMode) {

                    if (manualRegion != null) {

                        "manual_region"

                    } else {

                        null
                    }

                } else {

                    selectedDetection?.label
                }

            var enhancedBitmap: Bitmap? = null

            var roiRect: RectF? = null

            var enhancementTime = 0.0

            var adaptiveTime = 0.0

            var daltonizerTime = 0.0

            var appliedStrength = 0f

            var adaptiveResult:
                    AdaptiveEnhancer.AdaptiveResult? = null

            var adaptiveFallback = false

            val safeManualStrength =

                if (enhancementStrength.isFinite()) {

                    enhancementStrength.coerceIn(
                        0f,
                        1f
                    )

                } else {

                    0.5f
                }

            // Manual region selection is independent
            // of the automatic enhancement switch.
            //
            // Protanopia enhancement remains the
            // master enable/disable control.

            val regionEnhancementEnabled =

                protanopiaEnhancement &&

                        (manualMode || autoEnhancement) &&

                        (
                                adaptiveEnhancement ||
                                        safeManualStrength > 0f
                                )

            // STEP 6:
            // Enhance only the selected region.

            if (
                selectedBox != null &&
                selectedLabel != null &&
                regionEnhancementEnabled
            ) {

                val box = selectedBox

                if (
                    box.left.isFinite() &&
                    box.top.isFinite() &&
                    box.right.isFinite() &&
                    box.bottom.isFinite()
                ) {

                    val left =
                        floor(box.left.toDouble())
                            .toInt()
                            .coerceIn(
                                0,
                                bitmap.width
                            )

                    val top =
                        floor(box.top.toDouble())
                            .toInt()
                            .coerceIn(
                                0,
                                bitmap.height
                            )

                    val right =
                        ceil(box.right.toDouble())
                            .toInt()
                            .coerceIn(
                                0,
                                bitmap.width
                            )

                    val bottom =
                        ceil(box.bottom.toDouble())
                            .toInt()
                            .coerceIn(
                                0,
                                bitmap.height
                            )

                    val roiWidth =
                        right - left

                    val roiHeight =
                        bottom - top

                    if (
                        roiWidth > 4 &&
                        roiHeight > 4
                    ) {

                        val enhancementStart =
                            System.nanoTime()

                        val currentRect = RectF(
                            left.toFloat(),
                            top.toFloat(),
                            right.toFloat(),
                            bottom.toFloat()
                        )

                        try {

                            updateObjectState(
                                selectedLabel,
                                currentRect
                            )

                            // Crop only the selected ROI.

                            val croppedBitmap =
                                Bitmap.createBitmap(
                                    bitmap,
                                    left,
                                    top,
                                    roiWidth,
                                    roiHeight
                                )

                            try {

                                // STEP 6A:
                                // Determine enhancement strength.

                                if (adaptiveEnhancement) {

                                    val adaptiveStart =
                                        System.nanoTime()

                                    try {

                                        adaptiveResult =
                                            adaptiveEnhancer
                                                .estimateStrength(
                                                    croppedBitmap
                                                )

                                        appliedStrength =
                                            adaptiveResult
                                                .appliedStrength
                                                .coerceIn(
                                                    0f,
                                                    1f
                                                )

                                    } catch (e: Exception) {

                                        Log.e(
                                            TAG,
                                            "ADAPTIVE_ANALYSIS_FAILED",
                                            e
                                        )

                                        adaptiveEnhancer.reset()

                                        adaptiveFallback = true

                                        appliedStrength =
                                            safeManualStrength
                                    }

                                    adaptiveTime =
                                        (
                                                System.nanoTime() -
                                                        adaptiveStart
                                                ) / 1_000_000.0

                                } else {

                                    appliedStrength =
                                        safeManualStrength
                                }

                                // STEP 6B:
                                // Apply Daltonizer V4.

                                if (appliedStrength > 0f) {

                                    val daltonizerStart =
                                        System.nanoTime()

                                    enhancedBitmap =
                                        daltonizer.enhance(
                                            croppedBitmap,
                                            appliedStrength
                                        )

                                    daltonizerTime =
                                        (
                                                System.nanoTime() -
                                                        daltonizerStart
                                                ) / 1_000_000.0

                                    roiRect = currentRect

                                } else {

                                    enhancedBitmap = null

                                    roiRect = null
                                }

                            } finally {

                                if (
                                    croppedBitmap !== bitmap &&
                                    croppedBitmap !== enhancedBitmap
                                ) {

                                    croppedBitmap.recycle()
                                }
                            }

                        } catch (e: Exception) {

                            Log.e(
                                TAG,
                                "ROI_ENHANCEMENT_FAILED",
                                e
                            )

                            enhancedBitmap = null

                            roiRect = null

                            appliedStrength = 0f

                            resetAdaptiveState()
                        }

                        enhancementTime =
                            (
                                    System.nanoTime() -
                                            enhancementStart
                                    ) / 1_000_000.0

                    } else {

                        resetAdaptiveState()
                    }

                } else {

                    resetAdaptiveState()
                }

            } else {

                resetAdaptiveState()
            }

            // STEP 7:
            // Discard enhancement if the selection
            // changed while processing this frame.

            val latestRegionState =
                manualRegionController.getState()

            val selectionChanged =

                latestRegionState.revision !=
                        regionState.revision

            if (selectionChanged) {

                enhancedBitmap?.let { enhanced ->

                    if (enhanced !== bitmap) {

                        enhanced.recycle()
                    }
                }

                enhancedBitmap = null

                roiRect = null

                appliedStrength = 0f

                resetAdaptiveState()
            }

            // STEP 8:
            // Diagnostic logging.

            if (shouldLog) {

                val totalTime =
                    (
                            System.nanoTime() -
                                    startTime
                            ) / 1_000_000.0

                val roiPercentage =

                    if (roiRect != null) {

                        roiRect.width() *
                                roiRect.height() *
                                100.0 /
                                (
                                        bitmap.width.toDouble() *
                                                bitmap.height.toDouble()
                                        )

                    } else {

                        0.0
                    }

                Log.d(
                    TAG,

                    "FRAME_CONFIGURATION_V3 | " +

                            "Frame: ${bitmap.width}x${bitmap.height} | " +

                            "Rotation: $rotation | " +

                            "Threshold: $detectionThreshold | " +

                            "Manual strength: $safeManualStrength | " +

                            "Protanopia: $protanopiaEnhancement | " +

                            "Auto enhancement: $autoEnhancement | " +

                            "Adaptive mode: $adaptiveEnhancement | " +

                            "Region mode: $selectionMode | " +

                            "Region revision: ${regionState.revision}"
                )

                Log.d(
                    TAG,

                    "SELECTIVE_V3_RESULT | " +

                            "Region mode: $selectionMode | " +

                            "YOLO skipped: $manualMode | " +

                            "Detections: ${detections.size} | " +

                            "Object: ${selectedLabel ?: "None"} | " +

                            "Confidence: " +
                            "${selectedDetection?.confidence ?: 0f} | " +

                            "Enhanced: ${enhancedBitmap != null} | " +

                            "ROI: $roiRect | " +

                            "ROI coverage: $roiPercentage% | " +

                            "Selection changed: $selectionChanged | " +

                            "Adaptive mode: $adaptiveEnhancement | " +

                            "Adaptive fallback: $adaptiveFallback | " +

                            "Target strength: " +
                            "${adaptiveResult?.targetStrength ?: 0f} | " +

                            "Applied strength: $appliedStrength | " +

                            "Risk score: " +
                            "${adaptiveResult?.riskScore ?: 0f} | " +

                            "Chromatic ratio: " +
                            "${adaptiveResult?.chromaticRatio ?: 0f} | " +

                            "Detection time: $detectionTime ms | " +

                            "Adaptive time: $adaptiveTime ms | " +

                            "Daltonizer time: $daltonizerTime ms | " +

                            "Enhancement time: $enhancementTime ms | " +

                            "Total time: $totalTime ms"
                )
            }

            // STEP 9:
            // Return original frame and enhanced ROI.

            onResult(
                DetectionResult(
                    bitmap = bitmap,

                    detections = if (selectionChanged) {

                        emptyList()

                    } else {

                        detections
                    },

                    enhancedBitmap = enhancedBitmap,

                    roiRect = roiRect
                )
            )

        } catch (e: Exception) {

            Log.e(
                TAG,
                "FRAME_ANALYSIS_FAILED",
                e
            )

            resetAdaptiveState()

        } finally {

            image.close()
        }
    }

    // ----------------------------------------
    // ADAPTIVE OBJECT STATE
    // ----------------------------------------

    private fun updateObjectState(
        label: String,
        rect: RectF
    ) {

        val previousRect =
            previousObjectRect

        val objectChanged =

            previousObjectLabel != label ||

                    previousRect == null ||

                    calculateIoU(
                        previousRect,
                        rect
                    ) < OBJECT_IOU_THRESHOLD

        if (objectChanged) {

            adaptiveEnhancer.reset()
        }

        previousObjectLabel = label

        previousObjectRect = RectF(rect)
    }

    private fun resetAdaptiveState() {

        adaptiveEnhancer.reset()

        previousObjectLabel = null

        previousObjectRect = null
    }

    // ----------------------------------------
    // INTERSECTION OVER UNION
    // ----------------------------------------

    private fun calculateIoU(
        first: RectF,
        second: RectF
    ): Float {

        val intersectionLeft =
            maxOf(first.left, second.left)

        val intersectionTop =
            maxOf(first.top, second.top)

        val intersectionRight =
            minOf(first.right, second.right)

        val intersectionBottom =
            minOf(first.bottom, second.bottom)

        val intersectionWidth =

            (
                    intersectionRight -
                            intersectionLeft
                    ).coerceAtLeast(0f)

        val intersectionHeight =

            (
                    intersectionBottom -
                            intersectionTop
                    ).coerceAtLeast(0f)

        val intersectionArea =
            intersectionWidth *
                    intersectionHeight

        val firstArea =
            first.width().coerceAtLeast(0f) *
                    first.height().coerceAtLeast(0f)

        val secondArea =
            second.width().coerceAtLeast(0f) *
                    second.height().coerceAtLeast(0f)

        val unionArea =
            firstArea +
                    secondArea -
                    intersectionArea

        return if (unionArea > 0f) {

            intersectionArea / unionArea

        } else {

            0f
        }
    }

    // ----------------------------------------
    // CAMERA ORIENTATION
    // ----------------------------------------

    private fun rotateBitmap(
        bitmap: Bitmap,
        rotation: Int
    ): Bitmap {

        if (rotation == 0) {

            return bitmap
        }

        val matrix = Matrix().apply {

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

    companion object {

        private const val TAG =
            "FrameAnalyzer"

        private const val OBJECT_IOU_THRESHOLD =
            0.30f

        private val SUPPORTED_OBJECTS = setOf(
            "ishihara_plate",
            "laptop_screen"
        )
    }
}
