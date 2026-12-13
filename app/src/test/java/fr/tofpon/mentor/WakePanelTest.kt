package fr.tofpon.mentor

import android.content.Intent
import android.os.Looper
import android.provider.AlarmClock
import android.view.View
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.time.Duration
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WakePanelTest {
    private val alarm = TurnResult.Accepted(Command.Alarm(LocalTime.of(15, 30)))

    @Test fun unstableGuessAndRepeatedPartials() {
        for (word in listOf("lola", "mentor", "athéna")) {
            val cue = WakeCue(word)
            repeat(5) { assertFalse(cue.partial(word)) }
            assertFalse(cue.partial("[unk]"))
            repeat(5) { assertFalse(cue.partial(word)) }
            assertTrue(cue.partial("$word [unk]"))
            repeat(4) { assertFalse(cue.partial(word)) }
            assertFalse(cue.expired)
            repeat(3) { cue.partial("[unk]") }
            assertTrue(cue.expired)
            cue.reset()
            assertFalse(cue.expired)
            repeat(105) { cue.partial(word) }
            assertTrue(cue.expired)
        }
    }

    @Test fun previewUpdatesInPlaceAndOnlyFinalResultOpensClock() {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        home.pause().stop()
        ShadowSettings.setCanDrawOverlays(true)
        val live = WakePanel()
        live.open(home.get())
        val intent = shadowOf(home.get()).nextStartedActivity
        assertEquals(WakePanel.ACTION, intent.action)
        assertNull(WakePanel.claim(Intent(WakePanel.ACTION)))
        val controller = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        val panel = controller.get()
        assertNull(WakePanel.claim(intent))
        assertFalse(Session.panelVisible)
        live.update("Alarme à 15 h 30")
        val found = arrayListOf<View>()
        panel.window.decorView.findViewsWithText(found, "Alarme à 15 h 30", View.FIND_VIEWS_WITH_TEXT)
        assertEquals(1, found.size)
        assertNull(shadowOf(panel).nextStartedActivity)
        assertTrue(live.finish(alarm))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600))
        val clock = shadowOf(panel).nextStartedActivity
        assertEquals(AlarmClock.ACTION_SET_ALARM, clock.action)
        assertEquals(15, clock.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(30, clock.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
        assertNull(shadowOf(panel).nextStartedActivity)
        controller.pause().destroy()
    }

    @Test fun closingPreviewCancelsLateAction() {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        val live = WakePanel()
        live.open(home.get())
        val intent = shadowOf(home.get()).nextStartedActivity
        home.pause()
        val controller = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        controller.pause()
        assertTrue(live.cancelled)
        assertTrue(live.finish(alarm))
        assertNull(shadowOf(controller.get()).nextStartedActivity)
        controller.destroy()
    }

    @Test fun blockedBackgroundPreviewLeavesNotificationFallback() {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        home.pause().stop()
        ShadowSettings.setCanDrawOverlays(false)
        val live = WakePanel()
        live.open(home.get())
        assertNull(shadowOf(home.get()).nextStartedActivity)
        assertFalse(live.finish(alarm))
    }
}
