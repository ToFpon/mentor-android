package fr.tofpon.mentor

import android.annotation.SuppressLint
import android.content.Context
import android.media.*
import android.os.SystemClock
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.StorageService

/** Reuse the acoustic model without retaining a microphone or a recording between requests. */
object FrenchModel {
    @Volatile private var cached: Model? = null
    fun get(context: Context): Model = cached ?: synchronized(this) {
        cached ?: Model(StorageService.sync(context.applicationContext, "model", "voice")).also { cached = it }
    }
}

class SingleRequest(private val context: Context, private val status: (String) -> Unit) {
    @Volatile private var cancelled = false
    fun cancel() { cancelled = true }
    private fun allowed() = !cancelled && Session.panelVisible && context.canListen()
    private val turn = SpeechTurn(::allowed, status)

    internal fun run(dictation: Dictation? = null): TurnResult {
        if (!allowed()) return TurnResult.Cancelled
        val model = FrenchModel.get(context)
        val spoken = context.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean("spoken",true)
        val voice = if (spoken) LocalVoice(context) else null
        return voice.use {
            synchronized(Session.recorder) {
                if (!allowed()) return TurnResult.Cancelled
                record(model, voice, dictation)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun record(model: Model, voice: LocalVoice?, dictation: Dictation?): TurnResult {
        val rate = 16000
        val buffer = ShortArray(1600)
        val utterance = ShortArray(rate * 10)
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
        try {
            val channel = AudioFormat.CHANNEL_IN_MONO
            val format = AudioFormat.ENCODING_PCM_16BIT
            val size = maxOf(12800, AudioRecord.getMinBufferSize(rate, channel, format))
            val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, channel, format, size)
            try {
                if (dictation != null) {
                    return turn.confirm(model, mic, buffer, voice, tone, dictation.text, false)
                }
                var used = 0
                val decoded = Recognizer(model, rate.toFloat()).use { speech ->
                    if (!allowed()) return TurnResult.Cancelled
                    tone.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
                    Thread.sleep(110)
                    if (!allowed()) return TurnResult.Cancelled
                    mic.startRecording()
                    check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                    status("Je t’écoute…")
                    val deadline = SystemClock.elapsedRealtime() + 10000
                    speech.setWords(true)
                    var result = JSONObject()
                    while (allowed() && SystemClock.elapsedRealtime() < deadline && used < utterance.size) {
                        val count = mic.read(buffer, 0, minOf(buffer.size, utterance.size - used))
                        check(count > 0)
                        AudioLevel.update(buffer, count)
                        buffer.copyInto(utterance, used, 0, count)
                        used += count
                        if (!speech.acceptWaveForm(buffer, count)) continue
                        result = JSONObject(speech.result)
                        if (result.optString("text").isNotBlank()) break
                    }
                    result
                }
                val transcript = decoded.optString("text").trim()
                if (!allowed() || transcript.isBlank()) return TurnResult.Cancelled
                val text = if (Commands.parse(transcript) == null)
                    turn.suggest(model, utterance, used) ?: transcript else transcript
                return turn.confirm(model, mic, buffer, voice, tone, text, context.quickEnabled() && decoded.reliableFor(text))
            } finally {
                mic.release()
                AudioLevel.clear()
                utterance.fill(0)
            }
        } finally {
            tone.release()
        }
    }
}
