package fr.tofpon.mentor

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Answer { YES, NO, MANUAL }

object Dialogue {
    // Similar sounding alternatives help Vosk reject unrelated French speech.
    const val grammar = """["oui","non","annule","confirme","bruit","pluie","lui","huit","puis","nuit","[unk]"]"""

    fun decide(text: String, confidence: Double): Answer = when {
        text == "non" || text == "annule" -> Answer.NO
        confidence in 0.90..1.0 && text in setOf("oui", "confirme") -> Answer.YES
        else -> Answer.MANUAL
    }

    private fun time(t: LocalTime): String {
        val hours = if (t.hour == 1) "une heure" else "${t.hour} heures"
        return if (t.minute == 0) hours else "$hours ${t.minute}"
    }

    fun prompt(command: Command): String {
        val summary = when (command) {
            is Command.Torch, is Command.Volume, is Command.App, is Command.Dial,
            is Command.Navigate, is Command.Weather -> command.label
            is Command.Alarm -> "Alarme à ${time(command.time)}"
            is Command.Timer -> if (command.minutes == 1) "Minuteur d’une minute"
                else "Minuteur de ${command.minutes} minutes"
            is Command.Search -> "Rechercher sur Internet, ${command.query}"
            is Command.Meeting -> {
                val date = command.date.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRANCE))
                "Rendez-vous ${command.title}, le $date à ${time(command.time)}, pour une heure"
            }
        }
        return "$summary. Je confirme ?"
    }
}
