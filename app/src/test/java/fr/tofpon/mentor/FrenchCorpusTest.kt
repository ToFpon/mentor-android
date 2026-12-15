package fr.tofpon.mentor

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class FrenchCorpusTest {
    private val today = LocalDate.of(2026, 12, 15)
    private fun parse(text: String, hour: Int = 22) =
        Commands.parse(text.trimEnd('.', '!', '?').trim(), today, LocalTime.of(hour, 0))

    // Review the output diff. A changed interpretation can be a fix or a regression.
    @Test fun replay() {
        val lines = requireNotNull(javaClass.getResourceAsStream("/francais-parle.txt"))
            .bufferedReader().use { it.readLines() }
        val phrases = lines.filterNot { it.isBlank() || it.startsWith("#") }
        assertTrue("Corpus incomplet", phrases.size >= 646)
        assertEquals("Doublon", phrases.size, phrases.distinct().size)
        for (phrase in phrases) {
            val command = parse(phrase)
            val mode = when {
                command == null -> "aucun"
                command.quick -> "direct"
                else -> "confirmation"
            }
            println(listOf(phrase, command?.javaClass?.simpleName ?: "-", mode,
                command?.label.orEmpty()).joinToString("\t"))
        }
    }

    @Test fun preserveMeaning() {
        assertEquals("comment éteindre la torche",
            (parse("Cherche comment éteindre la torche") as Command.Search).query)
        assertEquals("le film Merci pour le chocolat",
            (parse("Recherche le film Merci pour le chocolat") as Command.Search).query)
        assertFalse((parse("Appelle Marie-Claire") as Command.Dial).quick)
        assertFalse((parse("Navigue vers 34 rue du Potager à Lalaland") as Command.Navigate).quick)
        assertTrue((parse("Navigue vers Nantes") as Command.Navigate).quick)
        assertNull(parse("N’allume pas la torche"))
        assertNull(parse("Réveil à 25 h"))
        assertNull(parse("Réveille-moi demain matin à 19 h"))
        assertNull(parse("Réveil demain à 7 h", 5))
        assertEquals(LocalTime.of(7, 0), (parse("Réveil demain à 7 h") as Command.Alarm).time)
    }
}
