package fr.tofpon.mentor

import android.Manifest.permission.RECORD_AUDIO
import android.content.Intent
import android.provider.AlarmClock
import android.view.Gravity
import android.view.View
import android.widget.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ListeningModeTest {
    private val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    private val activity = controller.get()
    private val shadow = shadowOf(activity)

    private fun tap(text: String, description: Boolean = false) {
        val matches = arrayListOf<View>()
        val flag = if (description) View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION else View.FIND_VIEWS_WITH_TEXT
        activity.window.decorView.findViewsWithText(matches, text, flag)
        matches.first { it.isClickable && it.isShown }.performClick()
    }

    private fun select(mode: ListeningMode) {
        tap("Préférences", true)
        tap(mode.title)
        tap("Retour à l’accueil",true)
    }

    @Test fun permanentModeOffersPanelPermissionUntilGranted() {
        val label = "Autoriser le panneau flottant"
        fun visible(): Boolean {
            val matches = arrayListOf<View>()
            activity.window.decorView.findViewsWithText(matches, label, View.FIND_VIEWS_WITH_TEXT)
            return matches.any { it.isShown }
        }
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false)
        assertFalse(visible())
        select(ListeningMode.HYBRID)
        assertFalse(visible())
        select(ListeningMode.ALWAYS)
        assertTrue(visible())
        tap(label)
        val settings = shadow.nextStartedActivity
        assertEquals(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, settings.action)
        assertEquals("package:${activity.packageName}", settings.dataString)
        controller.pause()
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        controller.resume()
        assertFalse(visible())
    }

    @Test fun defaultOpensPanelAndNeverStartsService() {
        assertEquals(ListeningMode.DEMAND, ListeningMode.read(activity))
        tap("Parler à Mentor")
        val panel = shadow.nextStartedActivity
        assertEquals(Intent.ACTION_ASSIST, panel.action)
        assertEquals(AssistantPanel::class.java.name, panel.component?.className)
        assertNull(shadow.nextStartedService)
    }

    @Test fun orbAlsoStartsDirectCommand() {
        tap("Dicter une commande", true)
        assertEquals(Intent.ACTION_ASSIST, shadow.nextStartedActivity.action)
        assertNull(shadow.nextStartedService)
    }

    @Test fun wakeWordRequiresEnabledMode() {
        for (visible in listOf(true,false)) {
            assertFalse(ListeningMode.DEMAND.acceptsWakeWord(visible))
            assertTrue(ListeningMode.ALWAYS.acceptsWakeWord(visible))
            assertEquals(visible, ListeningMode.HYBRID.acceptsWakeWord(visible))
        }
    }

    @Test fun hybridStopsWhenHiddenAndResumesOnReturn() {
        shadowOf(activity.application).grantPermissions(RECORD_AUDIO)
        select(ListeningMode.HYBRID)
        assertEquals(ListeningMode.HYBRID, ListeningMode.read(activity))
        shadow.nextStoppedService
        tap("Activer l’écoute")
        assertEquals(ListeningService::class.java.name, shadow.nextStartedService.component?.className)
        controller.pause()
        assertFalse(Session.homeVisible)
        assertEquals(ListeningService::class.java.name, shadow.nextStoppedService.component?.className)
        controller.resume()
        assertTrue(Session.homeVisible)
        assertEquals(ListeningService::class.java.name, shadow.nextStartedService.component?.className)
    }

    @Test fun returningToDemandDisarmsWakeWord() {
        select(ListeningMode.ALWAYS)
        assertEquals(ListeningMode.ALWAYS, ListeningMode.read(activity))
        select(ListeningMode.DEMAND)
        controller.pause().resume()
        assertEquals(ListeningMode.DEMAND, ListeningMode.read(activity))
        assertNull(shadow.nextStartedService)
    }

    @Test fun lockedPhoneRejectsAssistantPanel() {
        val lock = activity.getSystemService(android.app.KeyguardManager::class.java)!!
        shadowOf(lock).setKeyguardLocked(true)
        val intent = Intent(Intent.ACTION_ASSIST).setClass(activity, AssistantPanel::class.java)
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, intent).create().get()
        assertTrue(panel.isFinishing)
        assertFalse(Session.panelVisible)
    }

    @Test fun cancelledRequestCannotRestartWhenPanelIsVisibleAgain() {
        val request = SingleRequest(activity) { fail("Unexpected recording") }
        request.cancel()
        Session.panelVisible = true
        try {
            assertEquals(TurnResult.Cancelled, request.run())
        } finally {
            Session.panelVisible = false
        }
    }

    @Test fun assistantWindowAtBottomRequestsClockWithoutUi() {
        val intent = Intent(Intent.ACTION_ASSIST).setClass(activity, AssistantPanel::class.java)
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, intent).create().get()
        assertFalse(panel.isFinishing)
        assertEquals(Gravity.BOTTOM, panel.window.attributes.gravity)
        panel.perform(Command.Timer(5)) {}
        val clock = shadowOf(panel).nextStartedActivity
        assertTrue(clock.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false))
        assertEquals(300, clock.getIntExtra(AlarmClock.EXTRA_LENGTH, 0))
    }
}
