
package com.buggy.colorvisionassist.camera

import android.graphics.RectF
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.buggy.colorvisionassist.detector.DetectionResult
import com.buggy.colorvisionassist.detector.YOLODetector
import com.buggy.colorvisionassist.model.Detection
import com.buggy.colorvisionassist.processing.Daltonizer
import com.buggy.colorvisionassist.utils.cropBitmap
import com.buggy.colorvisionassist.utils.toBitmap

class FrameAnalyzer(
    private val detector: YOLODetector,
    private val onResult: (DetectionResult) -> Unit,
    private val detectionThreshold: Float = 0.60f,
    private val enhancementStrength: Float = 0.5f,
    private val protanopiaEnhancement: Boolean = true,
    private val autoEnhancement: Boolean = true
) : ImageAnalysis.Analyzer {

    private val daltonizer = Daltonizer()
    private var smoothedRect: RectF? = null

    private val smoothingFactor = 0.2f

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
             * Run YOLO object detection.
             */
            val detections: List<Detection> =
                detector.detect(bitmap)
                    .filter {
                        it.confidence >= detectionThreshold
                    }

            Log.d(
                TAG,
                "YOLO returned ${detections.size} detection(s)"
            )

            detections.forEach { detection ->

                Log.d(
                    TAG,
                    "YOLO Detection: " +
                            "${detection.label} " +
                            "confidence=${detection.confidence} " +
                            "box=${detection.boundingBox}"
                )
            }

            /*
             * Enhancement output.
             */
            var enhancedBitmap: android.graphics.Bitmap? = null

            var roiRect: RectF? = null

            /*
             * Currently the strongest detected object
             * is selected for enhancement.
             */
            val strongestDetection =
                detections.maxByOrNull {
                    it.confidence
                }

            strongestDetection?.let { detection ->

                val rawBox = detection.boundingBox

                val previousBox = smoothedRect

                val box = if (previousBox == null) {
                    RectF(rawBox)
                } else {
                    RectF(
                        previousBox.left + (rawBox.left - previousBox.left) * smoothingFactor,
                        previousBox.top + (rawBox.top - previousBox.top) * smoothingFactor,
                        previousBox.right + (rawBox.right - previousBox.right) * smoothingFactor,
                        previousBox.bottom + (rawBox.bottom - previousBox.bottom) * smoothingFactor
                    )
                }

                smoothedRect = RectF(box)

                Log.d(
                    TAG,
                    "Strongest: ${detection.label}, " +
                            "confidence=${detection.confidence}, " +
                            "box=$box"
                )

                /*
                 * Keep the bounding box inside the
                 * camera bitmap.
                 */
                val safeRect = RectF(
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

                /*
                 * Ignore extremely small detections.
                 */
                if (
                    safeRect.width() > 4f &&
                    safeRect.height() > 4f
                ) {

                    /*
                     * Keep ROI available for the UI.
                     */
                    roiRect = safeRect

                    /*
                     * Automatically enhance the detected
                     * region when the required settings
                     * are enabled.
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
             *
             * YOLO does not produce the old MediaPipe
             * ObjectDetectorHelper.ResultBundle, so
             * resultBundle is temporarily null.
             */
            onResult(
                DetectionResult(
                    bitmap = bitmap,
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