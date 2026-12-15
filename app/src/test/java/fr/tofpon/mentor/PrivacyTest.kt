package fr.tofpon.mentor

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class PrivacyTest {
    private fun parse(text: String) =
        Commands.parse(text.trimEnd('.', '!', '?').trim(), LocalDate.of(2026, 12, 15), LocalTime.of(22, 0))

    private fun heldBack(text: String) = (parse(text) as Command.Search).let { !it.quick && it.personal }

    @Test fun personalQuestionsWaitForTheUser() {
        for (text in listOf("Quel est mon solde bancaire ?", "Quel est mon mot de passe Wi-Fi ?",
            "Quand dois-je prendre mon traitement ?", "Quel est le numéro de Paul dans mes contacts ?",
            "Où habite ma sœur ?", "Quelle est mon adresse ?", "Où suis-je ?", "Qui m’a appelé hier ?",
            "Quelle est la date de naissance de ma fille ?", "Qu’est-ce que j’ai demain dans mon agenda ?",
            "Est-ce que tu peux ajouter mon rendez-vous médical demain à 14 h ?")) {
            assertTrue(text, heldBack(text))
        }
    }

    @Test fun questionsAboutThePhoneOrMentorStayLocal() {
        for (text in listOf("Quelle heure est-il ?", "Quel jour sommes-nous ?", "Quelle est la prochaine alarme ?",
            "Combien de temps reste-t-il au minuteur ?", "Quel est le volume actuel ?",
            "Combien il me reste de batterie ?", "Est-ce que tu m’entends ?", "Quelles commandes connais-tu ?",
            "Est-ce que tu peux appeler Julie ?", "Est-ce que tu peux mettre le volume à 20 % ?")) {
            assertTrue(text, heldBack(text))
        }
    }

    @Test fun publicQuestionsStillGoStraightToTheWeb() {
        for (text in listOf("Quelle est la date de naissance de Codex ?", "Qui a inventé le cinéma ?",
            "Est-ce que tu sais quand Codex est né ?", "Est-ce que tu peux me dire où est le Louvre ?",
            "Est-ce que par hasard tu saurais qui a inventé le cinéma ?", "Quel temps de cuisson pour un œuf mollet ?",
            "Cherche comment appeler Paul", "Cherche comment éteindre la torche",
            "Recherche l’application qui s’appelle Minuteur", "Recherche le film Merci pour le chocolat")) {
            assertTrue(text, parse(text)!!.quick)
        }
        assertEquals("une recette de crêpes", (parse("Cherche moi une recette de crêpes") as Command.Search).query)
    }

    @Test fun openersAreNotPersonalWords() {
        assertTrue(Privacy.mayLeave("Donne-moi la date de naissance de Codex"))
        assertTrue(Privacy.mayLeave("Dis-moi quand est né Codex"))
        assertTrue(Privacy.mayLeave("Rappelle-moi la date de naissance de Codex"))
        assertTrue(Privacy.mayLeave("J’aimerais savoir combien coûte un timbre"))
        assertTrue(Privacy.mayLeave("Peux-tu me chercher les horaires de la poste"))
        // Codex's trial strips « dis-moi »: the private word survives on both sides.
        assertFalse(Privacy.mayLeave("Dis-moi quelle est ma prochaine réunion"))
        assertFalse(Privacy.mayLeave("quelle est ma prochaine réunion"))
        assertFalse(Privacy.mayLeave("Donne-moi la date de mon prochain rendez-vous"))
        assertFalse(Privacy.mayLeave("Rappelle-moi mon rendez-vous"))
        assertFalse(Privacy.mayLeave("Tu peux ouvrir mes photos"))
    }

    @Test fun anExplicitSearchKeepsPhoneWordsButNotTheFirstPerson() {
        assertTrue(Privacy.mayLeave("l’expression mets un réveil à sept heures", explicit = true))
        assertFalse(Privacy.mayLeave("la prochaine alarme"))
        assertFalse(Privacy.mayLeave("mon adresse", explicit = true))
        assertFalse((parse("Cherche mon adresse") as Command.Search).quick)
    }

    @Test fun confirmationAppliesToTheExactQueryOnly() {
        val search = parse("Quel est mon prochain rendez-vous ?") as Command.Search
        assertEquals(Command.Search.Origin.IMPLIED, search.origin)
        val approved = search.confirmedByUser() as Command.Search
        assertTrue(approved.quick)
        assertEquals(search.query, approved.query)
        // A new request is analysed again: an earlier approval never carries over.
        assertFalse(parse("Quel est mon prochain rendez-vous ?")!!.quick)
    }

    @Test fun weatherOnlyForAPlaceOrAMoment() {
        assertEquals("brest", (parse("météo Brest") as Command.Weather).location)
        assertEquals("à saint-jean-de-luz", (parse("Météo à Saint-Jean-de-Luz") as Command.Weather).location)
        assertEquals("à brest", (parse("Quel temps il fait à Brest ?") as Command.Weather).location)
        assertEquals("demain à lyon", (parse("Quel temps fera-t-il demain à Lyon ?") as Command.Weather).location)
        assertEquals("", (parse("Quel temps fait-il ?") as Command.Weather).location)
        assertTrue(parse("Quel temps de cuisson pour un œuf mollet ?") is Command.Search)
        assertNull(parse("Météo pour Brest et appelle Paul"))
        // The mixed request is never a forecast: it becomes a personal question kept on the phone.
        assertTrue(heldBack("Quel temps fait-il et quels sont mes rendez-vous ?"))
    }

    @Test fun dictationWritesHyphensOrSpaces() {
        for (text in listOf("Est-ce que tu peux appeler Julie ?", "Est ce que tu peux appeler Julie ?",
            "Peux-tu appeler Julie ?", "Peux tu appeler Julie ?",
            "Quel est le prochain rendez-vous ?", "Quel est le prochain rendez vous ?",
            "Quelle heure est-il ?", "Quelle heure est il ?", "Quel jour sommes nous ?",
            "Quelle est notre adresse ?", "Où sommes-nous garés ?")) {
            // Nothing leaves on its own: either no command, or a search held for review.
            assertFalse(text, parse(text)?.quick ?: false)
        }
        for (text in listOf("Est ce que tu sais quand Codex est né ?", "Est ce que tu peux me dire où est le Louvre ?",
            "Quand a été construite Notre-Dame ?", "Quand a été construite Notre Dame ?")) {
            assertTrue(text, parse(text)!!.quick)
        }
    }

    @Test fun aSecondInstructionNeverLeavesOnItsOwn() {
        for (text in listOf("Quel temps fait-il à Brest et appelle Paul ?", "Météo à Brest, appelle Paul",
            "Météo à Brest et appelle Paul", "Quel temps fera-t-il demain, puis ouvre mon agenda",
            "Quand est né Mozart et appelle Paul", "Quel temps fait-il à Brest ? Appelle Paul",
            "Quel temps fait-il à Brest et après appelle Paul", "Quel temps fait-il à Brest. Ouvre Maps",
            "Qui a inventé le cinéma ? Appelle Paul")) {
            assertNull(text, parse(text))
        }
        assertEquals("à paris, france", (parse("Météo à Paris, France") as Command.Weather).location)
        assertTrue(parse("Quel temps de cuisson pour un œuf mollet ?")!!.quick)
    }
}
