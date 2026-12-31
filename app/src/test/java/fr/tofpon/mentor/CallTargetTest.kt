package fr.tofpon.mentor

import android.content.Intent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CallTargetTest {
    private val paul = CallTarget("Paul Dupont", "06 39 98 00 01", "Paul")
    private val call = Command.Dial("Paul", demand = true)

    @Test fun onlyOneMatchSkipsPickerInDemandMode() {
        val one = listOf(paul)
        assertTrue(call.canSkipChoice(one))
        assertTrue(Command.Dial("paul dupont", demand = true).canSkipChoice(one))
        // The last name alone may be someone else's: shown first.
        assertFalse(Command.Dial("Dupont", demand = true).canSkipChoice(one))
        assertFalse(Command.Dial("Paul").canSkipChoice(one))
        assertFalse(call.canSkipChoice(emptyList()))
        assertFalse(call.canSkipChoice(one + paul.copy(name = "Paul Martin")))
        assertFalse(call.canSkipChoice(one + paul.copy(number = "0639980002")))
    }

    @Test fun onlyACertainNameIsCalledAtOnce() {
        class Case(val said: String, val contact: String, val first: String?, val middle: String?, val direct: Boolean)
        for (case in listOf(
            Case("Marie", "Anne-Marie Le Goff", "Anne-Marie", null, false), Case("Marie", "Anne Marie Le Goff", "Anne", "Marie", false),
            Case("Anne", "Anne-Marie Le Goff", "Anne-Marie", null, false), Case("Anne", "Anne Marie Le Goff", "Anne", "Marie", false),
            Case("Anne-Marie", "Anne Marie Le Goff", "Anne", "Marie", true), Case("Anne Marie", "Anne-Marie Le Goff", "Anne-Marie", null, true),
            Case("Marie", "Marie Dupont", "Marie", null, true), Case("Marie", "Marie", "Marie", "", true),
            Case("Jean", "Jean-Paul Martin", "Jean-Paul", null, false), Case("Paul", "Jean-Paul Martin", "Jean-Paul", null, false),
            Case("Paul", "Paul H. Martin", "Paul", "H.", true), Case("Pierre", "Pierre Yves Leroy", "Pierre", "Yves", false),
            Case("Pierre-Yves", "Pierre Yves Leroy", "Pierre", "Yves", true), Case("Marc", "Marc Antoine Bernard", "Marc", "Antoine", false), Case("Martin", "Garage Martin", null, null, false),
            Case("Garage", "Garage Martin", null, null, false), Case("garage Martin", "Garage Martin", null, null, true),
            // Many professional address books show the last name first.
            Case("Durand", "Durand Alice", "Alice", null, false), Case("Alice", "Durand Alice", "Alice", null, true),
            Case("Durand Alice", "Durand Alice", "Alice", null, true),
            Case("Éléonore", "Eléonore d’Arcy", "Eléonore", null, true))) {
            FakeContacts(FakeContacts.Person(case.contact, case.first, case.middle), FakeContacts.Person("Zoé Autre", "Zoé"))
            val found = RuntimeEnvironment.getApplication().findPhones(case.said)
            assertEquals(1, found.size)
            assertEquals("${case.said} / ${case.contact}", case.direct, Command.Dial(case.said, demand = true).canSkipChoice(found))
        }
    }

    /** Every alphabet counts: these names used to look the same, and the wrong person was called. */
    @Test fun otherAlphabetsAreNotErased() {
        for ((said, contact) in listOf("Sofia Иванова" to "Sofia Смирнова", "Dr أحمد" to "Dr محمد", "Li 王" to "Li 李",
            "राम" to "रीमा", "Paul Νίκος" to "Paul Γιάννης")) {
            FakeContacts(FakeContacts.Person(contact))
            assertEquals("$said / $contact", emptyList<CallTarget>(), RuntimeEnvironment.getApplication().findPhones(said))
            assertFalse(Command.Dial(said, demand = true).canSkipChoice(listOf(paul.copy(name = contact, firstName = null))))
        }
        for ((said, contact) in listOf("sofia смирнова" to "Sofia Смирнова", "Dr محمد" to "Dr محمد", "Eleonore" to "Éléonore",
            "sœur anne" to "Soeur Anne", "Julie" to "Julie ❤️", "राम" to "राम")) {
            FakeContacts(FakeContacts.Person(contact))
            val found = RuntimeEnvironment.getApplication().findPhones(said)
            assertTrue("$said / $contact", Command.Dial(said, demand = true).canSkipChoice(found))
        }
        assertFalse(Command.Dial("❤️", demand = true).canSkipChoice(listOf(paul.copy(name = "★", firstName = null))))
        assertTrue(Privacy.namesContact("Где живёт Смирнова", listOf("Sofia Смирнова"), listOf("Sofia")))
    }

    @Test fun contactFoundWithoutTheArticleIsShownNeverCalled() {
        FakeContacts(FakeContacts.Person("Dentiste", "Dentiste"), FakeContacts.Person("Grand-mère", "Grand-mère"),
            FakeContacts.Person("Roy", "Roy", phone = "0299000004"), FakeContacts.Person("Anne Le Goff", "Anne"))
        fun direct(name: String): Pair<List<String>, Boolean> {
            val found = RuntimeEnvironment.getApplication().findPhones(name)
            return found.map { it.name } to Command.Dial(name, demand = true).canSkipChoice(found)
        }
        assertEquals(listOf("Dentiste") to false, direct("le dentiste"))
        assertEquals(listOf("Grand-mère") to false, direct("ma mère"))
        assertEquals(listOf("Grand-mère") to false, direct("ma grand-mère"))
        assertEquals(listOf("Anne Le Goff") to true, direct("Anne Le Goff"))
        assertEquals(listOf("Roy") to false, direct("Le Roy"))
        assertEquals(listOf("Roy") to true, direct("Roy"))
        assertEquals(listOf("Anne Le Goff") to false, direct("Le Goff"))
        assertEquals(emptyList<String>() to false, direct("le plombier"))

        // The whole way: the choice is on screen and nothing was called.
        val app = shadowOf(RuntimeEnvironment.getApplication())
        app.grantPermissions(android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.CALL_PHONE)
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        PanelRequest.open(home.get(), Command.Dial("Le Roy", demand = true))
        val intent = shadowOf(home.get()).nextStartedActivity
        home.pause()
        val opened = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        val panel = opened.get()
        repeat(400) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            if (ShadowDialog.getLatestDialog() == null) Thread.sleep(5)
        }
        val views = arrayListOf<android.view.View>()
        ShadowDialog.getLatestDialog().window!!.decorView.findViewsWithText(views, "Roy · 0299000004",
            android.view.View.FIND_VIEWS_WITH_TEXT)
        assertEquals(1, views.size)
        assertNull(shadowOf(panel).nextStartedActivity)
        (views.single() as android.widget.Button).performClick()
        assertEquals(Intent.ACTION_CALL, shadowOf(panel).nextStartedActivity.action)
        opened.pause().destroy()
        home.destroy()
    }

    @Test fun specialNumbersAndDeniedPermissionOnlyOpenDialer() {
        assertEquals(Intent.ACTION_DIAL, paul.intent(false).action)
        for (number in listOf("112", "*123#", "0639980001,12", "0639980001;23")) {
            val special = paul.copy(number = number)
            assertTrue(call.canSkipChoice(listOf(special)))
            assertEquals(Intent.ACTION_DIAL, special.intent(true).action)
        }
    }
}
