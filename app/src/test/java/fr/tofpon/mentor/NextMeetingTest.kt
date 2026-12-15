package fr.tofpon.mentor

import org.junit.Assert.*
import org.junit.Test

class NextMeetingTest {
    @Test fun lookupIsLocalAndUnlockedOnly() {
        for (text in listOf("Quelle est ma prochaine réunion ?", "Quel est mon prochain rendez-vous",
            "C’est quand mon prochain rendez vous ?", "Mon prochain RDV", "À quelle heure est ma prochaine réunion ?",
            "Dis-moi quand est mon prochain rendez-vous", "Tu peux me dire quel est mon prochain rendez-vous ?")) {
            val command = requireNotNull(Commands.parse(text))
            assertEquals(text, "Prochain rendez-vous", command.label)
            assertTrue(command.quick)
            assertFalse(command.lockSafe)
        }
    }

    @Test fun keepOtherIntents() {
        assertTrue(Commands.parse("Cherche mon prochain rendez-vous") is Command.Search)
        assertTrue(Commands.parse("Rendez-vous Paul demain à 14h") is Command.Meeting)
        assertTrue(Commands.parse("Quelle est ma prochaine réunion à Paris ?")?.quick == false)
        assertNull(Commands.parse("Quelle est ma prochaine réunion et appelle Paul"))
    }
}
