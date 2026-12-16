package fr.tofpon.mentor

import android.app.Activity
import android.appwidget.*
import android.content.ComponentName
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WeatherWidgetTest {
    private val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
    private val manager = shadowOf(AppWidgetManager.getInstance(home))
    private val widget = WeatherWidget(home)
    private val info = AppWidgetProviderInfo().apply {
        provider = ComponentName(home, "TestWeather")
        minHeight = 180
        widgetCategory = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
    }

    private fun setupWidget() {
        manager.addInstalledProvider(info)
        manager.setAllowedToBindAppWidgets(true)
        shadowOf(widget.host).setAppWidgetIdToAllocate(42)
        widget.bind(home, info)
        assertEquals(42, widget.id)
    }

    @Test fun widgetOnlyForUnlockedLocalWeather() {
        setupWidget()
        val weather = Commands.parse("Quel temps fait-il ?") as Command.Weather
        assertNull(widget.open(weather, true))
        for (text in listOf("Météo à Brest", "Météo demain", "Quel temps fera-t-il à Lyon ?"))
            assertNull(widget.open(Commands.parse(text) as Command.Weather, false))
        assertFalse(shadowOf(widget.host).isListening)
        assertEquals(42, widget.open(weather, false)?.appWidgetId)
        assertTrue(shadowOf(widget.host).isListening)
        widget.close()
        assertFalse(shadowOf(widget.host).isListening)
        widget.remove()
        assertEquals(0, WeatherWidget(home).id)
        assertNull(widget.open(weather, false))
    }

    @Test fun cancelledReplacementAfterRecreationKeepsOldWidget() {
        setupWidget()
        manager.setAllowedToBindAppWidgets(false)
        shadowOf(widget.host).setAppWidgetIdToAllocate(43)
        widget.bind(home, info)
        val launch = shadowOf(home).nextStartedActivityForResult
        assertEquals(AppWidgetManager.ACTION_APPWIDGET_BIND, launch.intent.action)
        assertEquals(43, launch.intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))
        val state = Bundle()
        widget.save(state)
        val restored = WeatherWidget(home)
        restored.restore(state)
        restored.result(home, launch.requestCode, Activity.RESULT_CANCELED)
        assertEquals(42, restored.id)
    }

    private fun View.tree(): List<View> = listOf(this) + if (this is ViewGroup)
        (0 until childCount).flatMap { getChildAt(it).tree() } else emptyList()

    @Test fun preferencesOfferInstalledWidgetWithoutLauncherInstance() {
        info.targetCellWidth = 4
        info.targetCellHeight = 3
        manager.addInstalledProvider(info)
        val views = home.window.decorView.tree()
        views.single { it.contentDescription == "Préférences" }.performClick()
        views.filterIsInstance<Button>().single { it.text == "Choisir le widget météo" }.performClick()
        val dialog = requireNotNull(ShadowDialog.getLatestDialog())
        val choices = dialog.window!!.decorView.tree().filterIsInstance<Button>()
        assertTrue(choices.any { it.text.contains("4 × 3") })
        dialog.cancel()
        assertEquals(0, widget.id)
    }

    @Test fun missingProviderKeepsWeatherFallback() {
        home.getSharedPreferences("prefs", Activity.MODE_PRIVATE).edit().putInt("weatherWidgetId", 900).apply()
        assertNull(widget.open(Command.Weather(""), false))
        assertFalse(shadowOf(widget.host).isListening)
    }

    @Test fun assistantExpandsWithoutOpeningAnotherActivity() {
        setupWidget()
        PanelRequest.open(home, Commands.parse("Météo")!!)
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, shadowOf(home).nextStartedActivity).setup()
        val main = shadowOf(Looper.getMainLooper())
        main.idleFor(Duration.ofSeconds(2))
        val views = panel.get().window.decorView.tree()
        assertEquals(42, views.filterIsInstance<AppWidgetHostView>().single().appWidgetId)
        assertNull(shadowOf(panel.get()).nextStartedActivity)
        main.idleFor(Duration.ofSeconds(5))
        assertFalse(panel.get().isFinishing)
        views.filterIsInstance<Button>().single { it.text == "Ouvrir la météo" }.performClick()
        assertNotNull(shadowOf(panel.get()).nextStartedActivity)
        panel.pause()
        assertTrue(panel.get().isFinishing)
        panel.destroy()
    }
}
