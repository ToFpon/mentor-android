package fr.tofpon.mentor

import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.provider.AlarmClock
import android.speech.SpeechRecognizer
import android.view.View
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSpeechRecognizer
import java.time.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PanelRequestTest {
    @Test fun alarmAcrossMidnightAndShortDelay() {
        val now = ZonedDateTime.parse("2026-12-13T23:15:00+01:00[Europe/Paris]")
        assertEquals("Réveil à 07:30\nDans 8 h 15 min", Command.Alarm(LocalTime.of(7,30)).panelText(now))
        assertEquals("Dans moins d’une minute", alarmDelay(LocalTime.of(23,16), now.plusSeconds(5)))
        assertEquals("Dans 24 h", alarmDelay(now.toLocalTime(), now))
        assertTrue(Command.Timer(60).panelText(now).endsWith("00:15"))
    }

    @Test fun springTimeChange() {
        val now = ZonedDateTime.parse("2026-03-29T01:30:00+01:00[Europe/Paris]")
        assertEquals("Dans 1 h", alarmDelay(LocalTime.of(3,30), now))
    }

    @Test fun homeInBackgroundAndClockTakingFocusDoNotLoseOrRepeatAlarm() {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        home.pause().stop()
        val command = Command.Alarm(LocalTime.of(7,30))
        Session.takeResult = { token ->
            if (token == "once") { Session.takeResult = null; TurnResult.Accepted(command) } else null
        }
        val intent = PanelRequest.intent(home.get(), "once")
        val controller = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        val panel = controller.get()
        val main = shadowOf(Looper.getMainLooper())
        main.idleFor(Duration.ofMillis(600))
        val clock = shadowOf(panel).nextStartedActivity
        assertEquals(AlarmClock.ACTION_SET_ALARM, clock.action)
        assertEquals(7, clock.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(30, clock.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
        assertNull(PanelRequest.take(intent))
        controller.pause()
        main.idleFor(Duration.ofSeconds(10))
        controller.resume()
        main.idleFor(Duration.ofSeconds(5))
        assertFalse(panel.isFinishing)
        assertNull(shadowOf(panel).nextStartedActivity)
        val matches = arrayListOf<View>()
        panel.window.decorView.findViewsWithText(matches,"Réveil à 07:30",View.FIND_VIEWS_WITH_TEXT)
        assertTrue(matches.single().isShown)
        main.idleFor(Duration.ofSeconds(4))
        assertTrue(panel.isFinishing)
        controller.pause().destroy()
    }

    @Test fun arbitraryIntentCannotExecuteACommand() {
        val intent = Intent(PanelRequest.ACTION).putExtra("confirmed", "réveil à sept heures")
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, intent).create().get()
        assertTrue(panel.isFinishing)
        assertNull(shadowOf(panel).nextStartedActivity)
    }

    @Test fun deviceTextAndConfidence() {
        val result = Bundle().apply {
            putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf("Mets un réveil à 7 h 30."))
        }
        assertNull(result.dictation()!!.confidence)
        result.putFloatArray(SpeechRecognizer.CONFIDENCE_SCORES,floatArrayOf(0.94f))
        val input = result.dictation()!!
        assertEquals(0.94, input.confidence!!, 0.001)
        assertEquals(LocalTime.of(7,30), (Commands.parse(input.text) as Command.Alarm).time)
        result.putFloatArray(SpeechRecognizer.CONFIDENCE_SCORES,floatArrayOf(-1f))
        assertNull(result.dictation()!!.confidence)
    }

    private fun waitFor(condition: () -> Boolean) {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(5)
        }
        fail("No callback from the local recognizer")
    }

    @Test fun deviceUnavailableReportsFailure() {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(false)
        var fallback = false
        val device = DeviceSpeech(home, {}, { fail("Unexpected command") }, { fallback = true })
        device.start()
        waitFor { fallback }
        assertNull(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
    }

    @Test fun deviceUsesFrenchOfflineAndOnlyFinalText() {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        var submitted: Dictation? = null
        val device = DeviceSpeech(home, {}, { submitted = it }, { fail("Unexpected fallback") })
        device.start()
        waitFor { ShadowSpeechRecognizer.getLatestSpeechRecognizer() != null }
        val speech = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        val intent = speech.lastRecognizerIntent
        assertEquals("fr-FR", intent.getStringExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE))
        assertTrue(intent.getBooleanExtra(android.speech.RecognizerIntent.EXTRA_PREFER_OFFLINE, false))
        speech.triggerOnReadyForSpeech(Bundle())
        val result = Bundle().apply {
            putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION,arrayListOf("Réveil à 7h"))
        }
        speech.triggerOnPartialResults(result)
        assertNull(submitted)
        result.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION,arrayListOf("Réveil à 7h30"))
        speech.triggerOnResults(result)
        assertEquals("Réveil à 7h30", submitted?.text)
        assertTrue(speech.isDestroyed)
    }

    @Test fun devicePartialAndCancelledResultsAreNeverExecuted() {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val result = Bundle().apply {
            putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION,arrayListOf("Réveil à 07:30"))
        }
        val device = DeviceSpeech(home, {}, { fail("Unexpected command") }, { fail("Unexpected fallback") })
        device.onPartialResults(result)
        device.close()
        device.onResults(result)
        device.onError(SpeechRecognizer.ERROR_CLIENT)
    }
}
