package fr.tofpon.mentor

import android.app.PendingIntent
import android.content.Intent
import android.os.Looper
import android.provider.AlarmClock
import android.view.View
import android.widget.EditText
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackgroundReviewTest {
    private val main = shadowOf(Looper.getMainLooper())

    @Test fun alarmVariantsAndRejections() {
        for (text in listOf("alarme à 15h30", "Alarme à 15:30.", "Alarme, à 15 h 30",
            "Alarme à 15 heures 30 minutes", "Alarme 15H30", "Alarme : 15 h 30",
            "Lola, alarme à 15h30", "lola alarme à quinze heures trente")) {
            val command = Commands.parse(text.removeActivation("Lola"))
            assertTrue(text, command is Command.Alarm && command.quick)
            assertEquals(LocalTime.of(15, 30), (command as Command.Alarm).time)
        }
        for (text in listOf("pas d’alarme à 15h30", "alarme à 15h30 demain",
            "alarme à 15h30 ou 16h", "alarme à 15h80", "Lola, annule l’alarme à 15h30")) {
            // At 9 a.m. the next 15:30 is today: "demain" must not ring a day early.
            assertNull(text, Commands.parse(text.removeActivation("Lola"), now = LocalTime.of(9, 0)))
        }
    }

    private fun pending(result: TurnResult): Intent {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        home.pause().stop()
        Session.takeResult = { token ->
            if (token == "review") { Session.takeResult = null; result } else null
        }
        return PanelRequest.intent(home.get(), "review")
    }

    @Test fun notificationOpensManualReviewAndOneTapConfirms() {
        val result = TurnResult.Review("alarme à 15h30", "Commande à vérifier")
        val intent = pending(result)
        val service = Robolectric.buildService(ListeningService::class.java).create().get()
        val open = PendingIntent.getActivity(service, 2, intent, PendingIntent.FLAG_IMMUTABLE)
        val notification = service.pendingNotice(result, open)
        assertSame(open, notification.contentIntent)
        assertEquals("Touche pour confirmer la commande", result.notificationPrompt())
        val controller = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        val panel = controller.get()
        main.idle()
        assertNull(shadowOf(panel).nextStartedActivity)
        assertNull(PanelRequest.take(intent))
        val found = arrayListOf<View>()
        panel.window.decorView.findViewsWithText(found, "Confirmer", View.FIND_VIEWS_WITH_TEXT)
        found.single().performClick()
        main.idleFor(Duration.ofMillis(600))
        val clock = shadowOf(panel).nextStartedActivity
        assertEquals(AlarmClock.ACTION_SET_ALARM, clock.action)
        assertEquals(15, clock.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(30, clock.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
        assertNull(shadowOf(panel).nextStartedActivity)
        controller.pause().destroy()
    }

    @Test fun personalSearchNamesTheWebAndSendsOnlyAfterTheTap() {
        val text = "Quelle est ma prochaine réunion"
        val search = Commands.parse(text) as Command.Search
        val result = TurnResult.Review(text, search.reviewMessage())
        val controller = Robolectric.buildActivity(AssistantPanel::class.java, pending(result)).setup()
        val panel = controller.get()
        main.idle()
        assertNull(shadowOf(panel).nextStartedActivity)
        val found = arrayListOf<View>()
        panel.window.decorView.findViewsWithText(found, "Confirmer", View.FIND_VIEWS_WITH_TEXT)
        assertTrue(found.isEmpty())
        panel.window.decorView.findViewsWithText(found, "Rechercher sur le Web", View.FIND_VIEWS_WITH_TEXT)
        found.single().performClick()
        main.idleFor(Duration.ofMillis(1000)) // the browser opens 900 ms after the receipt
        assertEquals(text, shadowOf(panel).nextStartedActivity.data?.getQueryParameter("q"))
        assertNull(shadowOf(panel).nextStartedActivity)
        controller.pause().destroy()
    }

    @Test fun unknownCommandShowsEditableTextWithoutActing() {
        val result = TurnResult.Review("alarme à quinze ou seize", "Commande non reconnue. Corrige le texte.")
        assertEquals("Touche pour corriger la commande", result.notificationPrompt())
        val controller = Robolectric.buildActivity(AssistantPanel::class.java, pending(result)).setup()
        val panel = controller.get()
        main.idle()
        val found = arrayListOf<View>()
        panel.window.decorView.findViewsWithText(found, result.text, View.FIND_VIEWS_WITH_TEXT)
        assertTrue(found.single() is EditText)
        assertNull(shadowOf(panel).nextStartedActivity)
        controller.pause().destroy()
    }

    @Test fun alreadyAcceptedActionNeverAsksAgain() {
        val result = TurnResult.Accepted(Command.Alarm(LocalTime.of(15,30)))
        assertEquals("Touche pour lancer la commande", result.notificationPrompt())
        val controller = Robolectric.buildActivity(AssistantPanel::class.java, pending(result)).setup()
        main.idleFor(Duration.ofMillis(700))
        val shadow = shadowOf(controller.get())
        val clock = shadow.nextStartedActivity
        assertTrue(clock.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false))
        assertEquals(15, clock.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(30, clock.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
        assertNull(shadow.nextStartedActivity)
        controller.pause().destroy()
    }
}
