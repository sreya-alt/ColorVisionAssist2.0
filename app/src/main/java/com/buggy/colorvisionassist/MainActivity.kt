package com.buggy.colorvisionassist

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.buggy.colorvisionassist.ui.HomeScreen
import com.buggy.colorvisionassist.ui.theme.ColorVisionAssistTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            ColorVisionAssistTheme {
                HomeScreen()
            }
        }
    }
}