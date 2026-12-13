package fr.tofpon.mentor

import org.junit.Assert.*
import org.junit.Test

class WakeCheckTest {
    @Test fun onlyOneBreathCommandsNeedReplay() {
        for (word in listOf("lola", "mentor", "athéna")) {
            assertEquals(WakeCheck.Input.LIVE, WakeCheck.input(word, word))
            assertEquals(WakeCheck.Input.REPLAY, WakeCheck.input("$word [unk]", word))
            assertEquals(WakeCheck.Input.IGNORE, WakeCheck.input("[unk] $word", word))
            assertEquals(WakeCheck.Input.IGNORE, WakeCheck.input("", word))
        }
    }

    @Test fun nameThenCommand() {
        assertEquals("minuteur de cinq minutes", WakeCheck.rest("Lola, minuteur de cinq minutes", "Lola"))
        assertEquals("alarme à 7h30", WakeCheck.rest("lola alarme à 7h30", "Lola"))
        assertEquals("allume la torche", WakeCheck.rest("Hé Lola, allume la torche", "Lola"))
        assertEquals("réveil à midi", WakeCheck.rest("Athéna : réveil à midi", "Athéna"))
        assertEquals("Cherche la météo", WakeCheck.rest("Mentor. Cherche la météo", "Mentor"))
    }

    @Test fun nameAlone() {
        assertEquals("", WakeCheck.rest("Lola", "Lola"))
        assertEquals("", WakeCheck.rest("Athéna !", "Athéna"))
        assertEquals("", WakeCheck.rest("OK Mentor", "Mentor"))
    }

    @Test fun formsHeardOnTheDesktop() {
        assertEquals("allume la cuisine", WakeCheck.rest("Menteur allume la cuisine", "Mentor"))
        assertEquals("minuteur de 2 minutes", WakeCheck.rest("téna minuteur de 2 minutes", "Athéna"))
        assertEquals("réveil à 6h", WakeCheck.rest("à téna réveil à 6h", "Athéna"))
        assertEquals("ouvre Horloge", WakeCheck.rest("Athena ouvre Horloge", "Athéna"))
    }

    // Phrases that Vosk's closed grammar took for the name on the desktop Mentor.
    @Test fun conversationAndTvAreRejected() {
        for ((text, name) in listOf(
            "maintenant on va manger" to "Mentor", "mon tort c'est de rien dire" to "Mentor",
            "monte le son de la télé" to "Mentor", "le mentor de mon fils" to "Mentor",
            "Athènes est une belle ville" to "Athéna", "la tienne a l'air bien" to "Athéna",
            "allô la maison" to "Lola", "le lot là-bas" to "Lola", "holà amigo" to "Lola",
            "" to "Lola", "hé" to "Lola"
        )) {
            assertNull("$text ($name)", WakeCheck.rest(text, name))
        }
    }
}
