package fr.tofpon.mentor

import android.app.role.RoleManager
import android.provider.Settings
import android.view.View
import android.widget.Button
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class AssistantButtonTest {
    private val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    private val activity = controller.get()
    private val roles = shadowOf(activity.getSystemService(RoleManager::class.java)!!)

    private fun assistantButton(): Button {
        val buttons = arrayListOf<View>()
        activity.window.decorView.findViewsWithText(buttons, "Assistant par défaut", View.FIND_VIEWS_WITH_TEXT)
        return buttons.filterIsInstance<Button>().single()
    }

    @Test fun directSettingsEvenWhenRolePickerAdvertised() {
        roles.addAvailableRole(RoleManager.ROLE_ASSISTANT)
        assertTrue(assistantButton().performClick())
        assertEquals(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, shadowOf(activity).nextStartedActivity.action)
    }

    @Test fun statusTracksSelectionAndRemovalOnReturn() {
        val button = assistantButton()
        assertEquals("Assistant par défaut", button.text.toString())
        controller.pause()
        roles.addHeldRole(RoleManager.ROLE_ASSISTANT)
        controller.resume()
        assertEquals("Assistant par défaut · Mentor", button.text.toString())
        assertTrue(button.performClick())
        assertEquals(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, shadowOf(activity).nextStartedActivity.action)
        controller.pause()
        roles.removeHeldRole(RoleManager.ROLE_ASSISTANT)
        controller.resume()
        assertEquals("Assistant par défaut", button.text.toString())
    }
}
