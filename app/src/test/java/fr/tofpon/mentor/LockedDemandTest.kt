package fr.tofpon.mentor

import android.Manifest.permission.RECORD_AUDIO
import android.app.KeyguardManager
import android.content.Intent
import android.service.voice.VoiceInteractionSession
import android.os.Bundle
import android.os.Looper
import android.speech.SpeechRecognizer
import org.robolectric.shadows.ShadowSpeechRecognizer
import android.provider.AlarmClock
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LockedDemandTest {
    private val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
    private val prefs = home.getSharedPreferences("prefs", 0)
    private val assist = Intent(Intent.ACTION_ASSIST).setClass(home, AssistantPanel::class.java)

    init {
        shadowOf(home.application).grantPermissions(RECORD_AUDIO)
        shadowOf(home.getSystemService(KeyguardManager::class.java)!!).setKeyguardLocked(true)
        prefs.edit().putBoolean("lockDemand", true).commit()
    }

    @Test fun optingInDoesNotEnableBackgroundListening() {
        assertFalse(home.canListen())
        assertTrue(home.canListen(true))
        for (mode in listOf(ListeningMode.ALWAYS, ListeningMode.HYBRID)) {
            prefs.edit().putString("mode", mode.name).commit()
            assertFalse(home.canListen(true))
            assertTrue(Robolectric.buildActivity(AssistantPanel::class.java, assist).create().get().isFinishing)
        }
    }

    @Test fun externalAssistWaitsForTapAndRefusesPrivateActions() {
        prefs.edit().putBoolean("lockUnspecifiedSession", true).commit()
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, assist).setup().get()
        assertFalse(panel.isFinishing)
        assertFalse(Session.panelVisible)
        panel.submit(Command.Search("confidentiel"))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertNull(shadowOf(panel).nextStartedActivity)
        assertFalse(Command.Dial("Jean").lockSafe)
        assertFalse(Command.App("Messages").lockSafe)
        assertTrue(Command.Torch(true).lockSafe)
    }

    @Test fun privateTileStartsOneLocalDictationOverKeyguard() {
        assertHandsFreeAlarm(TilePanel::class.java,
            Intent(home, TilePanel::class.java).setAction(Intent.ACTION_ASSIST))
    }

    @Test fun systemGestureStartsOneLocalDictationOverKeyguard() {
        var target: Intent? = null
        val flags = VoiceInteractionSession.SHOW_SOURCE_ASSIST_GESTURE or
            VoiceInteractionSession.SHOW_WITH_ASSIST or VoiceInteractionSession.SHOW_WITH_SCREENSHOT
        home.openSystemPanel(false, flags) { target = it }
        val intent = requireNotNull(target)
        assertEquals(LockedVoicePanel::class.java.name, intent.component?.className)
        assertNull(intent.extras)
        assertHandsFreeAlarm(LockedVoicePanel::class.java, intent)
    }

    @Test fun pixelLockedSession263StartsDictationWithoutCompatibilityOption() {
        var target: Intent? = null
        home.openSystemPanel(false, 263) { target = it }
        val intent = requireNotNull(target)
        assertEquals(LockedVoicePanel::class.java.name, intent.component?.className)
        assertHandsFreeAlarm(LockedVoicePanel::class.java, intent)
    }

    @Test fun physicalButtonStartsDictationWithoutCompatibilityOption() {
        var target: Intent? = null
        home.openSystemPanel(false, VoiceInteractionSession.SHOW_SOURCE_PUSH_TO_TALK) { target = it }
        val intent = requireNotNull(target)
        assertEquals(LockedVoicePanel::class.java.name, intent.component?.className)
        assertHandsFreeAlarm(LockedVoicePanel::class.java, intent)
    }

    private fun <T : AssistantPanel> assertHandsFreeAlarm(type: Class<T>, intent: Intent) {
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        val controller = Robolectric.buildActivity(type, intent).setup()
        val main = shadowOf(Looper.getMainLooper())
        fun waitUntil(condition: () -> Boolean) {
            repeat(500) {
                main.idle()
                if (condition()) return
                Thread.sleep(5)
            }
            fail("Dictée ou lancement absent")
        }
        try {
            waitUntil { ShadowSpeechRecognizer.getLatestSpeechRecognizer() != null }
            val speech = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
            speech.triggerOnReadyForSpeech(Bundle())
            speech.triggerOnResults(Bundle().apply {
                putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf("réveil à 7h30"))
            })
            val panel = shadowOf(controller.get())
            waitUntil {
                main.idleFor(Duration.ofMillis(100))
                panel.peekNextStartedActivity() != null
            }
            val alarm = panel.nextStartedActivity
            assertEquals(AlarmClock.ACTION_SET_ALARM, alarm.action)
            assertEquals(7, alarm.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
            assertEquals(30, alarm.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
            assertNull(panel.nextStartedActivity)
        } finally {
            controller.pause().destroy()
        }
    }

    @Test fun weatherWaitsForAndroidUnlockThenOpensOnce() {
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        val controller = Robolectric.buildActivity(LockedVoicePanel::class.java, assist).setup()
        val panel = controller.get()
        val main = shadowOf(Looper.getMainLooper())
        fun waitUntil(condition: () -> Boolean) {
            repeat(500) {
                main.idle()
                if (condition()) return
                Thread.sleep(5)
            }
            fail("Dictée météo ou déverrouillage absent")
        }
        waitUntil { ShadowSpeechRecognizer.getLatestSpeechRecognizer() != null }
        val speech = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        speech.triggerOnReadyForSpeech(Bundle())
        speech.triggerOnResults(Bundle().apply {
            putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf("Météo pour Brest"))
        })
        waitUntil { !Session.panelVisible }
        main.idleFor(Duration.ofSeconds(1))
        assertNull(shadowOf(panel).nextStartedActivity)
        shadowOf(panel.getSystemService(KeyguardManager::class.java)!!).setKeyguardLocked(false)
        main.idleFor(Duration.ofSeconds(1))
        assertEquals("météo brest", shadowOf(panel).nextStartedActivity?.data?.getQueryParameter("q"))
        assertNull(shadowOf(panel).nextStartedActivity)
    }

    @Test fun cancelledUnlockDoesNotRunWeatherOnLaterUnlock() {
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, assist).setup().get()
        val guard = shadowOf(panel.getSystemService(KeyguardManager::class.java)!!)
        panel.submit(Command.Weather("brest"))
        guard.setKeyguardLocked(true) // Robolectric cancels the pending dismissal
        assertTrue(panel.isFinishing)
        guard.setKeyguardLocked(false)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertNull(shadowOf(panel).nextStartedActivity)
    }

    @Test fun lockingAgainBeforeDispatchCancelsWeather() {
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, assist).setup().get()
        val guard = shadowOf(panel.getSystemService(KeyguardManager::class.java)!!)
        panel.submit(Command.Weather("brest"))
        guard.setKeyguardLocked(false)
        guard.setKeyguardLocked(true)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertNull(shadowOf(panel).nextStartedActivity)
    }

    @Test fun timerIsSentToClockWhileLocked() {
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, assist).setup().get()
        panel.submit(Command.Timer(3))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600))
        val intent = shadowOf(panel).nextStartedActivity
        assertEquals(AlarmClock.ACTION_SET_TIMER, intent.action)
        assertEquals(180, intent.getIntExtra(AlarmClock.EXTRA_LENGTH, -1))
    }

    @Test fun disablingDuringDelayCancelsClock() {
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, assist).setup().get()
        panel.submit(Command.Timer(3))
        prefs.edit().putBoolean("lockDemand", false).commit()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600))
        assertNull(shadowOf(panel).nextStartedActivity)
    }
}
