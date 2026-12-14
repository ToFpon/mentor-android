package fr.tofpon.mentor

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Used only by the audio worker, while AudioRecord is stopped. */
class LocalVoice(context: Context) : AutoCloseable {
    private val ready = CompletableFuture<Boolean>()
    private val engine = TextToSpeech(context.applicationContext) { ready.complete(it == TextToSpeech.SUCCESS) }
    private var configured = false

    private fun await(signal: CompletableFuture<Boolean>, timeout: Long, allowed: () -> Boolean): Boolean {
        // Bound the wait even if the TTS service never calls back.
        var remaining = timeout
        while (remaining > 0 && allowed()) {
            val slice = minOf(remaining, 50L)
            try {
                return signal.get(slice, TimeUnit.MILLISECONDS)
            } catch (_: TimeoutException) {
                remaining -= slice
            }
        }
        engine.stop()
        return false
    }

    fun say(text: String, allowed: () -> Boolean): Boolean {
        if (!await(ready, 3500, allowed)) return false
        if (!configured) {
            val voice = engine.voices.orEmpty().filter {
                it.locale.language == "fr" && !it.isNetworkConnectionRequired &&
                    KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
            }.maxByOrNull { (if (it.locale == Locale.FRANCE) 1000 else 0) + it.quality }
                ?: return false
            if (engine.setVoice(voice) != TextToSpeech.SUCCESS) return false
            configured = true
        }
        val done = CompletableFuture<Boolean>()
        val id = java.util.UUID.randomUUID().toString()
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) {}
            override fun onDone(utteranceId: String) {
                if (id == utteranceId) done.complete(true)
            }
            @Deprecated("Android TTS callback")
            override fun onError(utteranceId: String) {
                if (id == utteranceId) done.complete(false)
            }
        })
        if (!allowed() || engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) return false
        return await(done, 18000, allowed)
    }

    override fun close() {
        engine.stop()
        engine.shutdown()
    }
}
