package fr.tofpon.mentor

import android.content.Context
import android.media.ToneGenerator

sealed interface TurnResult {
    data class Accepted(val command: Command) : TurnResult
    data class Review(val text: String, val message: String) : TurnResult
    data class Unavailable(val message: String) : TurnResult
    data object Cancelled : TurnResult
}

internal class SpeechTurn(
    private val context: Context,
    private val allowed: () -> Boolean,
    private val status: (String) -> Unit
) {
    fun run(tone: ToneGenerator, samples: ShortArray? = null): TurnResult {
        if (!allowed()) return TurnResult.Cancelled
        val clip = samples?.let {
            status("Dictée Android…")
            runCatching { context.listenLocally(allowed, status, it) {} }.getOrNull()
        }
        if (!allowed()) return TurnResult.Cancelled
        val text = clip?.text ?: try {
            context.listenLocally(allowed, status, null) {
                status("Je t’écoute · Android")
                tone.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
            }?.text
        } catch (_: java.util.concurrent.ExecutionException) {
            return TurnResult.Unavailable("Dictée Android indisponible. Vérifie le français hors connexion.")
        }
        if (!allowed() || text == null) return TurnResult.Cancelled
        val command = Commands.parse(text)
        if (command != null && command.quick && context.quickEnabled()) return TurnResult.Accepted(command)
        val review = TurnResult.Review(text, "Commande à vérifier")
        if (command == null || !context.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean("spoken",true)) {
            return review
        }
        status("Je relis la commande…")
        val spoken = runCatching {
            LocalVoice(context).use { it.say(Dialogue.prompt(command), allowed) }
        }.getOrDefault(false)
        if (!allowed()) return TurnResult.Cancelled
        if (!spoken) return TurnResult.Review(text, "Voix française indisponible · Vérifie à l’écran")
        val response = runCatching {
            context.listenLocally(allowed, status, null, timeoutMs = 7000) {
                status("Oui, non ou annule ?")
                tone.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
            }
        }.getOrNull()
        if (!allowed()) return TurnResult.Cancelled
        return when (Dialogue.decide(response?.text.orEmpty().lowercase(), response?.confidence)) {
            Answer.YES -> TurnResult.Accepted(command)
            Answer.NO -> TurnResult.Cancelled
            Answer.MANUAL -> review
        }
    }
}
