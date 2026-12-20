package fr.tofpon.mentor

import android.app.Notification
import android.os.Process
import android.service.notification.StatusBarNotification
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BoardTest {
    @Test fun createBoardFromSettings() {
        val home = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
        fun click(label: String) {
            val root = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
            val matches = arrayListOf<android.view.View>()
            root.findViewsWithText(matches, label, android.view.View.FIND_VIEWS_WITH_TEXT)
            matches.single().performClick()
        }
        home.get().boardsMenu()
        click("Créer un tableau")
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        fun input(view: android.view.View): android.widget.EditText? = when (view) {
            is android.widget.EditText -> view
            is android.view.ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { input(view.getChildAt(it)) }
            else -> null
        }
        input(dialog.window!!.decorView)!!.setText("Ma petite pause")
        click("Batterie")
        click("Enregistrer")
        val saved = Boards(app).all().single { it.phrases.first() == "Ma petite pause" }
        assertEquals(listOf(Block.EVENTS,Block.BATTERY), saved.blocks)
        org.robolectric.shadows.ShadowDialog.getLatestDialog().cancel()
        home.pause().destroy()
    }

    private val app = RuntimeEnvironment.getApplication()
    @Test fun deleteRequiresAnotherTapAndCancelKeepsNote() {
        val notes = Notes(app)
        notes.save("Courses")
        val item = notes.all().single()
        val home = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
        PanelRequest.open(home.get(), Command.Board("notes"))
        val intent = org.robolectric.Shadows.shadowOf(home.get()).nextStartedActivity
        home.pause()
        val panel = org.robolectric.Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        fun tap(action: String) {
            val root = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
            val matches = arrayListOf<android.view.View>()
            root.findViewsWithText(matches, action, android.view.View.FIND_VIEWS_WITH_TEXT)
            matches.filterIsInstance<android.widget.Button>().single().performClick()
        }
        panel.get().editNote(item, { true }) {}
        tap("Supprimer")
        tap("Annuler")
        assertEquals(item, notes.all().single())
        panel.get().editNote(item, { true }) {}
        tap("Supprimer")
        assertEquals(item, notes.all().single())
        tap("Supprimer")
        assertTrue(notes.all().isEmpty())
        panel.pause().destroy()
        home.destroy()
    }

    @Test fun noteTextIsLocalAndNeverExecutesItsContents() {
        for (prefix in listOf("Note", "Prends une note :", "Ajoute une note,")) {
            val command = app.parseRequest("$prefix appelle Paul") as Command.AddNote
            assertEquals("appelle Paul", command.body)
            assertFalse(command.lockSafe)
        }
        val home = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
        PanelRequest.open(home.get(), Commands.parse("Note appelle Paul")!!)
        val intent = org.robolectric.Shadows.shadowOf(home.get()).nextStartedActivity
        home.pause()
        val panel = org.robolectric.Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("appelle Paul", Notes(app).all().single().body)
        assertNull(org.robolectric.Shadows.shadowOf(panel.get()).nextStartedActivity)
        panel.pause().destroy()
        home.destroy()
    }

    @Test fun notesRemainSeparateAndMultiline() {
        val notes = Notes(app)
        notes.save("Courses")
        val item = notes.all().single()
        notes.save("À faire")
        notes.save("Pain\nThé", item)
        val saved = Notes(app).all().first { it.id == item.id }
        assertEquals("Pain\nThé", saved.body)
        notes.delete(saved)
        assertEquals("À faire", notes.all().single().body)
    }

    @Test fun notificationSourcesAreIndependent() {
        val prefs = Boards(app).prefs
        prefs.edit().putStringSet(Block.NOTICES.sourceKey, setOf("chat")).apply()
        assertTrue(prefs.getStringSet(Block.MAIL.sourceKey, emptySet())!!.isEmpty())
    }

    @Test fun exactLocalRequestsAndLegacyWidgets() {
        for (phrase in listOf("Mon agenda", "Montre-moi mon agenda !", "Mes rendez-vous", "Mes anniversaires",
            "Mes notes", "Mes notifications", "Notifications récentes", "Derniers mails notifiés",
            "Mon tableau de bord", "Mes mails", "Mes derniers mails", "Qu’est-ce que j’ai cette semaine ?")) {
            val command = app.parseRequest(phrase)
            assertTrue("$phrase -> $command", command is Command.Board && command.quick && !command.lockSafe)
        }
        assertEquals(90, (app.parseRequest("Mon agenda sur 90 jours") as Command.Board).days)
        assertFalse(app.parseRequest("Mes mails et appelle Paul") is Command.Board)
        assertTrue(app.parseRequest("Cherche mon agenda") is Command.Search)
        WidgetStore(app).save(WidgetSettings(101, listOf("Mon agenda")))
        assertEquals(101, (app.parseRequest("Mon agenda") as Command.Widget).id)
    }

    @Test fun customOrderAndSettingsPersist() {
        val boards = Boards(app)
        val spec = BoardSpec("test", listOf("Mon café du matin"), listOf(Block.NOTICES,Block.MAIL,Block.NOTES,Block.BATTERY), 30, 60, 3, 40)
        boards.save(spec)
        assertEquals(spec, Boards(app).all().single { it.id == "test" })
        assertEquals("test", (app.parseRequest("Mon cafe du matin !") as Command.Board).id)
        boards.remove(spec.id)
        assertFalse(app.parseRequest("Mon café du matin") is Command.Board)
        assertNull(BoardSpec.decode("test", "invalid"))
    }

    @Test fun onlyAllowedActiveMailAndNoDuplicateSummary() {
        fun notice(pkg: String, id: Int, flags: Int = 0): StatusBarNotification {
            val n = Notification.Builder(app, "mail").setGroup("inbox").setContentTitle("Message $id").build()
            n.flags = n.flags or flags
            return StatusBarNotification(pkg,pkg,id,null,1,1,0,n,Process.myUserHandle(),id.toLong())
        }
        val notices = listOf(notice("mail",1), notice("excluded",2), notice("mail",3),
            notice("mail",4,Notification.FLAG_GROUP_SUMMARY), notice("mail",5,Notification.FLAG_ONGOING_EVENT),
            notice("mail",6).apply { notification.visibility = Notification.VISIBILITY_SECRET })
        assertTrue(NoticeListener.notices(app, emptySet(), notices).isEmpty())
        assertEquals(listOf("Message 3","Message 1"), NoticeListener.notices(app, setOf("mail"), notices).map { it.title })
        assertNull(NoticeListener.snapshot(app, emptySet()))
    }
}
