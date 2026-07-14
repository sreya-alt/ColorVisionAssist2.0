package com.buggy.colorvisionassist

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.buggy.colorvisionassist.ui.HomeScreen
import com.buggy.colorvisionassist.ui.theme.ColorVisionAssistTheme
import com.buggy.colorvisionassist.detector.ObjectDetector

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val detector = ObjectDetector(this)
        detector.loadModel()

        setContent {
            ColorVisionAssistTheme {
                HomeScreen()
            }
        }
    }
}