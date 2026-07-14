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
        Log.d("ObjectDetector", "loadModel() called")

        try {

            interpreter = Interpreter(
                FileUtils.loadModelFile(
                    context,
                    "1.tflite"
                )
            )

            Log.d(
                "ObjectDetector",
                "Model loaded successfully!"
            )

        } catch (e: Exception) {

            Log.e(
                "ObjectDetector",
                "Failed to load model",
                e
            )

        }

    }
}