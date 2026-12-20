package fr.tofpon.mentor

import android.Manifest.permission.READ_CALENDAR
import android.Manifest.permission.WRITE_CALENDAR
import android.os.Looper
import android.view.View
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog
import android.content.ContentProvider
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.CalendarContract
import fr.tofpon.mentor.Command.Schedule
import fr.tofpon.mentor.Command.Schedule.Kind.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CalendarChangesTest {
    @Test fun boardHorizonIncludesTodayAndStopsBeforeDayNinety() = agenda { db ->
        val now = ZonedDateTime.parse("2026-03-25T18:00:00+01:00[Europe/Paris]")
        db.add(1, "Passé", now.minusHours(3))
        db.add(2, "Anniversaire", now.toLocalDate().plusDays(89).atStartOfDay(ZoneOffset.UTC), true)
        db.add(3, "Trop loin", now.plusDays(90))
        val query = Schedule(DAY)
        assertEquals(listOf(1L), resolver.items(query, now, 7).map { it.id })
        val items = resolver.items(query, now, 100)
        assertEquals(listOf(1L,2L), items.map { it.id })
        assertTrue(items.last().isBirthday())
        assertEquals(-16711936, items.last().color)
    }

    @Test fun boardDisplaysEventAndClosesOnPause() = agenda { db ->
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(READ_CALENDAR)
        db.add(1, "Dentiste", ZonedDateTime.now().plusDays(1))
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        PanelRequest.open(home.get(), Command.Board("agenda"))
        val intent = shadowOf(home.get()).nextStartedActivity
        home.pause()
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        val main = shadowOf(Looper.getMainLooper())
        val views = arrayListOf<View>()
        val deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos()
        while (views.isEmpty() && System.nanoTime() < deadline) {
            main.idleFor(Duration.ofMillis(50))
            panel.get().window.decorView.findViewsWithText(views, "Dentiste", View.FIND_VIEWS_WITH_TEXT)
            Thread.sleep(10)
        }
        assertTrue(views.isNotEmpty())
        main.idleFor(Duration.ofSeconds(40))
        assertFalse(panel.get().isFinishing)
        panel.pause()
        assertTrue(panel.get().isFinishing)
        panel.destroy()
        home.destroy()
    }

    private val resolver get() = RuntimeEnvironment.getApplication().contentResolver

    private fun agenda(test: (SQLiteDatabase) -> Unit) {
        SQLiteDatabase.create(null as SQLiteDatabase.CursorFactory?).use { db ->
            db.execSQL("""CREATE TABLE events (_id INTEGER PRIMARY KEY, title TEXT, dtstart INTEGER, dtend INTEGER,
                calendar_id INTEGER DEFAULT 1, calendar_displayName TEXT DEFAULT 'Perso', deleted INTEGER DEFAULT 0, visible INTEGER DEFAULT 1,
                allDay INTEGER DEFAULT 0, calendar_access_level INTEGER DEFAULT 700, organizer TEXT, ownerAccount TEXT,
                eventStatus INTEGER DEFAULT 1, rrule TEXT, rdate TEXT, original_id INTEGER, original_sync_id TEXT,
                selfAttendeeStatus INTEGER DEFAULT 0)""")
            db.execSQL("CREATE VIEW occurrences AS SELECT *, -16711936 AS displayColor, _id AS event_id, dtstart AS begin, dtend AS end FROM events")
            db.execSQL("CREATE TABLE attendees(event_id INTEGER, attendeeRelationship INTEGER)")
            val provider = object : ContentProvider() {
                override fun onCreate() = true
                override fun getType(uri: Uri): String? = null
                override fun insert(uri: Uri, values: ContentValues?): Uri = error("insert")
                override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                    args: Array<out String>?, sort: String?) = when (uri.pathSegments.first()) {
                    "instances" -> db.query("occurrences", projection, selection, args, null, null, sort)
                    "attendees" -> db.query("attendees", projection, selection, args, null, null, sort)
                    else -> db.query("events", projection, "_id=${uri.lastPathSegment} AND ($selection)",
                        args, null, null, sort)
                }
                override fun delete(uri: Uri, s: String?, a: Array<out String>?) =
                    db.delete("events", "_id=${uri.lastPathSegment}", null)
                override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) =
                    db.update("events", v, "_id=${uri.lastPathSegment}", null)
            }
            ShadowContentResolver.registerProviderInternal(CalendarContract.AUTHORITY, provider)
            test(db)
        }
    }

    private fun SQLiteDatabase.add(id: Int, title: String, start: ZonedDateTime, allDay: Boolean = false) {
        val end = if (allDay) start.plusDays(1) else start.plusMinutes(45)
        execSQL("INSERT INTO events(_id,title,dtstart,dtend,allDay) VALUES (?,?,?,?,?)",
            arrayOf<Any>(id, title, start.toInstant().toEpochMilli(), end.toInstant().toEpochMilli(), if (allDay) 1 else 0))
    }

    @Test fun allDayUsesUtcDateAndDayIncludesEarlierMeetings() = agenda { db ->
        val now = ZonedDateTime.parse("2028-03-12T13:00:00-07:00[America/Los_Angeles]")
        val day = now.toLocalDate()
        db.add(1, "Anniversaire de Paul", day.atStartOfDay(ZoneOffset.UTC), true)
        db.add(2, "Dentiste", now.minusHours(3))
        db.add(3, "Demain", day.plusDays(1).atStartOfDay(ZoneOffset.UTC), true)
        db.add(4, "Masqué", now.plusHours(2))
        db.execSQL("UPDATE events SET visible=0 WHERE _id=4")
        assertEquals(listOf(1L, 2L), resolver.items(Schedule(DAY, day), now).map { it.id })
        assertEquals(1L, resolver.items(Schedule(EVENT), now).first().id)
        assertEquals(1L, resolver.items(Schedule(BIRTHDAY), now).single().id)
        assertEquals(3L, resolver.items(Schedule(DAY, day.plusDays(1)), now).single().id)
        assertTrue(resolver.items(Schedule(DELETE), now).isEmpty())
    }

    @Test fun cancelOnPanelLeavesMeetingIntact() = agenda { db ->
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(READ_CALENDAR, WRITE_CALENDAR)
        db.add(1, "Dentiste", ZonedDateTime.now().plusDays(1))
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        PanelRequest.open(home.get(), Commands.parse("Supprime mon rendez-vous dentiste")!!)
        val intent = shadowOf(home.get()).nextStartedActivity
        home.pause()
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        val main = shadowOf(Looper.getMainLooper())
        try {
            val deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos()
            while (ShadowDialog.getLatestDialog()?.isShowing != true && System.nanoTime() < deadline) {
                main.idle()
                Thread.sleep(10)
            }
            val dialog = requireNotNull(ShadowDialog.getLatestDialog())
            val views = arrayListOf<View>()
            dialog.window!!.decorView.findViewsWithText(views, "Dentiste", View.FIND_VIEWS_WITH_TEXT)
            assertTrue(views.isNotEmpty())
            assertEquals(1, resolver.items(Schedule(DELETE)).size)
            dialog.cancel()
            main.idle()
            assertEquals(1, resolver.items(Schedule(DELETE)).size)
        } finally {
            panel.pause().destroy()
            home.destroy()
        }
    }

    @Test fun moveThenDeleteOnlyChosenItem() = agenda { db ->
        val now = ZonedDateTime.now().withNano(0)
        db.add(1, "Dentiste", now.plusDays(1))
        db.add(2, "Dentiste", now.plusDays(2))
        val move = Schedule(MOVE, title = "dentiste", shiftMinutes = 30)
        db.add(3, "Orthodentiste", now.plusDays(2))
        val candidates = resolver.items(move, now)
        assertEquals(2, candidates.size)
        val plan = candidates.last().plan(move, now)!!
        assertFalse(resolver.commitChange(plan) { false })
        assertTrue(resolver.commitChange(plan) { true })
        val after = resolver.items(move, now)
        assertEquals(candidates.first(), after.first())
        assertEquals(candidates.last().start.plusMinutes(30), after.last().start)
        assertEquals(candidates.last().end.plusMinutes(30), after.last().end)
        assertTrue(resolver.commitChange(after.last().plan(Schedule(DELETE), now)!!) { true })
        assertEquals(listOf(candidates.first()), resolver.items(move, now))
    }

    @Test fun changedRecurringReadOnlyOrSharedItemSurvives() = agenda { db ->
        val now = ZonedDateTime.now()
        val delete = Schedule(DELETE)
        db.add(1, "Paul", now.plusDays(1))
        val plan = resolver.items(delete, now).single().plan(delete, now)!!
        for (sql in listOf("UPDATE events SET title='Pierre'", "UPDATE events SET rrule='FREQ=DAILY'",
            "UPDATE events SET calendar_access_level=200", "INSERT INTO attendees VALUES(1,1)")) {
            db.execSQL(sql)
            assertFalse(runCatching { resolver.commitChange(plan) { true } }.getOrDefault(false))
            assertEquals(1, resolver.items(delete, now).size)
            db.execSQL("UPDATE events SET title='Paul',rrule=NULL,calendar_access_level=700")
        }
    }
}
