package fr.tofpon.mentor

import android.Manifest.permission.READ_CONTACTS
import android.content.*
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContactQuestionTest {
    private val app = RuntimeEnvironment.getApplication()
    private var reads = 0

    private fun contacts(broken: Boolean = false) = ShadowContentResolver.registerProviderInternal(
        ContactsContract.AUTHORITY, object : ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri): String? = null
            override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): MatrixCursor {
                reads++
                if (broken) throw IllegalStateException("contacts")
                return MatrixCursor(p).apply { addRow(arrayOf("Julie Morel")) }
            }
            override fun insert(uri: Uri, v: ContentValues?): Uri? = null
            override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
            override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
        })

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
        contacts()
        assertTrue(app.parseRequest("Où habite Julie")!!.quick)
        assertEquals(0, reads)
        shadowOf(app).grantPermissions(READ_CONTACTS)
        app.parseRequest("Réveil à 7 h")
        assertTrue(app.parseRequest("Cherche le site de Julie Morel")!!.quick)
        assertEquals(0, reads)
        assertFalse(app.parseRequest("Où habite Julie")!!.quick)
        assertEquals(1, reads)
    }

    @Test fun unreadableContactsMeanAsking() {
        contacts(broken = true)
        shadowOf(app).grantPermissions(READ_CONTACTS)
        assertFalse(app.parseRequest("Qui a inventé le cinéma")!!.quick)
    }
}
