package fr.tofpon.mentor

import android.Manifest.permission.READ_CALENDAR
import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager.PERMISSION_DENIED
import android.database.sqlite.SQLiteDatabase
import android.media.AudioManager
import android.net.Uri
import android.view.View
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Instances
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CalendarLookupTest {
    @Test fun onlyReadPermissionAndNoBrowserOnDenial() {
        permissionDialog(grant = false) { panel ->
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
            assertTrue(panel.shows("Accès à l’agenda refusé"))
        }
    }

    @Test fun filtersAndOrdersOccurrencesAcrossClockChange() {
        val now = ZonedDateTime.parse("2026-03-28T20:00:00+01:00[Europe/Paris]")
        val start = now.toInstant().toEpochMilli()
        val tomorrow = now.plusDays(1).withHour(9).withMinute(30).toInstant().toEpochMilli()
        withCalendar { db ->
            val resolver = RuntimeEnvironment.getApplication().contentResolver
            db.execSQL("""INSERT INTO items VALUES
                (1, $start, 'En cours', 1, 0, 1, 0),
                (2, ${start+1}, 'Masqué', 0, 0, 1, 0),
                (3, ${start+2}, 'Annulé', 1, 0, 2, 0),
                (4, ${start+3}, 'Refusé', 1, 0, 1, 2),
                (5, ${start+4}, 'Journée', 1, 1, 1, 0),
                (6, ${now.plusDays(91).toInstant().toEpochMilli()}, 'Trop loin', 1, 0, 1, 0)""")
            assertTrue(resolver.nextMeeting(now).startsWith("Aucun rendez-vous"))
            db.execSQL("""INSERT INTO items VALUES
                (7, ${tomorrow+60000}, 'Plus tard', 1, 0, 1, 0),
                (8, $tomorrow, 'Dentiste', 1, 0, NULL, NULL)""")
            assertEquals("Dentiste, demain à 09:30.", resolver.nextMeeting(now))
            db.execSQL("UPDATE items SET title = NULL WHERE event_id = 8")
            assertEquals("Rendez-vous sans titre, aujourd’hui à 09:30.", resolver.nextMeeting(now.plusHours(6)))
        }
    }

    private fun withCalendar(test: (SQLiteDatabase) -> Unit) {
        SQLiteDatabase.create(null as SQLiteDatabase.CursorFactory?).use { db ->
            db.execSQL("""CREATE TABLE items (event_id INTEGER PRIMARY KEY, begin INTEGER, title TEXT,
                visible INTEGER, allDay INTEGER, eventStatus INTEGER, selfAttendeeStatus INTEGER)""")
            val provider = object : ContentProvider() {
                override fun onCreate() = true
                override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                    args: Array<out String>?, sort: String?) = db.query("items", projection, selection,
                        args, null, null, sort).also {
                    assertEquals("${Instances.CONTENT_URI}/${args!![0]}/${args[1]}", uri.toString())
                }
                override fun getType(uri: Uri): String? = null
                override fun insert(uri: Uri, values: ContentValues?): Uri = error("write")
                override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<out String>?) = error("write")
                override fun delete(uri: Uri, s: String?, a: Array<out String>?) = error("write")
            }
            ShadowContentResolver.registerProviderInternal(CalendarContract.AUTHORITY, provider)
            test(db)
        }
    }

    private fun permissionDialog(grant: Boolean, check: (AssistantPanel) -> Unit) {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).denyPermissions(READ_CALENDAR)
        app.getSharedPreferences("prefs", 0).edit().putBoolean("responses", false).apply()
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        PanelRequest.open(home.get(), Command.NextMeeting)
        val intent = shadowOf(home.get()).nextStartedActivity
        home.pause()
        val controller = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        val panel = controller.get()
        val main = shadowOf(Looper.getMainLooper())
        main.idle()
        val request = shadowOf(panel).lastRequestedPermission
        assertArrayEquals(arrayOf(READ_CALENDAR), request.requestedPermissions)
        assertEquals("android.content.pm.action.REQUEST_PERMISSIONS", shadowOf(panel).nextStartedActivity.action)
        controller.pause()
        assertFalse(panel.isFinishing)
        if (grant) shadowOf(app).grantPermissions(READ_CALENDAR)
        panel.onRequestPermissionsResult(request.requestCode, arrayOf(READ_CALENDAR),
            intArrayOf(if (grant) android.content.pm.PackageManager.PERMISSION_GRANTED else PERMISSION_DENIED))
        controller.resume()
        try {
            check(panel)
            assertNull(shadowOf(panel).nextStartedActivity)
        } finally {
            controller.pause().destroy()
        }
    }

    private fun AssistantPanel.shows(text: String): Boolean {
        val found = arrayListOf<View>()
        window.decorView.findViewsWithText(found, text, View.FIND_VIEWS_WITH_TEXT)
        return found.isNotEmpty()
    }

    @Test fun grantBeforeResumeShowsTitle() {
        withCalendar { db ->
            val soon = ZonedDateTime.now().plusHours(2).toInstant().toEpochMilli()
            db.execSQL("INSERT INTO items VALUES (1, $soon, 'Dentiste', 1, 0, 1, 0)")
            permissionDialog(grant = true) { panel ->
                val deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5)
                while (!panel.shows("Dentiste") && System.nanoTime() < deadline) {
                    Thread.sleep(10)
                    shadowOf(Looper.getMainLooper()).idle()
                }
                assertTrue(panel.shows("Dentiste"))
                assertFalse(panel.isFinishing)
            }
        }
    }

    @Test fun busyAudioDoesNotAskToUnlock() {
        val app = RuntimeEnvironment.getApplication()
        val audio = app.getSystemService(AudioManager::class.java)!!
        val panel = Robolectric.buildActivity(AssistantPanel::class.java,
            android.content.Intent(android.content.Intent.ACTION_ASSIST)).create()
        try {
            audio.mode = AudioManager.MODE_IN_COMMUNICATION
            panel.get().submit(Command.NextMeeting)
            assertTrue(panel.get().shows("Indisponible pendant un appel"))
            assertNull(shadowOf(panel.get()).nextStartedActivity)
        } finally {
            audio.mode = AudioManager.MODE_NORMAL
            panel.destroy()
        }
    }
}
