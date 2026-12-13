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
        val prefs = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)
        val speak = prefs.getBoolean("spoken", true)
        val clip = samples?.let {
            status("Dictée Android…")
            runCatching { context.listenLocally(allowed, status, it) {} }.getOrNull()
        }
        if (!allowed()) return TurnResult.Cancelled
        if (samples != null && clip == null) {
            val retry = "Répète la commande après le bip."
            status(retry)
            if (speak) runCatching { LocalVoice(context).use { it.say(retry, allowed) } }
            if (!allowed()) return TurnResult.Cancelled
        }
        val transcript = clip?.text ?: try {
            context.listenLocally(allowed, status, null) {
                status("Je t’écoute · Android")
                tone.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
            }?.text
        } catch (_: java.util.concurrent.ExecutionException) {
            return TurnResult.Unavailable("Dictée Android indisponible. Vérifie le français hors connexion.")
        }
        if (!allowed() || transcript == null) return TurnResult.Cancelled
        val name = prefs.getString("name", "Mentor")!!
        val text = transcript.removeActivation(name)
        val command = Commands.parse(text)
        if (command != null && command.quick && context.quickEnabled()) return TurnResult.Accepted(command)
        if (command == null) return TurnResult.Review(text, "Commande non reconnue. Corrige le texte.")
        val review = TurnResult.Review(text, if (command.quick) "Commande à vérifier · Actions rapides désactivées"
            else "Commande à vérifier")
        if (!speak) return review
        status("Je relis la commande…")
        val spoken = runCatching {
            LocalVoice(context).use { it.say(Dialogue.prompt(command), allowed) }
        }.getOrDefault(false)
        if (!allowed()) return TurnResult.Cancelled
        if (!spoken) return TurnResult.Review(text, "Voix française indisponible · Vérifie à l’écran")
        val response = runCatching {
            context.listenLocally(allowed, status, null, timeoutMs = 7000) {
                status("Oui, non ou annule ?")
                tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 200)
            }
        }.getOrNull()
        if (!allowed()) return TurnResult.Cancelled
        return when (Dialogue.decide(response?.text.orEmpty().lowercase(), response?.confidence)) {
            Answer.YES -> TurnResult.Accepted(command)
            Answer.NO -> TurnResult.Cancelled
            Answer.MANUAL -> TurnResult.Review(text, "Réponse incertaine. Confirme à l’écran.")
        }
    }
}

internal fun TurnResult.notificationPrompt(): String = when (this) {
    is TurnResult.Review -> if (Commands.parse(text) == null) "Touche pour corriger la commande"
        else "Touche pour confirmer la commande"
    is TurnResult.Accepted -> "Touche pour lancer la commande"
    is TurnResult.Unavailable -> message
    TurnResult.Cancelled -> "Demande annulée"
}

// Some final transcripts still include the wake word, especially in one-breath commands.
internal fun String.removeActivation(name: String): String {
    if (name.isBlank()) return this
    return replaceFirst(Regex("^" + Regex.escape(name) + """[\s\p{Zs},:!.-]+""",
        RegexOption.IGNORE_CASE), "")
}
