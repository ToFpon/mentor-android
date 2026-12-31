package fr.tofpon.mentor

import android.content.Intent
import android.content.pm.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.*

/** Usual wordings of the same requests, and the close ones that must not become an action. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EverydayFrenchTest {
    // A Thursday, 15:00.
    private val today = LocalDate.of(2026, 12, 31)
    private fun parse(text: String) = Commands.parse(text, today, LocalTime.of(15, 0))

    @Test fun alarms() {
        for ((text, at) in listOf(
            "Mets-moi un réveil à 7 heures" to LocalTime.of(7, 0),
            "Lance une alarme à 7 h" to LocalTime.of(7, 0),
            "Programme un réveil à 7 heures" to LocalTime.of(7, 0),
            "Règle une alarme pour 7 h 15" to LocalTime.of(7, 15),
            "Réveille-moi à huit heures moins le quart" to LocalTime.of(7, 45),
            "Réveille-moi à sept heures moins dix du soir" to LocalTime.of(18, 50),
            "Réveil à minuit moins cinq" to LocalTime.of(23, 55),
            "Réveil à midi moins le quart" to LocalTime.of(11, 45),
            "Réveille-moi demain à huit heures moins vingt" to LocalTime.of(7, 40),
            "S’il te plaît, réveil à 7 h" to LocalTime.of(7, 0)
        )) assertEquals(text, at, (parse(text) as? Command.Alarm)?.time)
        // 0:50 or 12:50? Eleven in the evening?
        // Whatever the wording, the evening is the evening and the morning the morning.
        for (hour in 1..24) for (less in listOf(5, 10, 15, 20, 25)) for (ask in listOf(
            "Réveil à $hour h moins $less du soir", "Réveille-moi demain soir à $hour h moins $less",
            "Réveil à $hour h moins $less du matin", "Réveille-moi demain matin à $hour h moins $less")) {
            val at = (Commands.parse(ask, today, LocalTime.of(23, 59)) as? Command.Alarm)?.time ?: continue
            val said = LocalTime.of(hour % 24, 0).minusMinutes(less.toLong())
            assertEquals(ask, if ("soir" in ask && hour < 12) said.plusHours(12) else said, at)
            assertTrue(ask, if ("soir" in ask) at.hour >= 13 else at.hour < 12)
        }
        for (text in listOf("Réveil à une heure moins dix", "Réveil à midi moins le quart du soir", "Réveil à 8 h moins 45", "Réveil à 8 h moins"))
            assertNull(text, parse(text))
        // 23:50: the next 23:45 is tomorrow, but noon is no evening.
        fun late(text: String) = (Commands.parse(text, today, LocalTime.of(23, 50)) as? Command.Alarm)?.time
        assertNull(late("Réveille-moi demain soir à midi moins le quart"))
        assertNull(late("Réveille-moi à midi moins le quart demain soir"))
        for (noon in listOf("12 h", "12h", "douze heures", "midi")) for (part in listOf("du soir", "de l'après-midi")) {
            assertNull(noon, late("Réveille-moi demain soir à $noon moins le quart"))
            assertNull(noon, late("Réveil à $noon moins le quart $part"))
        }
        assertEquals(LocalTime.of(23, 45), late("Réveil à 11 h 45 du soir"))
        assertNull(late("Réveille-moi demain matin à minuit moins le quart"))
        assertEquals(LocalTime.of(11, 45), late("Réveille-moi demain matin à midi moins le quart"))
        assertEquals(LocalTime.of(23, 45), late("Réveille-moi demain soir à minuit moins le quart"))
        assertTrue(parse("Lance Réveil") is Command.App)
    }

    @Test fun delays() {
        assertEquals(20, (parse("Réveille-moi dans vingt minutes") as Command.Timer).minutes)
        assertEquals(90, (parse("Mets une alarme dans une heure et demie") as Command.Timer).minutes)
        assertEquals(10, (parse("Mets-moi un minuteur de dix minutes, merci") as Command.Timer).minutes)
        assertNull(parse("Réveille-moi dans deux jours"))
    }

    @Test fun appointments() {
        fun check(text: String, title: String, date: LocalDate) {
            val meeting = parse(text) as? Command.Meeting
            assertEquals(text, title to date, meeting?.let { it.title to it.date })
            assertEquals(text, LocalTime.of(10, 0), meeting!!.time)
        }
        check("Rendez-vous dentiste lundi à 10 heures", "dentiste", LocalDate.of(2027, 1, 4))
        check("Rendez-vous dentiste mercredi prochain à 10 h", "dentiste", LocalDate.of(2027, 1, 6))
        check("Rendez-vous dentiste jeudi prochain à 10 h", "dentiste", LocalDate.of(2027, 1, 7))
        check("Ajoute un rendez-vous Dr Martin après-demain à 10 h", "Dr Martin", LocalDate.of(2027, 1, 2))
        check("Rendez-vous dentiste après demain à 10 h", "dentiste", LocalDate.of(2027, 1, 2))
        check("Rendez-vous dentiste demain à 10 h s'il te plaît", "dentiste", LocalDate.of(2027, 1, 1))
        // Today is Thursday: this one or the next?
        assertNull(parse("Rendez-vous dentiste jeudi à 18 h"))
        assertNull(parse("Rendez-vous dentiste lundi"))
    }

    @Test fun politeWordsLeaveContentAlone() {
        assertTrue((parse("Allume la lampe torche s’il te plaît") as Command.Torch).on)
        assertFalse((parse("Éteins la lampe torche, merci") as Command.Torch).on)
        assertEquals("Paul", (parse("Appelle Paul s'il vous plaît") as Command.Dial).name)
        assertEquals("Firefox", (parse("Ouvre-moi Firefox") as Command.App).name)
        assertEquals("écrire à Paul merci", (parse("Note écrire à Paul merci") as Command.AddNote).body)
        assertEquals("le titre S’il te plaît", (parse("Cherche le titre S’il te plaît") as Command.Search).query)
        assertEquals("le mot merci", (parse("S'il te plaît, cherche le mot merci") as Command.Search).query)
        for (start in listOf("Lance-moi une recherche sur", "Fais-moi une recherche sur", "Fais une recherche sur", "Cherche-moi",
            "Trouve-moi", "Lance une recherche sur", "S'il te plaît, lance-moi une recherche sur"))
            assertEquals(start, "le film Merci", (parse("$start le film Merci") as Command.Search).query)
        assertTrue(parse("Quel temps fait-il demain, merci") is Command.Weather)
        assertEquals("acheter du pain", (parse("S'il te plaît, note acheter du pain") as Command.AddNote).body)
        assertEquals("dire merci", (parse("S’il vous plaît prends une note : dire merci") as Command.AddNote).body)
        assertEquals("Que veut dire merci", (parse("S'il te plaît, Que veut dire merci") as Command.Search).query)
        assertEquals("Que veut dire merci", (parse("Que veut dire merci") as Command.Search).query)
        assertTrue(parse("Quelle est ma prochaine réunion s'il te plaît") is Command.NextMeeting)
        assertNull(parse("Appelle-moi un taxi"))
    }

    @Test fun applicationsWithAnArticle() {
        val app = RuntimeEnvironment.getApplication()
        for (label in listOf("Appareil photo", "Calculatrice", "La Banque", "Banque")) {
            val name = "x." + label.key().replace(" ", "")
            @Suppress("DEPRECATION") shadowOf(app.packageManager).addResolveInfoForIntent(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), ResolveInfo().apply {
                    nonLocalizedLabel = label
                    activityInfo = ActivityInfo().apply {
                        packageName = name; this.name = "$name.Main"
                        applicationInfo = ApplicationInfo().apply { packageName = name }
                    }
                })
        }
        fun opened(text: String): String? {
            val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            home.perform(parse(text)!!) {}
            return shadowOf(home).nextStartedActivity?.component?.packageName
        }
        assertEquals("x.calculatrice", opened("Ouvre la calculatrice"))
        assertEquals("x.appareilphoto", opened("Ouvre l’appareil photo"))
        assertEquals("x.labanque", opened("Ouvre la banque"))
        assertEquals("x.banque", opened("Ouvre ma banque"))
        assertNull(opened("Ouvre la télé"))
    }
}
