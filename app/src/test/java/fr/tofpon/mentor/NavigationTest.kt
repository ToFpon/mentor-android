package fr.tofpon.mentor

import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.View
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
class NavigationTest {
    @Test fun destinationsAndAddresses() {
        for (text in listOf("naviguer vers Nantes", "navigue vers Saint-Malo", "trajet pour Lyon",
            "itinéraire vers Paris 15e", "guide-moi vers la gare", "emmène-moi à Rennes")) {
            assertTrue(text, (Commands.parse(text) as? Command.Navigate)?.quick == true)
        }
        for (text in listOf("Naviguer vers 34 rue du Potager à Lalaland.", "itinéraire vers la rue Pasteur",
            "trajet vers trente-quatre avenue Victor Hugo", "guide-moi vers 7 bis, bd de la Liberté",
            "emmène-moi au 8 chemin des Roses", "navigue vers Paris, rue de la Paix")) {
            assertTrue(text, (Commands.parse(text) as? Command.Navigate)?.quick == false)
        }
        assertNull(Commands.parse("ne navigue pas vers Lille"))
        assertNull(Commands.parse("naviguer vers"))
    }

    @Test fun implicitGeoIntentHasOneEncodedDestination() {
        val place = "34 rue de l'Été & des Fleurs + B #2"
        val target = Command.Navigate(place).toIntent()
        assertEquals(Intent.ACTION_VIEW, target.action)
        assertNull(target.component)
        assertNull(target.`package`)
        assertEquals("geo:0,0?q=" + Uri.encode(place), target.dataString)
    }

    @Test fun addressCanBeCorrectedBeforeSingleDispatch() {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val field = home.findViewById<EditText>(android.R.id.edit)
        field.setText("Naviguer vers 34 rue du Potager à Lalaland.")
        field.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEND)
        val intent = shadowOf(home).nextStartedActivity
        assertEquals(PanelRequest.ACTION, intent?.action)
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val views = arrayListOf<View>()
        panel.window.decorView.findViewsWithText(views, "34 rue du Potager à Lalaland", View.FIND_VIEWS_WITH_TEXT)
        val address = views.filterIsInstance<EditText>().single()
        assertEquals("34 rue du Potager à Lalaland", address.text.toString())
        address.setText("36 rue du Potager à Lalaland")
        views.clear()
        panel.window.decorView.findViewsWithText(views, "Confirmer l’adresse", View.FIND_VIEWS_WITH_TEXT)
        assertNull(shadowOf(panel).nextStartedActivity)
        views.single().performClick()
        assertEquals("geo:0,0?q=" + Uri.encode(address.text.toString()), shadowOf(panel).nextStartedActivity.dataString)
        assertNull(shadowOf(panel).nextStartedActivity)
    }
}
