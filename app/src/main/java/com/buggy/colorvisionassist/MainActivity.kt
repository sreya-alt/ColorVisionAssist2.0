package com.buggy.colorvisionassist

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.buggy.colorvisionassist.ui.AboutScreen
import com.buggy.colorvisionassist.ui.CameraScreen
import com.buggy.colorvisionassist.ui.HomeScreen
import com.buggy.colorvisionassist.ui.SettingsScreen
import com.buggy.colorvisionassist.ui.theme.ColorVisionAssistTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            ColorVisionAssistTheme {

                var currentScreen by remember {
                    mutableStateOf("home")
                }

                var detectionConfidence by remember {
                    mutableStateOf(0.60f)
                }

                var enhancementStrength by remember {
                    mutableStateOf(0.5f)
                }

                var protanopiaEnhancement by remember {
                    mutableStateOf(true)
                }

                var autoEnhancement by remember {
                    mutableStateOf(true)
                }

                when (currentScreen) {

                    "home" -> {
                        HomeScreen(
                            onStartCamera = {
                                currentScreen = "camera"
                            },
                            onOpenSettings = {
                                currentScreen = "settings"
                            },
                            onOpenAbout = {
                                currentScreen = "about"
                            }
                        )
                    }

                    "camera" -> {
                        CameraScreen(
                            onBack = {
                                currentScreen = "home"
                            },
                            onOpenSettings = {
                                currentScreen = "settings"
                            },
                            detectionThreshold = detectionConfidence,
                            enhancementStrength = enhancementStrength,
                            protanopiaEnhancement = protanopiaEnhancement,
                            autoEnhancement = autoEnhancement
                        )
                    }

                    "about" -> {
                        AboutScreen(
                            onBack = {
                                currentScreen = "home"
                            }
                        )
                    }

                    "settings" -> {
                        SettingsScreen(
                            onBack = {
                                currentScreen = "home"
                            },
                            detectionConfidence = detectionConfidence,
                            onDetectionConfidenceChange = {
                                detectionConfidence = it
                            },
                            enhancementStrength = enhancementStrength,
                            onEnhancementStrengthChange = {
                                enhancementStrength = it
                            },
                            protanopiaEnhancement = protanopiaEnhancement,
                            onProtanopiaEnhancementChange = {
                                protanopiaEnhancement = it
                            },
                            autoEnhancement = autoEnhancement,
                            onAutoEnhancementChange = {
                                autoEnhancement = it
                            }
                        )
                    }
                }
            }
        }
    }
}