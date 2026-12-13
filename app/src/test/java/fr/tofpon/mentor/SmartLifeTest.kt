package fr.tofpon.mentor

import android.app.KeyguardManager
import android.widget.EditText
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SmartLifeTest {
    private val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()

    @Test fun onlyExplicitCommandsWithConfirmation() {
        for (text in listOf("Smart Life salon", "active SmartLife salon", "lance Smart Life salon")) {
            val command = Commands.parse(text) as Command.Scene
            assertEquals("salon", command.name)
            assertFalse(command.quick)
            assertFalse(command.lockSafe)
            assertNull(SmartLife.signal(home, command))
            assertTrue(Dialogue.prompt(command).contains("salon"))
        }
        assertTrue(Commands.parse("ouvre Smart Life") is Command.App)
    }

    @Test fun relayIsScopedAndHasNoTranscript() {
        val scene = Command.Scene("soirée calme")
        val key = SmartLife.key(" Soirée   calme ")
        val prefs = home.getSharedPreferences("prefs", 0)
        prefs.edit().putString(key, "fr.tofpon.mentor.SCENE_123").commit()
        val intent = SmartLife.signal(home, scene)!!
        assertEquals("com.arlosoft.macrodroid", intent.`package`)
        assertEquals("fr.tofpon.mentor.SCENE_123", intent.action)
        assertNull(intent.extras)
        assertNull(intent.data)
        assertTrue(SmartLife.send(home, scene).contains("absent"))
        assertNull(SmartLife.signal(home, Command.Scene("soirée")))
        val lock = shadowOf(home.getSystemService(KeyguardManager::class.java)!!)
        lock.setKeyguardLocked(true)
        assertNull(SmartLife.signal(home, scene))
        lock.setKeyguardLocked(false)
        prefs.edit().remove(key).commit()
        assertNull(SmartLife.signal(home, scene))
    }

    @Test fun addingSceneCreatesOpaqueAction() {
        val body = android.widget.LinearLayout(home)
        SmartLife.settings(home, body)
        (body.getChildAt(0) as EditText).setText("Salon")
        body.getChildAt(1).performClick()
        val action = SmartLife.signal(home, Command.Scene("salon"))!!.action!!
        assertTrue(action.matches(Regex("fr[.]tofpon[.]mentor[.]SCENE_[a-f0-9]{32}")))
    }
}
