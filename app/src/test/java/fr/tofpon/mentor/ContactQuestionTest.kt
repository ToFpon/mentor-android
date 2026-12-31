package fr.tofpon.mentor

import android.Manifest.permission.READ_CONTACTS
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContactQuestionTest {
    private val app = RuntimeEnvironment.getApplication()
    private fun contacts() = FakeContacts(FakeContacts.Person("Julie Morel", "Julie"), FakeContacts.Person("Marie Brest", "Marie"))

    @Test fun nothingLeavesBeforeTheUserAgrees() {
        contacts()
        shadowOf(app).grantPermissions(READ_CONTACTS)
        val question = app.parseRequest("Quand est-ce que Julie sort de l’hôpital") as Command.Search
        assertFalse(question.quick)
        assertTrue(question.reviewMessage().startsWith("Cette question cite un de tes contacts"))
        val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        // The last barrier too, for a path that would skip the review.
        home.perform(question) {}
        assertNull(shadowOf(home).nextStartedActivity)
        home.perform(question.confirmedByUser()) {}
        assertEquals("duckduckgo.com", shadowOf(home).nextStartedActivity.data?.host)
        assertTrue(app.parseRequest("Quand est mort Victor Hugo")!!.quick)
    }

    @Test fun contactsAreReadOnlyForAQuestionAndWithAccess() {
        val book = contacts()
        assertTrue(app.parseRequest("Où habite Julie")!!.quick)
        assertEquals(0, book.reads.size)
        shadowOf(app).grantPermissions(READ_CONTACTS)
        app.parseRequest("Réveil à 7 h")
        assertTrue(app.parseRequest("Cherche le site de Julie Morel")!!.quick)
        assertTrue(app.parseRequest("Quel temps fait-il")!!.quick)
        assertEquals(0, book.reads.size)
        assertFalse(app.parseRequest("Où habite Julie")!!.quick)
        assertEquals(2, book.reads.size)
    }

    @Test fun unreadableContactsMeanAsking() {
        contacts().broken = true
        shadowOf(app).grantPermissions(READ_CONTACTS)
        assertFalse(app.parseRequest("Qui a inventé le cinéma")!!.quick)
    }

    @Test fun aForecastNamingAContactWaitsToo() {
        contacts()
        shadowOf(app).grantPermissions(READ_CONTACTS)
        for (text in listOf("Quel temps fera-t-il demain chez Julie Morel", "météo chez morel")) {
            val command = app.parseRequest(text) as Command.Search
            assertFalse(text, command.quick)
            assertTrue(command.reviewMessage().startsWith("Cette question cite un de tes contacts"))
            assertTrue(command.query.startsWith("météo "))
            val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
            home.perform(command) {}
            assertNull(text, shadowOf(home).nextStartedActivity)
        }
        for (text in listOf("Météo à Brest", "Quel temps fait-il", "météo brest"))
            assertTrue(text, app.parseRequest(text) is Command.Weather)
    }

    /** Heard and analysed on a background thread: the panel shows that command, without reading the contacts again. */
    @Test fun theContactsAreReadOnceAndOffTheMainThread() {
        val book = contacts()
        shadowOf(app).grantPermissions(READ_CONTACTS)
        val text = "Où habite Julie"
        var command: Command.Search? = null
        Thread { command = app.parseRequest(text) as Command.Search }.apply { start(); join() }
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        PanelRequest.open(home.get(), TurnResult.Review(text, command!!.reviewMessage(), command))
        val intent = shadowOf(home.get()).nextStartedActivity
        home.pause()
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val button = arrayListOf<android.view.View>()
        panel.get().window.decorView.findViewsWithText(button, "Rechercher sur le Web", android.view.View.FIND_VIEWS_WITH_TEXT)
        assertEquals(1, button.size)
        assertTrue(book.reads.isNotEmpty() && book.reads.none { it.second === Thread.currentThread() })
        panel.pause().destroy()
        home.destroy()
    }

    @Test fun aDestinationNamingAContactIsReviewedFirst() {
        contacts()
        shadowOf(app).grantPermissions(READ_CONTACTS)
        val command = app.parseRequest("Itinéraire pour aller chez Julie Morel") as Command.Navigate
        assertEquals("chez Julie Morel", command.place)
        assertFalse(command.quick)
        assertTrue(command.reviewMessage().startsWith("Cette destination cite un de tes contacts"))
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        home.get().perform(command) {}
        assertNull(shadowOf(home.get()).nextStartedActivity)
        PanelRequest.open(home.get(), TurnResult.Review("Itinéraire pour aller chez Julie Morel", command.reviewMessage(), command))
        val intent = shadowOf(home.get()).nextStartedActivity
        home.pause()
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertNull(shadowOf(panel.get()).nextStartedActivity)
        val button = arrayListOf<android.view.View>()
        panel.get().window.decorView.findViewsWithText(button, "Confirmer l’adresse", android.view.View.FIND_VIEWS_WITH_TEXT)
        button.single().performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("geo", shadowOf(panel.get()).nextStartedActivity.data?.scheme)
        panel.pause().destroy()
        home.destroy()
        for (text in listOf("Itinéraire vers Brest", "Itinéraire pour aller à Nantes", "Navigue vers Marseille"))
            assertTrue(text, app.parseRequest(text)!!.quick)
        assertEquals("Nantes", (app.parseRequest("Itinéraire pour aller à Nantes") as Command.Navigate).place)
    }
}
