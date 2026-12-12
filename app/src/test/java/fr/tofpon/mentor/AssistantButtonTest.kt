package fr.tofpon.mentor

import android.app.Activity
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.DialogInterface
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
import org.robolectric.shadows.ShadowAlertDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class AssistantButtonTest {
    private val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
    private val roles = shadowOf(activity.getSystemService(RoleManager::class.java)!!)

    private fun open(): AlertDialog {
        val buttons = arrayListOf<View>()
        activity.window.decorView.findViewsWithText(buttons, "Assistant par défaut", View.FIND_VIEWS_WITH_TEXT)
        assertTrue(buttons.filterIsInstance<Button>().single().performClick())
        return ShadowAlertDialog.getLatestAlertDialog().also { assertTrue(it.isShowing) }
    }

    @Test fun settingsWorkWithoutRoleDialog() {
        open().getButton(DialogInterface.BUTTON_NEUTRAL).performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, shadowOf(activity).nextStartedActivity.action)
    }

    @Test fun cancelledSystemPickerOffersSettings() {
        roles.addAvailableRole(RoleManager.ROLE_ASSISTANT)
        open().getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val request = shadowOf(activity).nextStartedActivityForResult
        assertTrue(request.requestCode >= 0)
        shadowOf(activity).receiveResult(request.intent, Activity.RESULT_CANCELED, null)
        val fallback = ShadowAlertDialog.getLatestAlertDialog()
        assertTrue(fallback.isShowing)
        fallback.getButton(DialogInterface.BUTTON_NEUTRAL).performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, shadowOf(activity).nextStartedActivity.action)
    }
}
