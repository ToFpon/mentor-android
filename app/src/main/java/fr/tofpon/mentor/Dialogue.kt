package fr.tofpon.mentor

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Answer { YES, NO, MANUAL }

object Dialogue {
    fun decide(text: String, confidence: Double?): Answer {
        // The Pixel may punctuate a single word. Never accept a longer phrase by prefix.
        val word = text.trim().trimEnd('.', ',', '!', '?', '…').trimEnd().lowercase()
        return when {
            word == "non" || word == "annule" -> Answer.NO
            word in setOf("oui", "confirme") && (confidence == null || confidence.toFloat() in 0.90f..1f) -> Answer.YES
            else -> Answer.MANUAL
        }
    }

    private fun time(t: LocalTime): String {
        val hours = if (t.hour == 1) "une heure" else "${t.hour} heures"
        return if (t.minute == 0) hours else "$hours ${t.minute}"
    }

    fun clockRequest(command: Command): String = when (command) {
        is Command.Alarm -> "Réveil à ${time(command.time)} transmis à Horloge."
        is Command.Timer -> if (command.minutes == 1) "Minuteur d’une minute transmis à Horloge."
            else "Minuteur de ${command.minutes} minutes transmis à Horloge."
        else -> error("Commande hors Horloge")
    }

    fun prompt(command: Command): String {
        val summary = when (command) {
            is Command.Torch, is Command.Volume, is Command.Widget, is Command.App, is Command.Dial,
            is Command.CalendarRequest, is Command.Navigate, is Command.Weather -> command.label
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
