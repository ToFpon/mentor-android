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
    @Test fun exactLocalRequestsAndLegacyWidgets() {
        for (phrase in listOf("Mon agenda", "Montre-moi mon agenda !", "Mes rendez-vous", "Mes anniversaires",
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
        val spec = BoardSpec("test", listOf("Mon café du matin"), listOf(Block.MAIL,Block.BATTERY), 30, 60, 3, 40)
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
            notice("mail",4,Notification.FLAG_GROUP_SUMMARY), notice("mail",5,Notification.FLAG_ONGOING_EVENT))
        assertTrue(MailListener.notices(app, emptySet(), notices).isEmpty())
        assertEquals(listOf("Message 3","Message 1"), MailListener.notices(app, setOf("mail"), notices).map { it.title })
        assertNull(MailListener.snapshot(app, emptySet()))
    }
}
