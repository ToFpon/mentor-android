package fr.tofpon.mentor

import android.media.*
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

sealed interface TurnResult {
    data class Accepted(val command: Command) : TurnResult
    data class Review(val text: String, val message: String) : TurnResult
    data object Cancelled : TurnResult
}

class SpeechTurn(private val allowed: () -> Boolean, private val status: (String) -> Unit) {
    // A constrained second pass may suggest a time, never execute it automatically.
    fun suggest(model: Model, samples: ShortArray, length: Int, word: String? = null): String? {
        val prefixes = if (word == null) emptyList() else listOf(
            "$word alarme à", "$word réveil à", "$word mets une alarme à", "$word allume la lampe torche",
            "$word éteins la lampe torche", "$word minuteur de", "$word mets un minuteur de"
        )
        val grammar = JSONArray(prefixes + Commands.clockGrammar).toString()
        return Recognizer(model, 16000f, grammar).use { decoder ->
            decoder.acceptWaveForm(samples, length)
            val text = JSONObject(decoder.finalResult).optString("text").trim()
            if (word != null && !text.startsWith("$word ")) return null
            text.removePrefix(if (word == null) "" else "$word ").takeIf { Commands.parse(it) != null }
        }
    }

    private fun response(mic: AudioRecord, decoder: Recognizer, buffer: ShortArray): Answer {
        val until = SystemClock.elapsedRealtime() + 7000
        while (allowed() && SystemClock.elapsedRealtime() < until) {
            val count = mic.read(buffer, 0, buffer.size)
            AudioLevel.update(buffer, count)
            check(count > 0)
            if (!decoder.acceptWaveForm(buffer, count)) continue
            val result = JSONObject(decoder.result)
            val text = result.optString("text").trim()
            if (text.isEmpty()) continue
            val confidence = result.optJSONArray("result")?.optJSONObject(0)?.optDouble("conf") ?: 0.0
            return Dialogue.decide(text, confidence)
        }
        return Answer.MANUAL
    }


    fun confirm(model: Model, mic: AudioRecord, buffer: ShortArray, voice: LocalVoice?,
                tone: ToneGenerator, text: String, reliable: Boolean): TurnResult {
        if (mic.recordingState == AudioRecord.RECORDSTATE_RECORDING) mic.stop()
        AudioLevel.clear()
        if (!allowed() || text.isBlank()) return TurnResult.Cancelled
        val command = Commands.parse(text)
        if (command != null && command.quick && reliable) return TurnResult.Accepted(command)
        val review = TurnResult.Review(text, "Commande à vérifier")
        if (voice == null) return review
        if (command == null) {
            status(review.message)
            runCatching { voice.say("Je n’ai pas compris. Vérifie la commande à l’écran.", allowed) }
            return review
        }
        status("Je relis la commande…")
        val spoken = runCatching { voice.say(Dialogue.prompt(command), allowed) }.getOrDefault(false)
        if (!allowed()) return TurnResult.Cancelled
        if (!spoken) return TurnResult.Review(text, "Voix française indisponible · Vérifie à l’écran")
        val answer = Recognizer(model, 16000f, Dialogue.grammar).use { decoder ->
            decoder.setWords(true)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
            Thread.sleep(130)
            if (!allowed()) return TurnResult.Cancelled
            mic.startRecording()
            status("Oui, non ou annule ?")
            response(mic, decoder, buffer)
        }
        mic.stop()
        AudioLevel.clear()
        if (!allowed()) return TurnResult.Cancelled
        if (answer == Answer.YES) return TurnResult.Accepted(command)
        val message = if (answer == Answer.NO) "Demande annulée." else "Vérifie la commande à l’écran."
        runCatching { voice.say(message, allowed) }
        return if (answer == Answer.NO) TurnResult.Cancelled else TurnResult.Review(text, message)
    }
}
