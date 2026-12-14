package fr.tofpon.mentor

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VioletGlassTest {
    @Test fun chosenNameAndSmallCloseIconWithFullTouchTarget() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("prefs", Context.MODE_PRIVATE)
        for (name in listOf("Mentor", "Lola", "Athéna")) {
            prefs.edit().putString("name", name).commit()
            val controller = Robolectric.buildActivity(AssistantPanel::class.java, Intent(Intent.ACTION_ASSIST)).create()
            val panel = controller.get()
            val views = arrayListOf<View>()
            panel.window.decorView.findViewsWithText(views, name, View.FIND_VIEWS_WITH_TEXT)
            assertEquals(name, (views.single() as TextView).text.toString())
            views.clear()
            panel.window.decorView.findViewsWithText(views, "Fermer", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
            val close = views.single() as ImageButton
            assertEquals(panel.px(48), close.layoutParams.width)
            assertEquals(panel.px(48), close.layoutParams.height)
            assertTrue(close.drawable.intrinsicWidth <= panel.px(17))
            close.performClick()
            assertTrue(panel.isFinishing)
            controller.destroy()
        }
    }

    @Test fun clockCheckAppearsOnlyAfterHandoff() {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        PanelRequest.open(home.get(), Command.Alarm(LocalTime.of(7,30)))
        val intent = shadowOf(home.get()).nextStartedActivity
        home.pause()
        val controller = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup()
        val panel = controller.get()
        val main = shadowOf(Looper.getMainLooper())
        main.idle()
        fun shown(label: String): Boolean {
            val views = arrayListOf<View>()
            panel.window.decorView.findViewsWithText(views, label, View.FIND_VIEWS_WITH_TEXT)
            return views.any { it.isShown && (it as TextView).text.toString() == label }
        }
        assertTrue(shown("07:30"))
        assertFalse(shown("✓"))
        main.idleFor(Duration.ofMillis(600))
        assertTrue(shown("✓"))
        assertTrue(shown("Transmis à Horloge"))
        controller.pause().destroy()
    }
}
