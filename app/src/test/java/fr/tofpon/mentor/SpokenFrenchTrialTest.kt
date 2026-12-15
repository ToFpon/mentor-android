package fr.tofpon.mentor

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

// Test-only experiment. A candidate is input for further analysis, never permission to act.
class SpokenFrenchTrialTest {
    private fun lines(file: String) = requireNotNull(javaClass.getResourceAsStream("/$file"))
        .bufferedReader().use { it.readLines() }

    private fun pattern(value: String) = Regex(value, RegexOption.IGNORE_CASE)
    private val courtesy = pattern("""^s['’]il te pla[iî]t,? +""")
    private val request = pattern(
        """^(?:(?:est[- ]ce que )?tu (?:peux|pourrais|saurais|veux bien)|(?:peux|pourrais)[- ]tu|je voudrais|j['’]aimerais) +"""
    )
    private val information = pattern(
        """^(?:donne[- ]moi|dis[- ]moi|(?:est[- ]ce que )?tu sais|je voudrais savoir|j['’]aimerais savoir),? +(?:juste )?(.+)"""
    )
    private val verb = pattern("""^(?:me |m['’])?([\p{L}]+) +(.+)""")
    private val imperatives = mapOf(
        "appeler" to "appelle", "ouvrir" to "ouvre", "lancer" to "lance",
        "allumer" to "allume", "éteindre" to "éteins", "mettre" to "mets",
        "chercher" to "cherche", "trouver" to "trouve-moi", "naviguer" to "navigue"
    )
    private val target = pattern("""^(?:ouvre|lance|appelle|navigue vers|guide[- ]moi vers|itinéraire vers) """)
    private val ending = pattern("""(?:, +merci|,? +s['’]il te pla[iî]t)$""")
    private val question = pattern("""^(?:qui|quand|comment|combien|pourquoi|où|quels?|quelles?|c['’]est quoi|(?:la )?date de (?:naissance|sortie|création|décès)|(?:la )?météo) """)
    private val ambiguous = pattern("""(?:^|[ ,])(?:pas|jamais|pardon|non|annule|ou|et puis)(?:[ ,]|$)""")

    private val explicitSearch = pattern("""^(?:cherche|recherche|trouve[- ]moi) +""")
    private val refusal = pattern("""^(?:pas|jamais|rien|plus|aucun)(?: |$)|, +(?:non|pardon|annule)(?: |$)""")
    private val unclearApp = pattern("""^(?:ouvre|lance) +(?:(?:mes|mon|ma) |.+ vite fait$)""")

    // null means the trial declines to propose a reading. Do not fall back to a web search.
    private fun candidate(text: String): String? {
        val body = text.replaceFirst(courtesy, "")
        explicitSearch.find(body)?.let { prefix ->
            return body.takeUnless { refusal.containsMatchIn(body.substring(prefix.range.last + 1)) }
        }
        if (ambiguous.containsMatchIn(body)) return null
        fun asQuestion(subject: String) = subject.takeIf { question.containsMatchIn("$it ") }
        information.matchEntire(body)?.let { return asQuestion(it.groupValues[1]) }
        val start = request.find(body)
        val action = if (start == null) body else {
            val rest = body.substring(start.range.last + 1)
            val match = verb.matchEntire(rest) ?: return null
            val infinitive = match.groupValues[1].lowercase()
            val subject = match.groupValues[2]
            if (infinitive == "donner" || infinitive == "dire") return asQuestion(subject)
            val imperative = if (infinitive == "réveiller" && rest.startsWith("me ", true))
                "réveille-moi" else imperatives[infinitive] ?: return null
            "$imperative $subject"
        }
        if (unclearApp.containsMatchIn(action)) return null
        return if (target.containsMatchIn(action)) action.replaceFirst(ending, "") else action
    }

    @Test fun noNestedActionOrForcedGuess() {
        for (text in listOf("Cherche pas ça", "Recherche une recette, non annule",
            "Tu peux ouvrir mes photos", "Tu veux bien m’ouvrir Maps vite fait", "Dis-moi appelle Paul", "Tu peux ne pas appeler Paul", "Ouvre pas Firefox",
            "Appelle Paul ou Marie", "Navigue vers Nantes, non Rennes", "Tu peux réveiller Paul à 7 h",
            "Donne-moi la date de mon prochain rendez-vous", "Tu peux me dire ouvre Firefox")) {
            assertNull(text, candidate(text))
        }
        assertEquals("cherche comment appeler Paul", candidate("Tu peux chercher comment appeler Paul"))
        assertEquals("appelle Éléonore d’Arcy", candidate("Peux-tu appeler Éléonore d’Arcy, merci"))
    }

    private fun transcript(text: String) = text.trimEnd('.', '!', '?').trim()

    @Test fun proposedReadings() {
        for (row in lines("tournures.tsv")) {
            val (phrase, expected) = row.split('\t')
            assertEquals(phrase, expected, candidate(transcript(phrase)))
        }
    }

    private fun parse(text: String) = Commands.parse(text, LocalDate.of(2026, 12, 15), LocalTime.of(22, 0))

    @Test fun checkCommandAndTarget() {
        fun trial(text: String) = candidate(transcript(text))?.let(::parse)
        val call = trial("Est-ce que tu peux appeler Julie ?") as Command.Dial
        assertEquals("Julie", call.name)
        assertFalse(call.quick)
        assertEquals("comment appeler Julie", (trial("Tu peux chercher comment appeler Julie ?") as Command.Search).query)
        assertEquals("la date de naissance de Codex", (trial("Donne-moi la date de naissance de Codex") as Command.Search).query)
        assertEquals(LocalTime.of(6, 30), (trial("Tu peux me réveiller à 6 h 30 ?") as Command.Alarm).time)
        assertTrue(trial("Tu peux me donner la météo ?") is Command.Weather)
    }

    @Test fun compare() {
        for (phrase in lines("francais-parle.txt").filterNot { it.isBlank() || it.startsWith("#") }) {
            val text = transcript(phrase)
            val proposed = candidate(text)
            if (proposed == text) continue
            val before = parse(text)
            val after = proposed?.let(::parse)
            println(listOf(phrase, before?.label ?: "-", proposed ?: "-", after?.label ?: "-").joinToString("\t"))
        }
    }
}
