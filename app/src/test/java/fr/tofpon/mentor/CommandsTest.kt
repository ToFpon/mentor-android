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
