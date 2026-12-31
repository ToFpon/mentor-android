package fr.tofpon.mentor

import android.content.Context
import android.media.ToneGenerator

sealed interface TurnResult {
    data class Accepted(val command: Command) : TurnResult
    /** [command]: already analysed off the main thread, so the contacts are not read a second time. */
    data class Review(val text: String, val message: String, val command: Command? = null) : TurnResult
    data class Unavailable(val message: String) : TurnResult
    data object Cancelled : TurnResult
}

internal class SpeechTurn(
    private val context: Context,
    private val allowed: () -> Boolean,
    private val status: (String) -> Unit
) {
    // A one-breath command includes the name. A button or the name alone starts live dictation.
    fun run(tone: ToneGenerator, samples: ShortArray? = null, lockedTurn: Boolean = false): TurnResult {
        if (!allowed()) return TurnResult.Cancelled
        val prefs = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)
        val name = prefs.getString("name", "Mentor")!!
        var spokenCommand: String? = null
        if (samples != null) {
            status("Dictée Android…")
            val replay = runCatching { context.listenLocally(allowed, status, samples) {} }
            if (!allowed()) return TurnResult.Cancelled
            if (replay.isSuccess) {
                // Nothing heard, or not the name: a false alarm. Stay silent, run nothing.
                val rest = replay.getOrNull()?.text?.let { WakeCheck.rest(it, name) }
                    ?: return TurnResult.Cancelled
                if (rest.isNotEmpty()) spokenCommand = rest
            } else {
                // This dictation service cannot read the clip (Android 12, other services).
                val retry = "Répète la commande après le bip."
                status(retry)
                if (prefs.voiceEnabled("responses")) runCatching { LocalVoice(context).use { it.say(retry, allowed) } }
                if (!allowed()) return TurnResult.Cancelled
            }
        }
        fun note(text: String) = Commands.parse(text.removeActivation(name)) is Command.AddNote
        val transcript = spokenCommand ?: try {
            val dictation = context.listenLocally(allowed, status, null, long = ::note) {
                status("Je t’écoute · Android")
                tone.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
            }
            if (allowed() && dictation?.complete == false)
                return TurnResult.Review(dictation.text.removeActivation(name), "Dictée interrompue. Vérifie le texte.")
            dictation?.text
        } catch (_: java.util.concurrent.ExecutionException) {
            return TurnResult.Unavailable("Dictée Android indisponible. Vérifie le français hors connexion.")
        }
        if (!allowed() || transcript == null) return TurnResult.Cancelled
        val text = transcript.removeActivation(name)
        val command = context.parseRequest(text)
        if (lockedTurn && command?.lockSafe != true && command !is Command.Weather)
            return TurnResult.Unavailable("Déverrouille le téléphone et répète ta demande.")
        if (command == null) return TurnResult.Review(text, "Commande non reconnue. Corrige le texte.")
        if (command.quick) return TurnResult.Accepted(command)
        if (command is Command.Navigate) return TurnResult.Review(text, command.reviewMessage(), command)
        // Read on screen, never confirmed by voice: the user must see what would be sent.
        if (command is Command.Search) return TurnResult.Review(text, command.reviewMessage(), command)
        if (command !is Command.Dial) return TurnResult.Review(text, "Confirmer la demande", command)
        // Only a live, unlocked turn can skip the wake-word confirmation.
        if (samples == null && !lockedTurn && ListeningMode.read(context) == ListeningMode.DEMAND) {
            return TurnResult.Accepted(Command.Dial(command.name, demand = true))
        }
        val review = TurnResult.Review(text, "Appel à confirmer", command)
        if (!prefs.voiceEnabled("confirmation")) return review
        status("Je relis la commande…")
        val spoken = runCatching {
            LocalVoice(context).use { it.say(Dialogue.prompt(command), allowed) }
        }.getOrDefault(false)
        if (!allowed()) return TurnResult.Cancelled
        if (!spoken) return TurnResult.Review(text, "Voix française indisponible · Vérifie à l’écran")
        val response = runCatching {
            context.listenLocally(allowed, status, null, timeoutMs = 7000) {
                status("Oui, confirme, non ou annule ?")
                tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 200)
            }
        }.getOrNull()
        if (!allowed()) return TurnResult.Cancelled
        return command.confirmCall(text, response)
    }
}

internal fun Command.Dial.confirmCall(text: String, response: Dictation?): TurnResult {
    if (response == null) return TurnResult.Review(text, "Aucune réponse reconnue. Confirme à l’écran.")
    return when (Dialogue.decide(response.text, response.confidence)) {
        Answer.YES -> TurnResult.Accepted(this)
        Answer.NO -> TurnResult.Cancelled
        Answer.MANUAL -> TurnResult.Review(text, "Réponse incertaine. Confirme à l’écran.")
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
