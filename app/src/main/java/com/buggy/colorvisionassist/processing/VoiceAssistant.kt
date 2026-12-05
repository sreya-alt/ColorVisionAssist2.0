
package com.buggy.colorvisionassist.processing

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class VoiceAssistant(
    context: Context
) {

    companion object {

        private const val TAG = "VoiceAssistant"

        private const val SPEECH_RATE = 0.90f

        private const val SPEECH_PITCH = 1.0f
    }

    private val mainHandler =
        Handler(Looper.getMainLooper())

    private var textToSpeech: TextToSpeech? = null

    private var isReady = false

    private var isEnabled = true

    private var isReleased = false

    private var initializationFailed = false

    private var pendingSpeech: String? = null

    private var utteranceCounter = 0L

    // ----------------------------------------
    // INITIALIZE TEXT-TO-SPEECH ENGINE
    // ----------------------------------------

    init {

        textToSpeech = TextToSpeech(
            context.applicationContext
        ) { status ->

            mainHandler.post {

                initializeEngine(status)
            }
        }
    }

    private fun initializeEngine(status: Int) {

        if (isReleased) {
            return
        }

        val engine = textToSpeech ?: return

        if (status != TextToSpeech.SUCCESS) {

            isReady = false

            initializationFailed = true

            pendingSpeech = null

            Log.e(
                TAG,
                "VOICE_V1_INIT_FAILED | Status: $status"
            )

            return
        }

        // Prefer Indian English.

        var selectedLocale =
            Locale("en", "IN")

        var languageResult =
            engine.setLanguage(selectedLocale)

        // Fall back to US English if required.

        if (languageResult < TextToSpeech.LANG_AVAILABLE) {

            selectedLocale = Locale.US

            languageResult =
                engine.setLanguage(selectedLocale)
        }

        if (languageResult < TextToSpeech.LANG_AVAILABLE) {

            isReady = false

            initializationFailed = true

            pendingSpeech = null

            Log.e(
                TAG,
                "VOICE_V1_LANGUAGE_UNAVAILABLE"
            )

            return
        }

        engine.setSpeechRate(SPEECH_RATE)

        engine.setPitch(SPEECH_PITCH)

        isReady = true

        initializationFailed = false

        Log.d(
            TAG,

            "VOICE_V1_READY" +
                    " | Language: ${selectedLocale.toLanguageTag()}" +
                    " | Speech rate: $SPEECH_RATE" +
                    " | Pitch: $SPEECH_PITCH"
        )

        // Speak the latest pending request, if any.

        val queuedSpeech = pendingSpeech

        pendingSpeech = null

        if (isEnabled && !queuedSpeech.isNullOrBlank()) {

            speakInternal(queuedSpeech)
        }
    }

    // ----------------------------------------
    // ENABLE OR DISABLE VOICE ASSISTANCE
    // ----------------------------------------

    fun setEnabled(enabled: Boolean) {

        runOnMain {

            if (isReleased) {
                return@runOnMain
            }

            isEnabled = enabled

            if (!enabled) {

                pendingSpeech = null

                textToSpeech?.stop()
            }

            Log.d(
                TAG,
                "VOICE_V1_CONFIGURATION | Enabled: $enabled"
            )
        }
    }

    // ----------------------------------------
    // SPEAK IDENTIFIED COLOUR
    // ----------------------------------------

    fun speakColor(
        result: ColorAnalyzer.ColorResult
    ) {

        speak(result.spokenText)
    }

    // ----------------------------------------
    // SPEAK CUSTOM TEXT
    // ----------------------------------------

    fun speak(text: String) {

        val safeText = text.trim()

        if (safeText.isEmpty()) {
            return
        }

        runOnMain {

            if (
                isReleased ||
                !isEnabled ||
                initializationFailed
            ) {

                return@runOnMain
            }

            // If initialization is still running,
            // retain only the latest speech request.

            if (!isReady) {

                pendingSpeech = safeText

                Log.d(
                    TAG,
                    "VOICE_V1_PENDING | Text: $safeText"
                )

                return@runOnMain
            }

            speakInternal(safeText)
        }
    }

    private fun speakInternal(text: String) {

        if (
            isReleased ||
            !isEnabled ||
            !isReady
        ) {

            return
        }

        val engine = textToSpeech ?: return

        utteranceCounter++

        val utteranceId =
            "colorvision_voice_$utteranceCounter"

        // QUEUE_FLUSH replaces previous speech.
        // This prevents a backlog during repeated taps.

        val result = engine.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            utteranceId
        )

        if (result == TextToSpeech.SUCCESS) {

            Log.d(
                TAG,

                "VOICE_V1_SPEAK" +
                        " | Text: $text" +
                        " | Utterance ID: $utteranceId"
            )

        } else {

            Log.e(
                TAG,

                "VOICE_V1_SPEAK_FAILED" +
                        " | Result: $result"
            )
        }
    }

    // ----------------------------------------
    // STOP CURRENT SPEECH
    // ----------------------------------------

    fun stop() {

        runOnMain {

            if (isReleased) {
                return@runOnMain
            }

            pendingSpeech = null

            textToSpeech?.stop()

            Log.d(
                TAG,
                "VOICE_V1_STOPPED"
            )
        }
    }

    // ----------------------------------------
    // RELEASE ENGINE RESOURCES
    // ----------------------------------------

    fun release() {

        runOnMain {

            if (isReleased) {
                return@runOnMain
            }

            isReleased = true

            isReady = false

            isEnabled = false

            pendingSpeech = null

            textToSpeech?.stop()

            textToSpeech?.shutdown()

            textToSpeech = null

            Log.d(
                TAG,
                "VOICE_V1_RELEASED"
            )
        }
    }

    // ----------------------------------------
    // MAIN THREAD EXECUTION
    // ----------------------------------------

    private fun runOnMain(
        action: () -> Unit
    ) {

        if (
            Looper.myLooper() ==
            Looper.getMainLooper()
        ) {

            action()

        } else {

            mainHandler.post {
                action()
            }
        }
    }
}
