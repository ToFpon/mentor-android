package fr.tofpon.mentor

import android.Manifest.permission.*
import android.app.NotificationManager
import android.content.*
import android.database.*
import android.net.Uri
import android.os.*
import android.provider.CalendarContract
import android.speech.SpeechRecognizer
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.*
import java.time.*

/** What the user said or typed is kept, and a silent failure is told. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NothingLostTest {
    private val main = shadowOf(Looper.getMainLooper())
    private val app get() = RuntimeEnvironment.getApplication()

    // An open panel stays in Session, shared by every test of the process.
    private val opened = mutableListOf<ActivityController<*>>()
    private fun <T : android.app.Activity> ActivityController<T>.closedAfter() = also { opened.add(it) }
    @After fun close() = opened.asReversed().forEach { if (!it.get().isDestroyed) it.pause().destroy() }

    private fun waitFor(condition: () -> Boolean) {
        repeat(1000) {
            main.idle()
            if (condition()) return
            Thread.sleep(5)
        }
        fail("Nothing happened")
    }

    private fun shows(root: View, text: String) = arrayListOf<View>().also {
        root.findViewsWithText(it, text, View.FIND_VIEWS_WITH_TEXT)
    }.isNotEmpty()

    private fun <T : View> all(root: View, type: Class<T>): List<T> =
        (if (type.isInstance(root)) listOf(type.cast(root)!!) else emptyList()) +
            ((root as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it), type) } }.orEmpty())

    // --- Long dictation ---

    private val spoken = ("note penser à acheter du pain du lait des œufs de la farine et rappeler le plombier " +
        "avant jeudi parce que la fuite recommence sous l’évier de la cuisine").split(" ")

    private fun results(text: String) = Bundle().apply {
        putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text))
    }

    /** Words arrive for [seconds], one partial result per second. */
    private fun dictate(words: List<String>, seconds: Int): Pair<AssistantPanel, ShadowSpeechRecognizer> {
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        shadowOf(app).grantPermissions(RECORD_AUDIO)
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, Intent(Intent.ACTION_ASSIST)).setup().closedAfter().get()
        waitFor { ShadowSpeechRecognizer.getLatestSpeechRecognizer() != null }
        val speech = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        speech.triggerOnReadyForSpeech(Bundle())
        for (i in 1..seconds) {
            speech.triggerOnPartialResults(results(words.take(i + 1).joinToString(" ")))
            advance(1)
        }
        return panel to speech
    }

    // The worker polls the simulated clock every 50 ms of real time.
    private fun advance(seconds: Int) = repeat(seconds) {
        main.idleFor(Duration.ofSeconds(1))
        Thread.sleep(120)
        main.idle()
    }

    @Test fun noteLongerThanTwelveSecondsIsSaved() {
        val (_, speech) = dictate(spoken, 20)
        speech.triggerOnResults(results(spoken.joinToString(" ")))
        waitFor { Notes(app).all().isNotEmpty() }
        assertEquals(spoken.drop(1).joinToString(" "), Notes(app).all().single().body)
    }

    @Test fun noteWithoutFinalResultIsShownAndNotSaved() {
        val (panel, _) = dictate(spoken, 14)
        advance(9)
        waitFor { shows(panel.window.decorView, "Dictée interrompue") }
        assertEquals(spoken.take(15).joinToString(" "),
            all(panel.window.decorView, EditText::class.java).single().text.toString())
        assertFalse(panel.isFinishing)
        assertTrue(Notes(app).all().isEmpty())
    }

    @Test fun aConversationStillEndsAfterTwelveSeconds() {
        val (panel, _) = dictate(List(30) { "blabla" + it }, 14)
        waitFor { panel.isFinishing }
    }

    // --- Note being typed ---

    private class Editing(val panel: ActivityController<AssistantPanel>, val note: Note?, val dialog: android.app.Dialog)

    private fun edit(note: Note?): Editing {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup().closedAfter()
        PanelRequest.open(home.get(), Command.Board("notes"))
        val intent = shadowOf(home.get()).nextStartedActivity
        home.pause()
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup().closedAfter()
        waitFor { shows(panel.get().window.decorView, "Nouvelle note") }
        panel.get().editNote(note, { true }, {})
        main.idle()
        return Editing(panel, note, ShadowDialog.getLatestDialog())
    }

    private val Editing.field get() = all(dialog.window!!.decorView, EditText::class.java).single()
    private fun Editing.touch(label: String) {
        all(dialog.window!!.decorView, android.widget.Button::class.java).single { it.text == label }.performClick()
        main.idle()
    }

    private fun shoppingList(): Note {
        Notes(app).save("Courses")
        return Notes(app).all().single()
    }

    @Test fun typedTextSurvivesACallOrAnotherApp() {
        val first = edit(shoppingList())
        first.field.setText("Courses\npain\nlait")
        first.panel.pause().stop().destroy()
        assertEquals("Courses", Notes(app).all().single().body)
        val again = edit(first.note)
        assertEquals("Courses\npain\nlait", again.field.text.toString())
        again.touch("Enregistrer")
        assertEquals("Courses\npain\nlait", Notes(app).all().single().body)
        assertNull(Notes(app).draft(first.note))
    }

    @Test fun touchingOutsideKeepsTheDraftAndCancelDropsIt() {
        val first = edit(null)
        first.field.setText("Une idée")
        first.dialog.cancel()
        main.idle()
        assertTrue(Notes(app).all().isEmpty())
        val again = edit(null)
        assertEquals("Une idée", again.field.text.toString())
        again.touch("Annuler")
        assertNull(Notes(app).draft(null))
        assertTrue(Notes(app).all().isEmpty())
    }

    // --- Appointment reminder ---

    private fun save(refuseReminder: Boolean): Pair<List<Pair<String, ContentValues>>, AssistantPanel> {
        val written = java.util.Collections.synchronizedList(mutableListOf<Pair<String, ContentValues>>())
        ShadowContentResolver.registerProviderInternal(CalendarContract.AUTHORITY, object : ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri): String? = null
            override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor =
                MatrixCursor(p).apply { addRow(arrayOf<Any>(1L, "Perso", "moi")) }
            override fun insert(uri: Uri, values: ContentValues?): Uri {
                val table = uri.pathSegments.first()
                if (refuseReminder && table == "reminders") throw IllegalArgumentException("refused")
                written.add(table to values!!)
                return ContentUris.withAppendedId(uri, 7)
            }
            override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
            override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
        })
        shadowOf(app).grantPermissions(READ_CALENDAR, WRITE_CALENDAR)
        val home = Robolectric.buildActivity(MainActivity::class.java).setup().closedAfter()
        PanelRequest.open(home.get(), Commands.parse("Rendez-vous dentiste demain à 15 h")!!)
        val intent = shadowOf(home.get()).nextStartedActivity
        home.pause()
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup().closedAfter().get()
        waitFor { shows(panel.window.decorView, "Ajouté à") }
        return written.toList() to panel
    }

    @Test fun appointmentGetsAReminder() {
        val (written, panel) = save(refuseReminder = false)
        assertEquals(listOf("events", "reminders"), written.map { it.first })
        val reminder = written.last().second
        assertEquals(7L, reminder.getAsLong(CalendarContract.Reminders.EVENT_ID))
        assertEquals(30, reminder.getAsInteger(CalendarContract.Reminders.MINUTES))
        assertTrue(shows(panel.window.decorView, "Rappel 30 min avant"))
    }

    @Test fun refusedReminderKeepsTheAppointmentAndSaysSo() {
        val (written, panel) = save(refuseReminder = true)
        assertEquals(listOf("events"), written.map { it.first })
        assertTrue(shows(panel.window.decorView, "Sans rappel"))
    }

    // --- Numbers ---

    @Test fun numbersOpenTheDialerWithoutContactsAndNeverCall() {
        for ((text, number) in listOf("Appelle le 15" to "15", "Appelle le 112" to "112", "Appelle les pompiers" to "18",
            "Appelle le SAMU" to "15", "Appelle le dix-huit" to "18", "Appelle le 02 99 00 00 01" to "0299000001",
            "Appelle le +33 2 99 00 00 01" to "+33299000001")) {
            val command = Commands.parse(text)!!
            assertTrue(text, command.quick)
            val home = Robolectric.buildActivity(MainActivity::class.java).setup().closedAfter().get()
            var told = ""
            home.perform(command) { told = it.text }
            val intent = shadowOf(home).nextStartedActivity
            assertEquals(text, Intent.ACTION_DIAL, intent.action)
            assertEquals(text, Uri.fromParts("tel", number, null), intent.data)
            assertEquals("À toi de lancer l’appel.", told)
        }
        for (text in listOf("Appelle Paul", "Appelle Police municipale", "Appelle Paul 2", "Appelle 15 amis")) {
            val command = Commands.parse(text) as Command.Dial
            assertNull(text, command.number)
            assertFalse(text, command.quick)
        }
    }

    // --- Permanent listening ---

    @Test fun permanentListeningSaysThatItStopped() {
        app.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putString("mode", "ALWAYS").apply()
        val service = Robolectric.buildService(ListeningService::class.java).create()
        // The voice model cannot be loaded in this test, as on a damaged installation.
        service.get().onStartCommand(Intent(), 0, 1)
        waitFor { shadowOf(service.get()).isStoppedBySelf }
        service.destroy()
        val notices = shadowOf(app.getSystemService(NotificationManager::class.java))
        val told = notices.getNotification(3)
        assertNotNull(told)
        assertEquals("Mentor n’écoute plus", told.extras.getString(android.app.Notification.EXTRA_TITLE))
    }
}
