package com.miniocean404.sdk.player.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One recognizer at a time. Its listener is valid only until the recognizer is released. */
internal class DanmuSpeechRecognition(
    private val context: Context,
    private val onFinished: (String) -> Unit,
    private val onError: (Int) -> Unit,
) {
    var ready by mutableStateOf(false)
        private set
    var listening by mutableStateOf(false)
        private set
    var finishing by mutableStateOf(false)
        private set
    var samples by mutableStateOf<List<Float>>(emptyList())
        private set

    private var recognizer: SpeechRecognizer? = null
    private var finalText by mutableStateOf<String?>(null)
    val hasResult: Boolean get() = finalText != null

    fun start() {
        cancel()
        try {
            val service =
                when {
                    SpeechRecognizer.isRecognitionAvailable(context) -> {
                        SpeechRecognizer.createSpeechRecognizer(context)
                    }

                    Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context) -> {
                        SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                    }

                    else -> {
                        onError(R.string.sdk_player_ui_danmu_composer_voice_unavailable)
                        return
                    }
                }
            recognizer = service
            service.setRecognitionListener(listener(service))
            val intent =
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE,
                        context.resources.configuration.locales[0]
                            .toLanguageTag(),
                    )
            service.startListening(intent)
        } catch (_: SecurityException) {
            fail(R.string.sdk_player_ui_danmu_composer_voice_permission_denied)
        } catch (_: IllegalStateException) {
            fail(R.string.sdk_player_ui_danmu_composer_voice_unavailable)
        }
    }

    fun finish() {
        val text = finalText
        if (text != null) {
            cancel()
            onFinished(text)
        } else if (!finishing) {
            finishing = true
            if (listening) {
                try {
                    recognizer?.stopListening()
                } catch (_: IllegalStateException) {
                    fail(R.string.sdk_player_ui_danmu_composer_voice_unavailable)
                }
            }
            listening = false
        }
    }

    fun timeout() = fail(R.string.sdk_player_ui_danmu_composer_voice_unavailable)

    fun cancel() {
        finalText = null
        finishing = false
        ready = false
        listening = false
        samples = emptyList()
        release(cancel = true)
    }

    private fun release(cancel: Boolean) {
        val service = recognizer ?: return
        recognizer = null
        try {
            if (cancel) service.cancel()
        } finally {
            service.destroy()
        }
    }

    private fun fail(message: Int) {
        cancel()
        onError(message)
    }

    private fun listener(service: SpeechRecognizer) =
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (recognizer !== service) return
                ready = true
                listening = !finishing
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (recognizer !== service || !listening || !rmsdB.isFinite()) return
                val level = ((rmsdB + 2f) / 14f).coerceIn(0f, 1f)
                samples = (samples + level).takeLast(100)
            }

            override fun onEndOfSpeech() {
                if (recognizer === service) listening = false
            }

            override fun onResults(results: Bundle?) {
                if (recognizer !== service) return
                val text =
                    results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { it.isNotBlank() }
                if (text == null) {
                    fail(R.string.sdk_player_ui_danmu_composer_voice_no_match)
                    return
                }
                release(cancel = false)
                ready = true
                listening = false
                if (finishing) {
                    cancel()
                    onFinished(text)
                } else {
                    finalText = text
                }
            }

            override fun onError(error: Int) {
                if (recognizer !== service) return
                fail(
                    when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            R.string.sdk_player_ui_danmu_composer_voice_permission_denied
                        }

                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                            R.string.sdk_player_ui_danmu_composer_voice_model_unavailable
                        }

                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            R.string.sdk_player_ui_danmu_composer_voice_no_match
                        }

                        else -> {
                            R.string.sdk_player_ui_danmu_composer_voice_unavailable
                        }
                    },
                )
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onPartialResults(partialResults: Bundle?) = Unit

            override fun onEvent(
                eventType: Int,
                params: Bundle?,
            ) = Unit
        }
}
