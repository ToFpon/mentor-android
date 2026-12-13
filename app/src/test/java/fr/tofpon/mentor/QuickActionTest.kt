package fr.tofpon.mentor

import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract.Events
import android.view.View
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QuickActionTest {
    @Test fun onlyRequestedCommandsSkipConfirmation() {
        for (text in listOf("réveil à sept heures", "timer de cinq minutes", "lance un timer de 10 minutes",
            "recherche du pain", "éteins la torche", "rendez-vous Paul demain à 14h")) {
            assertTrue(text, Commands.parse(text)!!.quick)
        }
        for (text in listOf("appelle Paul", "ouvre Firefox", "volume à 50%", "météo", "guide-moi vers Paris")) {
            assertFalse(text, Commands.parse(text)!!.quick)
        }
    }

    @Test fun everyWordMustMatchAndHaveConfidence() {
        val result = JSONObject("""{"text":"cherche paris","result":[{"word":"cherche","conf":1},{"word":"paris","conf":0.95}]}""")
        assertTrue(result.reliableFor("cherche paris"))
        assertFalse(result.reliableFor("cherche lyon"))
        val word = result.getJSONArray("result").getJSONObject(1)
        word.put("conf", 0.84)
        assertFalse(result.reliableFor("cherche paris"))
        word.remove("conf")
        assertFalse(result.reliableFor("cherche paris"))
        assertFalse(JSONObject().reliableFor(""))
    }

    private fun panel() = Robolectric.buildActivity(AssistantPanel::class.java, Intent(Intent.ACTION_ASSIST))
        .create().get()

    @Test fun quickTimerSendsOnceAndExpandsPanel() {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        PanelRequest.open(home.get(), Command.Timer(5))
        val intent = shadowOf(home.get()).nextStartedActivity
        home.pause()
        val controller = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        val panel = controller.get()
        val main = shadowOf(android.os.Looper.getMainLooper())
        main.idle()
        panel.submit(Command.Timer(5))
        val shadow = shadowOf(panel)
        assertNull(shadow.nextStartedActivity)
        main.idleFor(Duration.ofMillis(600))
        assertEquals(300, shadow.nextStartedActivity.getIntExtra(AlarmClock.EXTRA_LENGTH, 0))
        assertNull(shadow.nextStartedActivity)
        val views = arrayListOf<View>()
        panel.window.decorView.findViewsWithText(views,"Minuteur · 5 min",View.FIND_VIEWS_WITH_TEXT)
        assertEquals(View.VISIBLE, views.single().visibility)
        controller.pause().destroy()
    }

    @Test fun calendarDenialOpensOnlyTheForm() {
        val panel = panel()
        panel.submit(Command.Meeting("Paul",LocalDate.now().plusDays(1),LocalTime.NOON))
        val shadow = shadowOf(panel)
        assertEquals("android.content.pm.action.REQUEST_PERMISSIONS", shadow.nextStartedActivity.action)
        panel.onRequestPermissionsResult(2, emptyArray(), intArrayOf(-1,-1))
        assertEquals(Intent.ACTION_INSERT, shadow.nextStartedActivity.action)
        assertNull(shadow.nextStartedActivity)
    }

    @Test fun calendarChoiceNeverSilentlySwitchesAccounts() {
        val personal = Agenda(3, "Personnel", "Perso")
        val work = Agenda(4, "Travail", "Bureau")
        assertNull(listOf(personal, work).destination(-1))
        assertEquals(work, listOf(personal, work).destination(4))
        assertNull(listOf(personal).destination(4))
        assertEquals(personal, listOf(personal).destination(-1))
    }

    @Test fun quickPreferenceCanRestoreConfirmation() {
        val activity = panel()
        assertTrue(activity.quickEnabled())
        activity.getSharedPreferences("prefs", 0).edit().putBoolean("quick", false).apply()
        assertFalse(activity.quickEnabled())
    }

    @Test fun calendarEntryUsesLocalTimeAndOneHour() {
        val zone = ZoneId.of("Europe/Paris")
        val meeting = Command.Meeting("Dentiste", LocalDate.of(2026,7,5), LocalTime.of(14,30))
        val values = meeting.valuesFor(7, zone)
        assertEquals("Dentiste", values.getAsString(Events.TITLE))
        assertEquals(7L, values.getAsLong(Events.CALENDAR_ID))
        assertEquals("Europe/Paris", values.getAsString(Events.EVENT_TIMEZONE))
        assertEquals(Instant.parse("2026-07-05T12:30:00Z").toEpochMilli(), values.getAsLong(Events.DTSTART))
        assertEquals(3600000L, values.getAsLong(Events.DTEND) - values.getAsLong(Events.DTSTART))
    }
}
