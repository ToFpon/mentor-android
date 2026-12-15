package fr.tofpon.mentor

import android.Manifest.permission.READ_CALENDAR
import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager.PERMISSION_DENIED
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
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
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).denyPermissions(READ_CALENDAR)
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        PanelRequest.open(home.get(), Command.NextMeeting)
        val intent = shadowOf(home.get()).nextStartedActivity
        home.pause()
        val controller = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        try {
            val panel = controller.get()
            shadowOf(Looper.getMainLooper()).idle()
            val request = shadowOf(panel).lastRequestedPermission
            assertArrayEquals(arrayOf(READ_CALENDAR), request.requestedPermissions)
            assertEquals("android.content.pm.action.REQUEST_PERMISSIONS", shadowOf(panel).nextStartedActivity.action)
            panel.onRequestPermissionsResult(request.requestCode, arrayOf(READ_CALENDAR), intArrayOf(PERMISSION_DENIED))
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
            assertNull(shadowOf(panel).nextStartedActivity)
        } finally {
            controller.pause().destroy()
        }
    }

    @Test fun filtersAndOrdersOccurrencesAcrossClockChange() {
        val now = ZonedDateTime.parse("2026-03-28T20:00:00+01:00[Europe/Paris]")
        val start = now.toInstant().toEpochMilli()
        val tomorrow = now.plusDays(1).withHour(9).withMinute(30).toInstant().toEpochMilli()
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
}
