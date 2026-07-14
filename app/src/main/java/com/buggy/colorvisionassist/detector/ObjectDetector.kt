package com.buggy.colorvisionassist.detector

import android.content.Context
import android.util.Log
import com.buggy.colorvisionassist.utils.FileUtils
import org.tensorflow.lite.Interpreter

class ObjectDetector(
    private val context: Context
) {

    private var interpreter: Interpreter? = null

    fun loadModel() {

        try {

            interpreter = Interpreter(
                FileUtils.loadModelFile(
                    context,
                    "yolov8n.tflite"
                )
            )

            Log.d("ObjectDetector", "YOLO model loaded successfully")

        } catch (e: Exception) {

            Log.e(
                "ObjectDetector",
                "Failed to load model",
                e
            )

        }

    }

}