package fr.tofpon.mentor

import android.app.role.RoleManager
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ViewFlipper
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AssistantButtonTest {
    private val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    private val activity = controller.get()
    private val roles = shadowOf(activity.getSystemService(RoleManager::class.java)!!)

    private fun button(text: String): Button {
        val buttons = arrayListOf<View>()
        activity.window.decorView.findViewsWithText(buttons, text, View.FIND_VIEWS_WITH_TEXT)
        return buttons.filterIsInstance<Button>().single()
    }

    private fun assistantButton(): Button {
        val settings = arrayListOf<View>()
        activity.window.decorView.findViewsWithText(settings, "Préférences", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
        settings.single().performClick()
        return button("Assistant par défaut")
    }

    @Test fun examplesPrefillHomeWithoutExecuting() {
        val input = activity.findViewById<EditText>(android.R.id.edit)
        val screens = activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as ViewFlipper
        button("Exemples de commandes").performClick()
        assertEquals(2, screens.displayedChild)
        button("Réveil à six heures quinze").performClick()
        assertEquals(0, screens.displayedChild)
        assertEquals("Réveil à six heures quinze", input.text.toString())
        assertNull(shadowOf(activity).nextStartedActivity)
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
