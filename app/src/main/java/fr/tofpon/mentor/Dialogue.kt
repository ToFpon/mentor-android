package fr.tofpon.mentor

import java.time.LocalDate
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
        val hours = when (t.hour) {
            0 -> "minuit"
            1 -> "une heure"
            12 -> "midi"
            else -> "${t.hour} heures"
        }
        return when (t.minute) {
            0 -> hours
            1 -> "$hours une"
            else -> "$hours ${t.minute}"
        }
    }

    private fun duration(total: Int): String {
        val hours = when (val h = total / 60) {
            0 -> null
            1 -> "une heure"
            else -> "$h heures"
        }
        val minutes = when (val m = total % 60) {
            0 -> null
            1 -> "une minute"
            else -> "$m minutes"
        }
        return listOfNotNull(hours, minutes).joinToString(" et ")
    }

    // Android accepts the request but does not report whether the alarm was saved.
    fun clockRequest(command: Command): String = when (command) {
        is Command.Alarm -> "Je programme ton réveil pour ${time(command.time)}."
        is Command.Timer -> "Je lance un minuteur pour ${duration(command.minutes)}."
        else -> error("Commande hors Horloge")
    }

    private fun appointmentTime(date: LocalDate, at: LocalTime, today: LocalDate): String {
        val day = if (date.dayOfMonth == 1) "premier" else date.dayOfMonth.toString()
        val month = date.format(DateTimeFormatter.ofPattern("MMMM", Locale.FRANCE))
        val year = if (date.year == today.year) "" else " ${date.year}"
        return "$day $month$year à ${time(at)}"
    }

    internal fun savedMeeting(meeting: Command.Meeting, today: LocalDate = LocalDate.now()): String =
        "Rendez-vous ${meeting.title} programmé pour le ${appointmentTime(meeting.date, meeting.time, today)}."

    internal fun changedMeeting(change: CalendarChange, today: LocalDate = LocalDate.now()): String {
        val start = change.newStart ?: return "Rendez-vous ${change.item.name} supprimé."
        return "Rendez-vous ${change.item.name} déplacé au " +
            appointmentTime(start.toLocalDate(), start.toLocalTime(), today) + "."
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
