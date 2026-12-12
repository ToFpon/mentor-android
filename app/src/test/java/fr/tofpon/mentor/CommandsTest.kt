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
}
