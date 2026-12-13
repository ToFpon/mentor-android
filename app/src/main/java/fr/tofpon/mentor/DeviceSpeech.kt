package fr.tofpon.mentor

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

internal data class Dictation(val text: String, val reliable: Boolean)

internal fun Bundle.dictation(): Dictation? {
    val raw = getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return null
    val text = raw.replace(Regex("[\\u00a0\\u202f]"), " ").trim().trimEnd('.', '!', '?').trim()
    if (text.isEmpty()) return null
    val score = getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)?.firstOrNull()
    return Dictation(text, score != null && score in 0.85f..1f)
}

/** A single direct dictation. Never use the network-capable generic recognizer. */
internal class DeviceSpeech(
    private val context: Context,
    private val message: (String) -> Unit,
    private val complete: (Dictation?) -> Unit,
    private val fallback: () -> Unit
) : RecognitionListener {
    private val handler = Handler(Looper.getMainLooper())
    private var engine: SpeechRecognizer? = null
    private var closed = false
    private var ready = false
    private val guard = object : Runnable {
        override fun run() {
            if (closed) return
            if (!context.canListen()) finish(null) else handler.postDelayed(this, 200)
        }
    }
    private val timeout = Runnable { if (ready) finish(null) else unavailable() }

    fun start() {
        // Wait for the wake-word recorder to release the microphone, off the UI thread.
        handler.postDelayed(timeout, 5000)
        handler.post(guard)
        Thread {
            synchronized(Session.recorder) {
                handler.post {
                    if (closed) return@post
                    if (!context.canListen()) return@post finish(null)
                    runCatching {
                        check(SpeechRecognizer.isOnDeviceRecognitionAvailable(context))
                        val local = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                        engine = local
                        local.setRecognitionListener(this)
                        local.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                        })
                    }.onFailure { unavailable() }
                }
            }
        }.start()
    }

    fun close() {
        if (closed) return
        closed = true
        handler.removeCallbacksAndMessages(null)
        runCatching { engine?.cancel() }
        runCatching { engine?.destroy() }
        engine = null
    }

    private fun unavailable() {
        if (closed) return
        close()
        fallback()
    }

    private fun finish(result: Dictation?) {
        if (closed) return
        close()
        complete(result)
    }

    override fun onReadyForSpeech(params: Bundle?) {
        if (closed) return
        ready = true
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, 12000)
        message("Je t’écoute · Android")
    }

    override fun onPartialResults(partialResults: Bundle?) {
        if (!closed) partialResults?.dictation()?.let { message(it.text) }
    }

    override fun onResults(results: Bundle?) = finish(results?.dictation())
    override fun onError(error: Int) {
        when (error) {
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH -> finish(null)
            else -> unavailable()
        }
    }
    override fun onEndOfSpeech() { if (!closed) message("Je vérifie la dictée…") }
    override fun onBeginningOfSpeech() {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}
}
