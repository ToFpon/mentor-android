package fr.tofpon.mentor

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CommandsTest {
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
            "alarme à 7h demain", "cherche", "rendez-vous demain", "").forEach { assertNull(it, Commands.parse(it)) }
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
}
