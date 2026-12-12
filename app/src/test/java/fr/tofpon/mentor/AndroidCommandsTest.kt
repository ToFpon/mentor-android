package fr.tofpon.mentor

import org.junit.Assert.*
import org.junit.Test

class AndroidCommandsTest {
    @Test fun flashlight() {
        assertTrue((Commands.parse("allume la lampe torche") as Command.Torch).on)
        assertFalse((Commands.parse("éteins la torche") as Command.Torch).on)
        assertNull(Commands.parse("n’allume pas la lampe torche"))
    }

    @Test fun volumeRange() {
        for ((text, expected) in mapOf("50%" to 50, "zéro pour cent" to 0, "cent pour cent" to 100,
            "quatre vingt dix pour cent" to 90, "soixante et onze pour cent" to 71)) {
            assertEquals(expected, (Commands.parse("mets le volume à $text") as Command.Volume).percent)
        }
        assertNull(Commands.parse("volume à 101%"))
        assertNull(Commands.parse("volume à -1%"))
        assertNull(Commands.parse("volume à cinquante"))
    }

    @Test fun appOrTimer() {
        assertEquals("Horloge", (Commands.parse("ouvre Horloge") as Command.App).name)
        assertEquals("Firefox", (Commands.parse("lance Firefox") as Command.App).name)
        assertEquals(5, (Commands.parse("lance un minuteur de cinq minutes") as Command.Timer).minutes)
    }

    @Test fun contact() {
        assertEquals("Émilie", (Commands.parse("appelle Émilie") as Command.Dial).name)
        assertNull(Commands.parse("appelle"))
        assertNull(Commands.parse("ne rappelle pas Paul"))
    }

    @Test fun mapsAndWeather() {
        assertEquals("Saint-Malo", (Commands.parse("itinéraire vers Saint-Malo") as Command.Navigate).place)
        assertEquals("Paris", (Commands.parse("emmène moi à Paris") as Command.Navigate).place)
        assertEquals("demain à lyon", (Commands.parse("quel temps fera-t-il demain à Lyon ?") as Command.Weather).location)
        assertEquals("à nantes", (Commands.parse("météo à Nantes") as Command.Weather).location)
    }

    @Test fun audioWrapsAndClears() {
        val audio = RecentAudio(5)
        audio.append(shortArrayOf(1,2,3,4), 3)
        assertArrayEquals(shortArrayOf(1,2,3), audio.snapshot())
        audio.append(shortArrayOf(4,5,6,7), 4)
        assertArrayEquals(shortArrayOf(3,4,5,6,7), audio.snapshot())
        audio.clear()
        assertTrue(audio.snapshot().isEmpty())
        audio.append(shortArrayOf(8,9), 2)
        assertArrayEquals(shortArrayOf(8,9), audio.snapshot())
    }
}
