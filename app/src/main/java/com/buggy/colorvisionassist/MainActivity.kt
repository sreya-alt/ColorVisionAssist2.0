
package com.buggy.colorvisionassist

import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.buggy.colorvisionassist.data.SettingsRepository
import com.buggy.colorvisionassist.data.UserSettings
import com.buggy.colorvisionassist.ui.AboutScreen
import com.buggy.colorvisionassist.ui.CameraScreen
import com.buggy.colorvisionassist.ui.HomeScreen
import com.buggy.colorvisionassist.ui.SettingsScreen
import com.buggy.colorvisionassist.ui.SimulationScreen
import com.buggy.colorvisionassist.ui.theme.ColorVisionAssistTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "MainActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        val settingsRepository = SettingsRepository(
            applicationContext
        )

        setContent {

            ColorVisionAssistTheme {

                var currentScreen by remember {
                    mutableStateOf("home")
                }

                var settingsReturnScreen by remember {
                    mutableStateOf("home")
                }

                var userSettings by remember {
                    mutableStateOf(UserSettings())
                }

                var settingsLoaded by remember {
                    mutableStateOf(false)
                }

                val coroutineScope = rememberCoroutineScope()

                val saveQueue = remember {
                    Channel<UserSettings>(Channel.CONFLATED)
                }

                // Load previously saved settings
                LaunchedEffect(Unit) {

                    try {

                        userSettings =
                            settingsRepository.settingsFlow.first()

                        Log.d(
                            TAG,
                            "MAIN_V5_SETTINGS_LOADED | $userSettings"
                        )

                    } catch (exception: CancellationException) {

                        throw exception

                    } catch (exception: Exception) {

                        Log.e(
                            TAG,
                            "MAIN_V5_SETTINGS_LOAD_FAILED",
                            exception
                        )

                        Toast.makeText(
                            this@MainActivity,
                            "Unable to load saved settings",
                            Toast.LENGTH_SHORT
                        ).show()
                    }

                    settingsLoaded = true
                }

                // Save settings sequentially.
                // Rapid slider changes retain the latest values.
                LaunchedEffect(saveQueue) {

                    for (settings in saveQueue) {

                        try {

                            settingsRepository.saveSettings(settings)

                            Log.d(
                                TAG,
                                "MAIN_V5_SETTINGS_SAVED | $settings"
                            )

                        } catch (exception: CancellationException) {

                            throw exception

                        } catch (exception: Exception) {

                            Log.e(
                                TAG,
                                "MAIN_V5_SETTINGS_SAVE_FAILED",
                                exception
                            )

                            Toast.makeText(
                                this@MainActivity,
                                "Unable to save settings",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }

                // Update UI immediately and queue persistent saving
                fun updateSettings(
                    updatedSettings: UserSettings
                ) {

                    if (updatedSettings == userSettings) {
                        return
                    }

                    userSettings = updatedSettings

                    val result = saveQueue.trySend(
                        updatedSettings
                    )

                    if (result.isFailure) {

                        Log.e(
                            TAG,
                            "MAIN_V5_SETTINGS_QUEUE_FAILED"
                        )

                        Toast.makeText(
                            this@MainActivity,
                            "Unable to queue settings for saving",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }

                // Wait until stored preferences are loaded
                if (!settingsLoaded) {

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }

                } else {

                    when (currentScreen) {

                        "home" -> {

                            HomeScreen(

                                onStartCamera = {
                                    currentScreen = "camera"
                                },

                                onOpenSettings = {

                                    settingsReturnScreen = "home"
                                    currentScreen = "settings"
                                },

                                onOpenAbout = {
                                    currentScreen = "about"
                                },

                                onOpenSimulation = {
                                    currentScreen = "simulation"
                                }
                            )
                        }

                        "camera" -> {

                            CameraScreen(

                                onBack = {
                                    currentScreen = "home"
                                },

                                onOpenSettings = {

                                    settingsReturnScreen = "camera"
                                    currentScreen = "settings"
                                },

                                detectionThreshold =
                                    userSettings.detectionConfidence,

                                enhancementStrength =
                                    userSettings.enhancementStrength,

                                protanopiaEnhancement =
                                    userSettings.protanopiaEnhancement,

                                autoEnhancement =
                                    userSettings.autoEnhancement,

                                adaptiveEnhancement =
                                    userSettings.adaptiveEnhancement,

                                voiceAssistance =
                                    userSettings.voiceAssistance
                            )
                        }

                        "simulation" -> {

                            SimulationScreen(

                                onBack = {
                                    currentScreen = "home"
                                },

                                initialStrength =
                                    userSettings.enhancementStrength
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

                            BackHandler {
                                currentScreen = settingsReturnScreen
                            }

                            SettingsScreen(

                                onBack = {
                                    currentScreen = settingsReturnScreen
                                },

                                detectionConfidence =
                                    userSettings.detectionConfidence,

                                onDetectionConfidenceChange = { value ->

                                    updateSettings(
                                        userSettings.copy(
                                            detectionConfidence =
                                                value.coerceIn(
                                                    0.30f,
                                                    0.90f
                                                )
                                        )
                                    )
                                },

                                enhancementStrength =
                                    userSettings.enhancementStrength,

                                onEnhancementStrengthChange = { value ->

                                    updateSettings(
                                        userSettings.copy(
                                            enhancementStrength =
                                                value.coerceIn(
                                                    0.0f,
                                                    1.0f
                                                )
                                        )
                                    )
                                },

                                protanopiaEnhancement =
                                    userSettings.protanopiaEnhancement,

                                onProtanopiaEnhancementChange = { enabled ->

                                    updateSettings(
                                        userSettings.copy(
                                            protanopiaEnhancement =
                                                enabled
                                        )
                                    )
                                },

                                autoEnhancement =
                                    userSettings.autoEnhancement,

                                onAutoEnhancementChange = { enabled ->

                                    updateSettings(
                                        userSettings.copy(
                                            autoEnhancement = enabled
                                        )
                                    )
                                },

                                adaptiveEnhancement =
                                    userSettings.adaptiveEnhancement,

                                onAdaptiveEnhancementChange = { enabled ->

                                    updateSettings(
                                        userSettings.copy(
                                            adaptiveEnhancement = enabled
                                        )
                                    )
                                },

                                voiceAssistance =
                                    userSettings.voiceAssistance,

                                onVoiceAssistanceChange = { enabled ->

                                    updateSettings(
                                        userSettings.copy(
                                            voiceAssistance = enabled
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
