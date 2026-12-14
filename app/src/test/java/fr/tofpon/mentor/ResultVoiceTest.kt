package fr.tofpon.mentor

import android.app.KeyguardManager
import android.content.Intent
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.time.Duration
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ResultVoiceTest {
    init { Session.results.cancel() }
    private val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
    private val prefs = home.getSharedPreferences("prefs", 0)

    @Test fun oldMuteIsRespectedUntilEachSwitchChanges() {
        prefs.edit().putBoolean("spoken", false).commit()
        assertFalse(prefs.voiceEnabled("responses"))
        assertFalse(prefs.voiceEnabled("confirmation"))
        prefs.edit().putBoolean("responses", true).commit()
        assertTrue(prefs.voiceEnabled("responses"))
        assertFalse(prefs.voiceEnabled("confirmation"))
        prefs.edit().putBoolean("confirmation", true).putBoolean("responses", false).commit()
        assertTrue(prefs.voiceEnabled("confirmation"))
        assertTrue(home.quickEnabled())
        val voice = ResultVoice { _, _, _ -> fail("Muted") }
        voice.announce(home, "Test", false)
        assertFalse(voice.active)
    }

    @Test fun alarmKeepsTheTimeWithoutClaimingClockSavedIt() {
        var result: ActionReport? = null
        home.perform(Command.Alarm(java.time.LocalTime.of(7, 30))) { result = it }
        assertEquals("Réveil à 7 heures 30 transmis à Horloge.", result?.speech)
    }

    @Test fun newDictationCancelsAnAnnouncementWaitingForTheMicrophone() {
        val spoken = CompletableFuture<String>()
        val voice = ResultVoice { _, text, _ -> spoken.complete(text) }
        synchronized(Session.recorder) {
            voice.announce(home, "Ancienne réponse", false)
            voice.cancel()
            assertFalse(voice.active)
        }
        voice.announce(home, "Nouvelle réponse", false)
        assertEquals("Nouvelle réponse", spoken.get(5, TimeUnit.SECONDS))
    }

    @Test fun resultsShareTheRecorderAndStopOnLock() {
        val spoken = CompletableFuture<Boolean>()
        val guard = shadowOf(home.getSystemService(KeyguardManager::class.java)!!)
        val voice = ResultVoice { _, _, allowed ->
            val holdsRecorder = Thread.holdsLock(Session.recorder) && allowed()
            guard.setKeyguardLocked(true)
            spoken.complete(holdsRecorder && !allowed())
        }
        synchronized(Session.recorder) {
            voice.announce(home, "Test", false)
            assertTrue(voice.active)
            assertFalse(spoken.isDone)
        }
        assertTrue(spoken.get(5, TimeUnit.SECONDS))
    }

    @Test fun lockedQuickTimerSpeaksOnceOnlyAfterDispatch() {
        shadowOf(home.getSystemService(KeyguardManager::class.java)!!).setKeyguardLocked(true)
        prefs.edit().putBoolean("lockDemand", true).putBoolean("confirmation", false).commit()
        ShadowTextToSpeech.addVoice(Voice("fr", Locale.FRANCE, 300, 200, false, emptySet()))
        val controller = Robolectric.buildActivity(AssistantPanel::class.java, Intent(Intent.ACTION_ASSIST)).setup()
        val main = shadowOf(Looper.getMainLooper())
        try {
            controller.get().submit(Command.Timer(5))
            assertFalse(Session.results.active)
            main.idleFor(Duration.ofMillis(600))
            assertNotNull(shadowOf(controller.get()).nextStartedActivity)
            controller.pause()
            repeat(500) {
                main.idle()
                val engine = ShadowTextToSpeech.getLastTextToSpeechInstance()
                if (engine != null) {
                    val tts = shadowOf(engine)
                    tts.onInitListener?.onInit(TextToSpeech.SUCCESS)
                    if (tts.lastSpokenText != null) {
                        assertEquals(listOf("Minuteur de 5 minutes transmis à Horloge."), tts.spokenTextList)
                        return
                    }
                }
                Thread.sleep(5)
            }
            fail("Réponse absente")
        } finally {
            Session.results.cancel()
            controller.destroy()
        }
    }

    @Test fun searchAndCalendarFormDoNotAnnouncePrivateDetailsOrACompletedSave() {
        val results = mutableListOf<ActionReport>()
        home.perform(Command.Search("confidentiel")) { results.add(it) }
        home.perform(Command.Meeting("confidentiel", java.time.LocalDate.now(), java.time.LocalTime.NOON)) { results.add(it) }
        assertEquals("Recherche envoyée au navigateur.", results[0].speech)
        assertTrue(results[1].speech.contains("Enregistre le rendez-vous"))
        assertFalse(results.any { it.speech.contains("confidentiel") })
    }
}
