
package com.buggy.colorvisionassist.data

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore by preferencesDataStore(
    name = "colorvision_settings"
)

data class UserSettings(
    val detectionConfidence: Float = 0.50f,
    val enhancementStrength: Float = 0.50f,
    val protanopiaEnhancement: Boolean = true,
    val autoEnhancement: Boolean = true,
    val adaptiveEnhancement: Boolean = true,
    val voiceAssistance: Boolean = true
)

class SettingsRepository(context: Context) {

    companion object {

        private const val TAG = "SettingsRepository"

        private val DETECTION_CONFIDENCE =
            floatPreferencesKey("detection_confidence")

        private val ENHANCEMENT_STRENGTH =
            floatPreferencesKey("enhancement_strength")

        private val PROTANOPIA_ENHANCEMENT =
            booleanPreferencesKey("protanopia_enhancement")

        private val AUTO_ENHANCEMENT =
            booleanPreferencesKey("auto_enhancement")

        private val ADAPTIVE_ENHANCEMENT =
            booleanPreferencesKey("adaptive_enhancement")

        private val VOICE_ASSISTANCE =
            booleanPreferencesKey("voice_assistance")
    }

    private val dataStore =
        context.applicationContext.settingsDataStore

    // Read saved settings
    val settingsFlow: Flow<UserSettings> = dataStore.data
        .catch { exception ->

            if (exception is IOException) {

                Log.e(
                    TAG,
                    "SETTINGS_V1_READ_FAILED",
                    exception
                )

                emit(emptyPreferences())

            } else {
                throw exception
            }
        }
        .map { preferences ->

            val settings = UserSettings(

                detectionConfidence = sanitizeConfidence(
                    preferences[DETECTION_CONFIDENCE]
                        ?: 0.50f
                ),

                enhancementStrength = sanitizeStrength(
                    preferences[ENHANCEMENT_STRENGTH]
                        ?: 0.50f
                ),

                protanopiaEnhancement =
                    preferences[PROTANOPIA_ENHANCEMENT]
                        ?: true,

                autoEnhancement =
                    preferences[AUTO_ENHANCEMENT]
                        ?: true,

                adaptiveEnhancement =
                    preferences[ADAPTIVE_ENHANCEMENT]
                        ?: true,

                voiceAssistance =
                    preferences[VOICE_ASSISTANCE]
                        ?: true
            )

            Log.d(
                TAG,
                "SETTINGS_V1_LOADED | $settings"
            )

            settings
        }

    // Save detection confidence
    suspend fun setDetectionConfidence(value: Float) {

        val safeValue = sanitizeConfidence(value)

        dataStore.edit { preferences ->
            preferences[DETECTION_CONFIDENCE] = safeValue
        }

        Log.d(
            TAG,
            "SETTINGS_V1_SAVED | Detection confidence: $safeValue"
        )
    }

    // Save enhancement strength
    suspend fun setEnhancementStrength(value: Float) {

        val safeValue = sanitizeStrength(value)

        dataStore.edit { preferences ->
            preferences[ENHANCEMENT_STRENGTH] = safeValue
        }

        Log.d(
            TAG,
            "SETTINGS_V1_SAVED | Enhancement strength: $safeValue"
        )
    }

    // Save protanopia enhancement preference
    suspend fun setProtanopiaEnhancement(enabled: Boolean) {

        dataStore.edit { preferences ->
            preferences[PROTANOPIA_ENHANCEMENT] = enabled
        }

        Log.d(
            TAG,
            "SETTINGS_V1_SAVED | Protanopia enhancement: $enabled"
        )
    }

    // Save automatic enhancement preference
    suspend fun setAutoEnhancement(enabled: Boolean) {

        dataStore.edit { preferences ->
            preferences[AUTO_ENHANCEMENT] = enabled
        }

        Log.d(
            TAG,
            "SETTINGS_V1_SAVED | Automatic enhancement: $enabled"
        )
    }

    // Save adaptive enhancement preference
    suspend fun setAdaptiveEnhancement(enabled: Boolean) {

        dataStore.edit { preferences ->
            preferences[ADAPTIVE_ENHANCEMENT] = enabled
        }

        Log.d(
            TAG,
            "SETTINGS_V1_SAVED | Adaptive enhancement: $enabled"
        )
    }

    // Save voice assistance preference
    suspend fun setVoiceAssistance(enabled: Boolean) {

        dataStore.edit { preferences ->
            preferences[VOICE_ASSISTANCE] = enabled
        }

        Log.d(
            TAG,
            "SETTINGS_V1_SAVED | Voice assistance: $enabled"
        )
    }

    // Save all settings together
    suspend fun saveSettings(settings: UserSettings) {

        dataStore.edit { preferences ->

            preferences[DETECTION_CONFIDENCE] =
                sanitizeConfidence(settings.detectionConfidence)

            preferences[ENHANCEMENT_STRENGTH] =
                sanitizeStrength(settings.enhancementStrength)

            preferences[PROTANOPIA_ENHANCEMENT] =
                settings.protanopiaEnhancement

            preferences[AUTO_ENHANCEMENT] =
                settings.autoEnhancement

            preferences[ADAPTIVE_ENHANCEMENT] =
                settings.adaptiveEnhancement

            preferences[VOICE_ASSISTANCE] =
                settings.voiceAssistance
        }

        Log.d(TAG, "SETTINGS_V1_ALL_SAVED")
    }

    // Restore default settings
    suspend fun resetSettings() {

        saveSettings(UserSettings())

        Log.d(TAG, "SETTINGS_V1_RESET")
    }

    // Validate detection confidence
    private fun sanitizeConfidence(value: Float): Float {

        return if (value.isFinite()) {
            value.coerceIn(0.30f, 0.90f)
        } else {
            0.50f
        }
    }

    // Validate enhancement strength
    private fun sanitizeStrength(value: Float): Float {

        return if (value.isFinite()) {
            value.coerceIn(0.0f, 1.0f)
        } else {
            0.50f
        }
    }
}
