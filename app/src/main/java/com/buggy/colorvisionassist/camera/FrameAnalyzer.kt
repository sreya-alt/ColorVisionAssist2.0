package com.buggy.colorvisionassist.camera

import android.graphics.RectF
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.buggy.colorvisionassist.detector.DetectionResult
import com.buggy.colorvisionassist.detector.ObjectDetectorHelper
import com.buggy.colorvisionassist.model.Detection
import com.buggy.colorvisionassist.processing.Daltonizer
import com.buggy.colorvisionassist.utils.cropBitmap
import com.buggy.colorvisionassist.utils.toBitmap

class FrameAnalyzer(
    private val detector: ObjectDetectorHelper,
    private val onResult: (DetectionResult) -> Unit,
    private val detectionThreshold: Float =
        ObjectDetectorHelper.THRESHOLD_DEFAULT,
    private val enhancementStrength: Float = 0.5f,
    private val protanopiaEnhancement: Boolean = true,
    private val autoEnhancement: Boolean = true
) : ImageAnalysis.Analyzer {

    private val daltonizer = Daltonizer()

    override fun analyze(image: ImageProxy) {

        try {

            Log.d(TAG, "Frame received")

            /*
             * Convert camera frame to Bitmap.
             */
            val bitmap = image.toBitmap()

            Log.d(
                TAG,
                "Bitmap created: ${bitmap.width} x ${bitmap.height}"
            )

            /*
             * Run EfficientDet.
             */
            val resultBundle = detector.detectImage(bitmap)

            if (resultBundle == null) {

                Log.d(
                    TAG,
                    "Detector returned NULL"
                )

                return
            }

            Log.d(
                TAG,
                "Detector returned ${resultBundle.results.size} result(s)"
            )

            /*
             * Convert MediaPipe detections.
             */
            val detections =
                resultBundle.results.flatMap { result ->

                    Log.d(
                        TAG,
                        "MediaPipe detection count: ${
                            result.detections().size
                        }"
                    )

                    result.detections().mapNotNull { detection ->

                        val category =
                            detection
                                .categories()
                                .maxByOrNull {
                                    it.score()
                                }
                                ?: return@mapNotNull null

                        val confidence =
                            category.score()

                        val label =
                            category.categoryName()

                        Log.d(
                            TAG,
                            "Detection: $label ($confidence)"
                        )

                        /*
                         * Ignore weak detections.
                         */
                        if (confidence < detectionThreshold) {
                            return@mapNotNull null
                        }

                        Detection(
                            classId = category.index(),
                            label = label,
                            confidence = confidence,
                            boundingBox =
                                RectF(
                                    detection.boundingBox()
                                )
                        )
                    }
                }

            Log.d(
                TAG,
                "Accepted detections: ${detections.size}"
            )

            /*
             * Enhancement output.
             */
            var enhancedBitmap:
                    android.graphics.Bitmap? = null

            var roiRect: RectF? = null

            /*
             * Temporary enhancement:
             * strongest detection only.
             */
            val strongestDetection =
                detections.maxByOrNull {
                    it.confidence
                }

            strongestDetection?.let { detection ->

                val box = detection.boundingBox

                Log.d(
                    TAG,
                    "Strongest: ${detection.label}, " +
                            "confidence=${detection.confidence}, " +
                            "box=$box"
                )

                val safeRect =
                    RectF(
                        box.left.coerceIn(
                            0f,
                            bitmap.width.toFloat()
                        ),

                        box.top.coerceIn(
                            0f,
                            bitmap.height.toFloat()
                        ),

                        box.right.coerceIn(
                            0f,
                            bitmap.width.toFloat()
                        ),

                        box.bottom.coerceIn(
                            0f,
                            bitmap.height.toFloat()
                        )
                    )

                if (
                    safeRect.width() > 4f &&
                    safeRect.height() > 4f
                ) {

                    /*
                     * Keep the ROI available for the UI.
                     */
                    roiRect = safeRect

                    /*
                     * Only automatically enhance when
                     * both enhancement settings are enabled.
                     */
                    if (
                        protanopiaEnhancement &&
                        autoEnhancement
                    ) {

                        val cropped =
                            cropBitmap(
                                bitmap,
                                safeRect
                            )

                        enhancedBitmap =
                            daltonizer.enhance(
                                cropped,
                                enhancementStrength
                            )

                        Log.d(
                            TAG,
                            "Automatic protanopia enhancement applied"
                        )

                    } else {

                        Log.d(
                            TAG,
                            "Enhancement skipped: " +
                                    "protanopia=$protanopiaEnhancement, " +
                                    "auto=$autoEnhancement"
                        )
                    }
                }
            }

            /*
             * Send result to UI.
             */
            onResult(
                DetectionResult(
                    bitmap = bitmap,
                    resultBundle = resultBundle,
                    detections = detections,
                    enhancedBitmap = enhancedBitmap,
                    roiRect = roiRect
                )
            )

        } catch (e: Exception) {

            Log.e(
                TAG,
                "Frame analysis failed",
                e
            )

        } finally {

            image.close()
        }
    }

    companion object {
        private const val TAG = "FrameAnalyzer"
    }
}