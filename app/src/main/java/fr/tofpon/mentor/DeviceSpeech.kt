package fr.tofpon.mentor

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.*
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CompletableFuture

internal data class Dictation(val text: String, val confidence: Double? = null)

internal fun Bundle.dictation(): Dictation? {
    val raw = getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return null
    val text = raw.replace(Regex("[\\u00a0\\u202f]"), " ").trim().trimEnd('.', '!', '?').trim()
    if (text.isEmpty()) return null
    val score = getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)?.firstOrNull()
    return Dictation(text, score?.takeIf { it in 0f..1f }?.toDouble())
}

/** One on-device session. All recognizer calls and callbacks run on the main thread. */
internal class DeviceSpeech(
    private val context: Context,
    private val message: (String) -> Unit,
    private val complete: (Dictation?) -> Unit,
    private val unavailable: () -> Unit,
    private val allowed: () -> Boolean = { context.canListen() }
) : RecognitionListener {
    private var engine: SpeechRecognizer? = null
    private var closed = false
    private var input: ParcelFileDescriptor? = null
    private var output: ParcelFileDescriptor? = null
    private var onReady: (() -> Unit)? = null

    fun start(samples: ShortArray? = null, ready: () -> Unit = {}) {
        if (closed) return
        if (!allowed()) return finish(null)
        runCatching {
            check(SpeechRecognizer.isOnDeviceRecognitionAvailable(context))
            val local = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            engine = local
            local.setRecognitionListener(this)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            if (samples != null) {
                check(Build.VERSION.SDK_INT >= 33)
                val pipe = ParcelFileDescriptor.createPipe()
                input = pipe[0]
                output = pipe[1]
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16000)
            } else onReady = ready
            local.startListening(intent)
            val sink = output
            if (samples != null && sink != null) {
                val pcm = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                pcm.asShortBuffer().put(samples)
                Thread {
                    try {
                        ParcelFileDescriptor.AutoCloseOutputStream(sink).use { it.write(pcm.array()) }
                    } catch (_: java.io.IOException) {
                        // Cancellation or a service without audio input support closes the pipe.
                    } finally {
                        pcm.array().fill(0)
                    }
                }.start()
            }
        }.onFailure { fail() }
    }

    fun close() {
        if (closed) return
        closed = true
        runCatching { engine?.cancel() }
        runCatching { engine?.destroy() }
        runCatching { input?.close() }
        runCatching { output?.close() }
        engine = null
    }

    private fun fail() {
        if (closed) return
        close()
        unavailable()
    }

    private fun finish(result: Dictation?) {
        if (closed) return
        close()
        complete(result)
    }

    override fun onReadyForSpeech(params: Bundle?) {
        if (closed) return
        onReady?.invoke()
        onReady = null
    }
    override fun onPartialResults(partialResults: Bundle?) {
        if (closed) return
        val text = partialResults?.dictation()?.text ?: return
        if (context is ListeningService) context.showPartial(text) else message(text)
    }
    override fun onResults(results: Bundle?) = finish(results?.dictation())
    override fun onError(error: Int) {
        when (error) {
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH -> finish(null)
            else -> fail()
        }
    }
    override fun onEndOfSpeech() { if (!closed) message("Je vérifie la dictée…") }
    override fun onBeginningOfSpeech() {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onRmsChanged(rmsdB: Float) {
        if (!closed && rmsdB.isFinite()) AudioLevel.dictation(rmsdB)
    }
    override fun onEvent(eventType: Int, params: Bundle?) {}
}

/** Called only by the worker holding Session.recorder, with its AudioRecord stopped. */
internal fun Context.listenLocally(allowed: () -> Boolean, status: (String) -> Unit,
                                   samples: ShortArray?, timeoutMs: Long = 12000, ready: () -> Unit): Dictation? {
    val main = Handler(Looper.getMainLooper())
    val result = CompletableFuture<Dictation?>()
    val session = DeviceSpeech(this, status, { result.complete(it) },
        { result.completeExceptionally(IllegalStateException("Dictée locale indisponible")) }, allowed)
    main.post {
        if (!result.isDone && allowed()) {
            session.start(samples) { if (!result.isDone && allowed()) ready() }
        } else result.complete(null)
    }
    val deadline = SystemClock.elapsedRealtime() + if (samples == null) timeoutMs else 6000
    try {
        while (allowed() && SystemClock.elapsedRealtime() < deadline) {
            if (result.isDone) return result.get()
            Thread.sleep(50)
        }
        return null
    } finally {
        if (result.complete(null)) main.post { session.close() }
    }
}
