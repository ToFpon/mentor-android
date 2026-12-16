package fr.tofpon.mentor

import fr.tofpon.mentor.Command.Schedule
import fr.tofpon.mentor.Command.Schedule.Kind.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ScheduleTest {
    private val today = LocalDate.of(2028, 1, 10)
    private fun parse(text: String) = Commands.parse(text, today, LocalTime.NOON) as Schedule

    @Test fun naturalQuestionsStayLocal() {
        for (text in listOf("Qu’est-ce que j’ai aujourd’hui ?", "J'ai quoi aujourd'hui ?",
            "Mon agenda d’aujourd’hui", "Qu'ai-je au programme aujourd'hui ?")) {
            val command = parse(text)
            assertFalse(command.lockSafe)
            assertEquals(DAY, command.kind)
            assertEquals(today, command.day)
        }
        assertEquals(today.plusDays(1), parse("Qu'est-ce que j'ai demain ?").day)
        assertEquals(EVENT, parse("Quel est mon prochain événement ?").kind)
        assertEquals(BIRTHDAY, parse("Quel est le prochain anniversaire ?").kind)
        assertSame(Command.NextMeeting, Commands.parse("Mon prochain rendez-vous"))
        assertTrue(Commands.parse("Cherche le prochain anniversaire") is Command.Search)
    }

    @Test fun edits() {
        val delete = parse("Supprime mon rendez-vous dentiste de demain")
        assertFalse(delete.lockSafe)
        assertEquals(DELETE, delete.kind)
        assertEquals("dentiste", delete.title)
        assertEquals(today.plusDays(1), delete.day)
        val precise = parse("Supprime mon rendez-vous dentiste du 14 janvier à 15h")
        assertEquals(today.withDayOfMonth(14), precise.day)
        assertEquals(LocalTime.of(15, 0), precise.sourceTime)
        assertEquals("dentiste", precise.title)
        assertTrue(parse("Annule mon prochain rendez-vous").first)
        val move = parse("Déplace mon rendez-vous dentiste au 14 janvier à 15 h")
        assertEquals("dentiste", move.title)
        assertEquals(today.withDayOfMonth(14), move.destination)
        assertEquals(LocalTime.of(15, 0), move.at)
        assertEquals(30, parse("Décaler mon rendez-vous dentiste de demain d’une demi-heure").shiftMinutes)
        assertEquals(30, parse("Décale mon rendez-vous dentiste de trente minutes").shiftMinutes)
        assertEquals(-60, parse("Avance mon prochain rendez-vous d’une heure").shiftMinutes)
        assertEquals(LocalTime.of(16, 0), parse("Décale le rendez-vous dentiste à 16h").at)
        assertNull(Commands.parse("Supprime mon rendez-vous et appelle Paul"))
        assertNull(Commands.parse("Déplace mon rendez-vous à 25h"))
    }

    @Test fun pastAndAmbiguousTimesAreRefused() {
        val now = ZonedDateTime.parse("2028-03-26T00:30:00+01:00[Europe/Paris]")
        val item = CalendarItem(1, "Paul", now.plusHours(4), now.plusHours(5), false, "Agenda", 1)
        assertNull(item.plan(parse("Décale mon RDV à 2h30"), now))
        assertNull(item.plan(parse("Avance mon RDV de cinq heures"), now))
        assertNull(item.copy(allDay = true).plan(parse("Supprime mon RDV"), now))
        assertEquals(now.plusHours(5), item.plan(parse("Décale mon RDV d’une heure"), now)?.newStart)
    }
}
