package com.assistant.voicehelper.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.assistant.voicehelper.model.AssistantAction
import java.util.Locale

class VoiceAssistantManager(
    private val context: Context,
    private val onTranscriptReady: (String) -> Unit,
    private val onListeningStateChanged: (Boolean) -> Unit,
    private val onErrorMessage: (String) -> Unit
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private val activeLocale = Locale("bn", "BD")

    init {
        tts = TextToSpeech(context.applicationContext, this)
        setupRecognizer()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(activeLocale)
            isTtsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                result != TextToSpeech.LANG_NOT_SUPPORTED
            if (!isTtsReady) {
                tts?.setLanguage(Locale.US)
                isTtsReady = true
            }
        }
    }

    private fun setupRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onErrorMessage("এই ডিভাইসে Speech Recognition সার্ভিস পাওয়া যায়নি।")
            return
        }

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    onListeningStateChanged(true)
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    onListeningStateChanged(false)
                }

                override fun onError(error: Int) {
                    onListeningStateChanged(false)
                    onErrorMessage(mapRecognizerError(error))
                }

                override fun onResults(results: Bundle?) {
                    onListeningStateChanged(false)
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spokenText = matches?.firstOrNull().orEmpty()
                    if (spokenText.isNotBlank()) {
                        onTranscriptReady(spokenText)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    fun startListening() {
        // TTS চলমান থাকলে আগে থামিয়ে নিচ্ছি যাতে মাইক্রোফোন নিজের কথা না শোনে
        tts?.stop()

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        speechRecognizer?.startListening(intent)
    }

    fun stopListening() {
        speechRecognizer?.stopListening()
        onListeningStateChanged(false)
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        if (!isTtsReady || text.isBlank()) return

        val utteranceId = "utt_${System.currentTimeMillis()}"
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) {
                if (id == utteranceId) onDone?.invoke()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {}
        })

        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun parseCommand(rawText: String): AssistantAction {
        val text = rawText.trim().lowercase()

        return when {
            text.contains("স্ক্রিন পড়") || text.contains("পড়ে শোনা") || text.contains("read screen") -> {
                AssistantAction.ReadScreen
            }
            text.contains("পেছনে") || text.contains("ব্যাক") || text.contains("go back") -> {
                AssistantAction.NavigateBack
            }
            text.contains("হোম") || text.contains("home") -> {
                AssistantAction.NavigateHome
            }
            text.contains("রিসেন্ট") || text.contains("recent") -> {
                AssistantAction.OpenRecents
            }
            text.contains("ক্লিক") || text.contains("চাপো") || text.contains("খোলো") || text.startsWith("click ") -> {
                val target = text
                    .replace("বাটনে ক্লিক করো", "")
                    .replace("ক্লিক করো", "")
                    .replace("ক্লিক", "")
                    .replace("চাপো", "")
                    .replace("খোলো", "")
                    .replace("click", "")
                    .trim()
                if (target.isNotEmpty()) AssistantAction.ClickTarget(target)
                else AssistantAction.Unknown(rawText)
            }
            else -> AssistantAction.Unknown(rawText)
        }
    }

    private fun mapRecognizerError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "অডিও রেকর্ডিংয়ে সমস্যা হয়েছে।"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "মাইক্রোফোন অনুমতি দেওয়া নেই।"
        SpeechRecognizer.ERROR_NO_MATCH -> "কোনো কথা শনাক্ত করা যায়নি।"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "কথা বলার সময় শেষ হয়েছে।"
        SpeechRecognizer.ERROR_NETWORK -> "নেটওয়ার্ক সংযোগ পাওয়া যায়নি।"
        else -> "ভয়েস রিকগনিশন ত্রুটি (কোড: $code)"
    }

    fun release() {
        speechRecognizer?.destroy()
        speechRecognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
