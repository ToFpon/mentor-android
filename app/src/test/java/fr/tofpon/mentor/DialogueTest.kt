package fr.tofpon.mentor

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class DialogueTest {
    @Test fun dictatedCallAnswers() {
        for (word in listOf("Confirmer.", "Confirmé !", "Je confirme", "Oui, je confirme.")) {
            assertEquals(word, Answer.YES, Dialogue.decide(word, null))
        }
    }

    @Test fun explicitAgreement() {
        assertEquals(Answer.YES, Dialogue.decide("Oui, ", .95))
        assertEquals(Answer.NO, Dialogue.decide("Non…", null))
        assertEquals(Answer.MANUAL, Dialogue.decide("Oui, non.", 1.0))
        for (word in listOf("oui", "confirme")) {
            assertEquals(Answer.YES, Dialogue.decide(word, .96))
            assertEquals(Answer.YES, Dialogue.decide(word, .89))
            assertEquals(Answer.MANUAL, Dialogue.decide(word, Double.NaN))
        }
    }

    @Test fun absentScoreStillRequiresExplicitAnswer() {
        assertEquals(Answer.YES, Dialogue.decide("oui", null))
        assertEquals(Answer.MANUAL, Dialogue.decide("", null))
        assertEquals(Answer.MANUAL, Dialogue.decide("oui non", null))
        assertEquals(Answer.NO, Dialogue.decide("annule", null))
    }

    @Test fun refusalCancels() {
        for (word in listOf("non", "annule", "annuler")) assertEquals(Answer.NO, Dialogue.decide(word, .8))
    }

    @Test fun noAccidentalAgreement() {
        for (input in listOf("", "oui non", "oui [unk]", "bruit", "huit", "pluie", "peut-être", "oui mais non", "ne pas confirmer", "je confirme pas")) {
            assertEquals(Answer.MANUAL, Dialogue.decide(input, 1.0))
        }
    }

    @Test fun spokenTimes() {
        assertEquals("Alarme à 7 heures 30. Je confirme ?",
            Dialogue.prompt(Commands.parse("alarme à 7h30")!!))
        assertEquals("Minuteur d’une minute. Je confirme ?", Dialogue.prompt(Command.Timer(1)))
        assertEquals("Rechercher sur Internet, thé vert. Je confirme ?", Dialogue.prompt(Command.Search("thé vert")))
    }

    @Test fun readBackExactAppointment() {
        val command = Commands.parse("rendez vous dentiste demain à 14h", LocalDate.of(2026,12,31))!!
        assertEquals("Rendez-vous dentiste, le vendredi 1 janvier 2027 à 14 heures, pour une heure. Je confirme ?",
            Dialogue.prompt(command))
    }

    @Test fun clockFeedback() {
        assertEquals("Je programme ton réveil pour minuit.", Dialogue.clockRequest(Command.Alarm(java.time.LocalTime.MIDNIGHT)))
        assertEquals("Je programme ton réveil pour midi.", Dialogue.clockRequest(Command.Alarm(java.time.LocalTime.NOON)))
        assertEquals("Je lance un minuteur pour une minute.", Dialogue.clockRequest(Command.Timer(1)))
        assertEquals("Je lance un minuteur pour une heure.", Dialogue.clockRequest(Command.Timer(60)))
        assertEquals("Je lance un minuteur pour une heure et 30 minutes.", Dialogue.clockRequest(Command.Timer(90)))
    }

    @Test fun spokenMeetingResults() {
        val today = LocalDate.of(2026, 8, 10)
        val meeting = Commands.parse("rendez-vous dentiste le 15 août à 15h", today) as Command.Meeting
        assertEquals("Rendez-vous dentiste programmé pour le 15 août à 15 heures.", Dialogue.savedMeeting(meeting, today))
        val start = meeting.date.atTime(meeting.time).atZone(java.time.ZoneId.of("Europe/Paris"))
        val item = CalendarItem(1, meeting.title, start, start.plusHours(1), false, "Privé", 2)
        val next = LocalDate.of(2027, 1, 1).atTime(9, 30).atZone(start.zone)
        assertEquals("Rendez-vous dentiste déplacé au premier janvier 2027 à 9 heures 30.",
            Dialogue.changedMeeting(CalendarChange(item, next), today))
        assertEquals("Rendez-vous dentiste supprimé.", Dialogue.changedMeeting(CalendarChange(item, null), today))
    }
}
