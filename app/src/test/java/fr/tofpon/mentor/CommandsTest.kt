package fr.tofpon.mentor

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CommandsTest {
    @Test fun eighteenInWordsIsAnHour() {
        val today = LocalDate.of(2026, 12, 15)
        for ((text, at) in listOf("Réveil à dix-huit heures" to LocalTime.of(18, 0),
            "Mets un réveil à dix-huit heures trente-huit" to LocalTime.of(18, 38), "Réveil à 18h05" to LocalTime.of(18, 5)))
            assertEquals(text, at, (Commands.parse(text) as Command.Alarm).time)
        assertEquals(LocalTime.of(18, 0), (Commands.parse("Rendez-vous dentiste demain à dix-huit heures", today) as Command.Meeting).time)
        assertEquals(LocalTime.of(18, 0), (Commands.parse("Décale mon rendez-vous dentiste à dix-huit heures", today) as Command.Schedule).at)
        assertEquals(1080, (Commands.parse("Minuteur de dix-huit heures") as Command.Timer).minutes)
    }

    @Test fun appointmentTodayMustStillBeAhead() {
        val today = LocalDate.of(2026, 12, 15)
        val now = LocalTime.of(15, 0)
        assertNull(Commands.parse("Rendez-vous dentiste aujourd'hui à 8 heures", today, now))
        assertNull(Commands.parse("Rendez-vous dentiste aujourd'hui 15 h", today, now))
        assertEquals(today, (Commands.parse("Rendez-vous dentiste aujourd'hui à 16 h", today, now) as Command.Meeting).date)
        // 02:30 does not exist on the night the clocks change (France).
        if (java.time.ZoneId.systemDefault().id == "Europe/Paris")
            assertNull(Commands.parse("Rendez-vous train demain à 2 h 30", LocalDate.of(2027, 3, 27), now))
    }

    @Test fun meetingWithOrWithoutPreposition() {
        val today = LocalDate.of(2026, 12, 31)
        for (text in listOf("rendez-vous dentiste demain à 14h", "rendez-vous dentiste demain  14h",
            "rendez vous dentiste demain 14 h", "rendez-vous dentiste demain quatorze heures")) {
            val meeting = Commands.parse(text, today) as? Command.Meeting
            assertNotNull(text, meeting)
            assertEquals("dentiste", meeting!!.title)
            assertEquals(LocalDate.of(2027, 1, 1), meeting.date)
            assertEquals(LocalTime.of(14, 0), meeting.time)
        }
        val titled = Commands.parse("Rendez-vous Préparer demain ensemble aujourd'hui à 15h", today, LocalTime.of(9, 0)) as Command.Meeting
        assertEquals("Préparer demain ensemble", titled.title)
        val visit = Commands.parse("Ajoute un rendez-vous Dr Martin aujourd’hui 14 h 30", today, LocalTime.of(9, 0)) as Command.Meeting
        assertEquals("Dr Martin", visit.title)
        assertEquals(today, visit.date)
        assertEquals(LocalTime.of(14, 30), visit.time)
        for (suffix in listOf("", "25h", "14h60", "14h et appelle Paul")) {
            assertNull(Commands.parse("rendez-vous dentiste demain $suffix", today))
        }
    }

    @Test fun calendarDatesInFrench() {
        val today = LocalDate.of(2026, 12, 16)
        for (text in listOf("rendez vous dentiste le 14 janvier à 15h",
            "Rendez-vous dentiste le 14 janvier 15 h.", "rendez-vous dentiste 14 janvier à 15:00",
            "crée un rendez-vous dentiste le quatorze janvier à quinze heures",
            "ajoute un rendez-vous dentiste le 14 janvier 2027, à trois heures de l’après-midi")) {
            val result = Commands.parse(text, today) as? Command.Meeting
            assertNotNull(text, result)
            assertEquals("dentiste", result!!.title)
            assertEquals(LocalDate.of(2027, 1, 14), result.date)
            assertEquals(LocalTime.of(15, 0), result.time)
            assertTrue(result.quick)
        }
    }

    @Test fun calendarDateBoundaries() {
        val today = LocalDate.of(2027, 1, 14)
        fun visit(date: String) = Commands.parse("Rendez-vous Dr Martin $date", today, LocalTime.NOON) as Command.Meeting
        assertEquals(today, visit("le 14 janvier à 15 h").date)
        assertEquals(LocalDate.of(2027, 2, 1), visit("le 1er février à midi").date)
        assertEquals(LocalDate.of(2027, 8, 21), visit("le vingt et un août à 8h30").date)
        assertEquals(LocalDate.of(2028, 2, 29), visit("le 29 février à midi").date)
        assertEquals(LocalDate.of(2028, 1, 13), visit("le 13 janvier 10h").date)
        val doctor = Commands.parse("Rendez-vous chez le médecin, le premier mars à midi", today) as Command.Meeting
        assertEquals("chez le médecin", doctor.title)
        assertEquals(LocalDate.of(2027, 3, 1), doctor.date)
        val later = visit("le premier décembre 2029 à 9 h 15")
        assertEquals("Dr Martin", later.title)
        assertEquals(LocalDate.of(2029, 12, 1), later.date)
        assertEquals(LocalTime.of(9, 15), later.time)
    }

    @Test fun rejectUnclearOrPastCalendarDates() {
        for (date in listOf("le 31 avril à 14h", "le 29 février 2027 à midi", "le 14 janvier 2026 à 15h",
            "le 14 janvier à 9h", "le 14 janvier", "le 14 janvier à 25h", "le 14 janvier à 14h et appelle Paul",
            "demain le 14 janvier à 15h", "le 14 janvier demain à 15h", "le 3 mars ou le 4 avril à 14h")) {
            assertNull(date, Commands.parse("rendez-vous dentiste $date", LocalDate.of(2027, 1, 14), LocalTime.NOON))
        }
        assertNull(Commands.parse("rendez-vous le 14 janvier à 15h"))
    }

    @Test fun alarm() {
        for (text in listOf("mets une alarme à sept heures et demie", "alarme à 7h30", "réveille-moi à 07:30")) {
            assertEquals(LocalTime.of(7, 30), (Commands.parse(text) as Command.Alarm).time)
        }
    }

    @Test fun reveilAlias() {
        for ((text, expected) in mapOf(
            "réveil à sept heures trente" to "07:30",
            "réveille à six heures quinze" to "06:15",
            "Réveil à 7h05" to "07:05",
            "réveil à une heure" to "01:00",
            "réveil à vingt et une heures vingt cinq" to "21:25"
        )) {
            assertEquals(text, LocalTime.parse(expected), (Commands.parse(text) as Command.Alarm).time)
        }
    }

    @Test fun invalidReveil() {
        for (text in listOf("réveil à", "réveil à 24h", "réveil à 7h60", "annule le réveil à 7h")) {
            assertNull(text, Commands.parse(text))
        }
    }

    @Test fun timer() {
        assertEquals(25, (Commands.parse("lance un minuteur de vingt cinq minutes") as Command.Timer).minutes)
    }

    @Test fun meeting() {
        val result = Commands.parse("rendez vous chez Paul demain à quatorze heures", LocalDate.of(2026,12,31)) as Command.Meeting
        assertEquals(LocalDate.of(2027,1,1), result.date)
        assertEquals("chez Paul", result.title)
        assertEquals(LocalTime.of(14,0), result.time)
    }

    @Test fun search() {
        assertEquals("été & thé", (Commands.parse("Cherche été & thé") as Command.Search).query)
    }

    @Test fun rejectAmbiguous() {
        listOf("ne mets pas une alarme à 7h", "alarme à 25h", "alarme à 7h60", "minuteur de zéro minute",
            "cherche", "rendez-vous demain", "").forEach { assertNull(it, Commands.parse(it)) }
    }

    @Test fun noonAndMidnight() {
        for ((text, expected) in mapOf(
            "réveil à midi" to "12:00", "alarme à minuit" to "00:00",
            "réveille-moi à midi et demie" to "12:30", "réveil à midi trente" to "12:30",
            "réveil à minuit quinze" to "00:15"
        )) {
            assertEquals(text, LocalTime.parse(expected), (Commands.parse(text) as Command.Alarm).time)
        }
        val meeting = Commands.parse("rendez-vous dentiste demain à midi", LocalDate.of(2026, 12, 13)) as Command.Meeting
        assertEquals(LocalTime.NOON, meeting.time)
    }

    @Test fun timerInHours() {
        for ((text, minutes) in mapOf(
            "minuteur d'une heure" to 60, "minuteur d’une heure et demie" to 90,
            "minuteur de deux heures" to 120, "mets un minuteur de 1 h 30" to 90,
            "minuteur d'une demi-heure" to 30, "minuteur d'un quart d'heure" to 15,
            "timer de 1h15" to 75, "minuteur de 90 minutes" to 90, "Minuteur de 5 minutes." to 5,
            "minuteur d'une heure trente minutes" to 90, "minuteur de 1 h 30 min" to 90,
            "minuteur de deux heures cinq minutes" to 125
        )) {
            assertEquals(text, minutes, (Commands.parse(text) as Command.Timer).minutes)
        }
        for (text in listOf("minuteur de vingt-cinq heures", "minuteur d'une heure 75", "minuteur de rien")) {
            assertNull(text, Commands.parse(text))
        }
    }

    @Test fun launchSearchIsNotAnApp() {
        for ((text, query) in mapOf(
            "lance une recherche sur les crêpes bretonnes" to "les crêpes bretonnes",
            "fais une recherche de Saint-Malo" to "Saint-Malo",
            "lance une recherche recette" to "recette"
        )) {
            assertEquals(text, query, (Commands.parse(text) as Command.Search).query)
        }
        assertEquals("Firefox", (Commands.parse("lance Firefox") as Command.App).name)
    }

    @Test fun soundIsVolume() {
        assertEquals(50, (Commands.parse("mets le son à 50 %") as Command.Volume).percent)
        assertEquals(30, (Commands.parse("son à trente pour cent") as Command.Volume).percent)
    }

    @Test fun alarmWithFor() {
        for (text in listOf("mets une alarme pour sept heures", "réveil pour 7h", "alarme pour 07:00")) {
            assertEquals(text, LocalTime.of(7, 0), (Commands.parse(text) as Command.Alarm).time)
        }
    }

    @Test fun partOfDay() {
        for ((text, expected) in mapOf(
            "réveil à sept heures du soir" to "19:00", "alarme à trois heures de l'après-midi" to "15:00",
            "réveille-moi à six heures du matin" to "06:00", "alarme à 2h30 de l’après-midi" to "14:30",
            "alarme à neuf heures et demie du soir" to "21:30"
        )) {
            assertEquals(text, LocalTime.parse(expected), (Commands.parse(text) as Command.Alarm).time)
        }
        for (text in listOf("alarme à quinze heures du matin", "réveil à midi du soir", "réveil à minuit du matin")) {
            assertNull(text, Commands.parse(text))
        }
        val meeting = Commands.parse("rendez-vous dentiste demain à trois heures de l'après-midi",
            LocalDate.of(2026, 12, 13)) as Command.Meeting
        assertEquals(LocalTime.of(15, 0), meeting.time)
    }

    // Horloge sets the next occurrence: "demain" only when that occurrence really is tomorrow.
    @Test fun alarmTomorrow() {
        val evening = LocalTime.of(22, 0)
        for ((text, expected) in mapOf(
            "réveille-moi demain à sept heures" to "07:00", "réveil demain à 6h30" to "06:30",
            "alarme à 7h demain" to "07:00", "mets une alarme pour demain 7 h 15" to "07:15",
            "réveil demain matin à six heures" to "06:00", "alarme à sept heures demain matin" to "07:00",
            "alarme demain soir à neuf heures" to "21:00"
        )) {
            assertEquals(text, LocalTime.parse(expected), (Commands.parse(text, now = evening) as Command.Alarm).time)
        }
        // At 5 a.m., the next 7:00 is today: refused rather than ringing a day early.
        assertNull(Commands.parse("réveille-moi demain à sept heures", now = LocalTime.of(5, 0)))
        assertNull(Commands.parse("alarme à 7h demain", now = LocalTime.of(5, 0)))
        // 21 h stays 21 h; at 22 h the next 21 h is tomorrow.
        assertEquals(LocalTime.of(21, 0), (Commands.parse("alarme demain soir à 21 heures", now = evening) as Command.Alarm).time)
    }

    @Test fun timerWithForAndIn() {
        for ((text, minutes) in mapOf(
            "mets un minuteur pour dix minutes" to 10, "minuteur dans cinq minutes" to 5,
            "timer pour une demi-heure" to 30
        )) {
            assertEquals(text, minutes, (Commands.parse(text) as Command.Timer).minutes)
        }
    }

    // Codex review of PR #2, at a fixed 22:00: a contradiction must be refused, not run 12 h off.
    @Test fun contradictoryPartsOfDay() {
        val evening = LocalTime.of(22, 0)
        for (text in listOf("réveille-moi demain matin à 19 h", "alarme demain soir à 7 h du matin",
            "réveil à sept heures du matin du soir", "réveil demain à 23 h",
            "réveil demain matin à quinze heures", "alarme demain soir à midi",
            "alarme demain soir à 3 h de l'après-midi")) {
            assertNull(text, Commands.parse(text, now = evening))
        }
        for ((text, expected) in mapOf("réveil demain soir à neuf heures" to "21:00",
            "réveil à sept heures demain matin" to "07:00", "alarme demain matin à six heures du matin" to "06:00")) {
            assertEquals(text, LocalTime.parse(expected), (Commands.parse(text, now = evening) as Command.Alarm).time)
        }
    }

    @Test fun repeatedEveningStillRequiresAnEveningHour() {
        val now = LocalTime.of(23, 30)
        for (hour in 1..11) {
            val text = "réveil demain soir à $hour h du soir"
            val expected = Commands.parse("réveil demain soir à $hour h", now = now)
            val actual = Commands.parse(text, now = now)
            if (hour < 5) assertNull(text, actual)
            else assertEquals(text, LocalTime.of(hour + 12, 0), (actual as Command.Alarm).time)
            assertEquals(text, expected?.label, actual?.label)
        }
    }
}
