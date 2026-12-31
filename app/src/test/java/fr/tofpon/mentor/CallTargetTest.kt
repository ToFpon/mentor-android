package fr.tofpon.mentor

import android.content.*
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowDialog
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CallTargetTest {
    private val paul = CallTarget("Paul Dupont", "06 39 98 00 01")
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
        for ((said, contact, direct) in listOf(
            Triple("Marie", "Anne-Marie Le Goff", false), Triple("Marie", "Anne Marie Le Goff", false),
            Triple("Anne", "Anne-Marie Le Goff", false), Triple("Anne", "Anne Marie Le Goff", false),
            Triple("Anne-Marie", "Anne Marie Le Goff", true), Triple("Anne Marie", "Anne-Marie Le Goff", true),
            Triple("Marie", "Marie Dupont", true), Triple("Marie", "Marie", true), Triple("Jean", "Jean-Paul Martin", false),
            Triple("Paul", "Jean-Paul Martin", false), Triple("Paul", "Paul Martin", true), Triple("Martin", "Garage Martin", false),
            Triple("garage Martin", "Garage Martin", true), Triple("Éléonore", "Eléonore d’Arcy", true)))
            assertEquals("$said / $contact", direct, Command.Dial(said, demand = true).canSkipChoice(listOf(paul.copy(name = contact))))
    }

    @Test fun contactFoundWithoutTheArticleIsShownNeverCalled() {
        val dentist = CallTarget("Dentiste", "0299000001")
        val granny = CallTarget("Grand-mère", "0299000002")
        val contacts = listOf(dentist, granny, CallTarget("Roy", "0299000004"), CallTarget("Anne Le Goff", "0299000003"))
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, object : ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri): String? = null
            override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) =
                MatrixCursor(p).apply { contacts.forEach { addRow(arrayOf(it.name, it.number)) } }
            override fun insert(uri: Uri, v: ContentValues?): Uri? = null
            override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
            override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
        })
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
