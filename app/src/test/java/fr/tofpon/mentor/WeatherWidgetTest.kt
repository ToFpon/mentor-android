package fr.tofpon.mentor

import android.app.Activity
import android.appwidget.*
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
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
    private val widget = PanelWidgets(home)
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

    private val music = WidgetSettings(phrases = listOf("Ma musique", "Lecteur audio", "Musicolet"),
        rows = 2, seconds = 0)

    @Test fun severalWidgetsKeepTheirOwnAliasesAndControls() {
        setupWidget()
        shadowOf(widget.host).setAppWidgetIdToAllocate(43)
        widget.bind(home, info, music)
        val store = WidgetStore(home)
        assertEquals(2, store.all().size)
        assertEquals(music.copy(id = 43), store.get(43))
        for (phrase in listOf("Ma musique !", "Lecteur audio", "MUSICOLET.", "Lecteur-audio")) {
            val command = home.parseRequest(phrase) as Command.Widget
            assertEquals(43, command.id)
            assertFalse(command.lockSafe)
            assertTrue(command.quick)
            assertNull(widget.open(command, true))
        }
        assertNull(home.parseRequest("Ma musique préférée"))
        assertTrue(home.parseRequest("Ouvre Musicolet") is Command.App)
        assertEquals(42, widget.settingsFor(home.parseRequest("Météo")!!)?.id)
        val pending = home.parseRequest("Musicolet")!!
        store.save(music.copy(id = 43, enabled = false))
        assertNull(home.parseRequest("Musicolet"))
        assertNull(widget.open(pending, false))
        assertNotNull(store.error(WidgetSettings(phrases = listOf("Ma musique"))))
        store.save(store.get(43)!!.copy(enabled = true))
        assertEquals(43, (home.parseRequest("Ma musique") as Command.Widget).id)
        widget.remove(43)
        assertNull(home.parseRequest("Ma musique"))
        assertEquals(42, store.all().single().id)
    }

    @Test fun existingWeatherAndConflicts() {
        home.getSharedPreferences("prefs", Activity.MODE_PRIVATE).edit().putInt("weatherWidgetId", 42).apply()
        val weather = widget.store.all().single()
        assertTrue(weather.weather)
        assertEquals(30, weather.seconds)
        widget.store.save(weather.copy(phrases = listOf("Ma prévision")))
        assertEquals(42, (home.parseRequest("Ma prevision") as Command.Widget).id)
        for (text in listOf("Ma PRÉVISION !", "Météo", "Appelle Paul", "Alarme à 15h", "Mon prochain RDV", "…")) {
            assertNotNull(text, widget.store.error(WidgetSettings(phrases = listOf(text))))
        }
        assertNotNull(widget.store.error(WidgetSettings()))
        assertNotNull(widget.store.error(WidgetSettings(phrases = listOf("Notes", "notes."))))
        assertNull(widget.store.error(music))
        assertNull(widget.settingsFor(Command.Weather("Brest")))
    }

    @Test fun customBindingSurvivesRecreation() {
        manager.addInstalledProvider(info)
        manager.setAllowedToBindAppWidgets(false)
        shadowOf(widget.host).setAppWidgetIdToAllocate(44)
        widget.bind(home, info, music)
        val launch = shadowOf(home).nextStartedActivityForResult
        val saved = Bundle()
        widget.save(saved)
        manager.addBoundWidget(44, info)
        val restored = PanelWidgets(home)
        restored.restore(saved)
        restored.result(home, launch.requestCode, Activity.RESULT_OK)
        assertEquals(music.copy(id = 44), restored.store.all().single())
        assertEquals(0, restored.id)
    }

    @Test fun editorValidatesBeforeOpeningPicker() {
        manager.addInstalledProvider(info)
        val views = home.window.decorView.tree()
        views.single { it.contentDescription == "Préférences" }.performClick()
        views.filterIsInstance<Button>().single { it.text.contains("Ajouter un widget") }.performClick()
        val dialog = requireNotNull(ShadowDialog.getLatestDialog())
        val form = dialog.window!!.decorView.tree()
        val input = form.filterIsInstance<android.widget.EditText>().single()
        val choose = form.filterIsInstance<Button>().single { it.text == "Choisir un widget" }
        input.setText("Météo")
        choose.performClick()
        assertTrue(dialog.isShowing)
        assertNotNull(input.error)
        input.setText("Ma musique\nMusicolet")
        choose.performClick()
        assertFalse(dialog.isShowing)
        assertTrue(ShadowDialog.getLatestDialog().isShowing)
        ShadowDialog.getLatestDialog().cancel()
        assertTrue(widget.store.all().isEmpty())
    }

    @Test fun manualWidgetStaysOpenAndTimedWidgetCloses() {
        manager.addInstalledProvider(info)
        manager.addBoundWidget(45, info)
        for (seconds in listOf(0, 10, 30, 60)) {
            widget.store.save(music.copy(id = 45, seconds = seconds))
            PanelRequest.open(home, home.parseRequest("Ma musique")!!)
            val panel = Robolectric.buildActivity(AssistantPanel::class.java, shadowOf(home).nextStartedActivity).setup()
            val main = shadowOf(Looper.getMainLooper())
            main.idleFor(Duration.ofSeconds(if (seconds == 0) 70L else seconds - 1L))
            val views = panel.get().window.decorView.tree()
            val hosted = views.filterIsInstance<AppWidgetHostView>().single()
            assertEquals(45, hosted.appWidgetId)
            val width = minOf(home.resources.displayMetrics.widthPixels - home.px(60), home.px(460))
            assertEquals(maxOf(home.px(72), width / 2), hosted.layoutParams.height)
            assertFalse(panel.get().isFinishing)
            assertNull(shadowOf(panel.get()).nextStartedActivity)
            main.idleFor(Duration.ofSeconds(2))
            assertEquals(seconds > 0, panel.get().isFinishing)
            panel.pause().destroy()
        }
    }

    @Test fun weatherButtonOpensHostedProviderInsteadOfSystemWeather() {
        val pkg = "test.weawow"
        info.provider = ComponentName(pkg, "WeatherWidget")
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg)
        shadowOf(home.packageManager).addResolveInfoForIntent(launcher, ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                name = "Forecast"
                packageName = pkg
                exported = true
                applicationInfo = ApplicationInfo().apply { packageName = pkg }
            }
        })
        setupWidget()
        PanelRequest.open(home, Command.Weather(""))
        val panel = Robolectric.buildActivity(AssistantPanel::class.java, shadowOf(home).nextStartedActivity).setup()
        val activity = panel.get()
        activity.window.decorView.tree().filterIsInstance<Button>().single { it.text == "Ouvrir la météo" }.performClick()
        assertEquals(ComponentName(pkg, "Forecast"), shadowOf(activity).nextStartedActivity?.component)
        panel.pause().destroy()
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
        assertEquals(0, PanelWidgets(home).id)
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
        val restored = PanelWidgets(home)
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
        // A single app: already open on its widget.
        val texts = dialog.window!!.decorView.tree().filterIsInstance<android.widget.TextView>().filter { it.isShown }
        assertTrue(texts.any { it.text == "4 × 3" })
        dialog.cancel()
        assertEquals(0, widget.id)
    }

    private fun widget(app: String, name: String, columns: Int, rows: Int, layout: Int = 0) = AppWidgetProviderInfo().apply {
        provider = ComponentName(app, "$app.$name")
        widgetCategory = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
        targetCellWidth = columns
        targetCellHeight = rows
        previewLayout = layout
        // Filled by Android from the installed app.
        org.robolectric.util.ReflectionHelpers.setField(this, "providerInfo", ActivityInfo().apply {
            packageName = app
            this.name = name
            nonLocalizedLabel = name
            applicationInfo = ApplicationInfo().apply { packageName = app }
        })
    }

    private fun app(name: String, label: String) = shadowOf(home.packageManager).installPackage(
        android.content.pm.PackageInfo().apply {
            packageName = name
            applicationInfo = ApplicationInfo(home.applicationInfo).apply {
                packageName = name
                labelRes = 0
                nonLocalizedLabel = label
                // Android refuses a layout from an app without an installed file.
                org.robolectric.util.ReflectionHelpers.setField(this, "scanSourceDir", "/data/app/$name")
            }
        })

    @Test fun widgetsAreGroupedByAppAndShown() {
        app("org.music", "Musicolet")
        app("org.agenda", "Agenda")
        val list = android.R.layout.activity_list_item
        for (info in listOf(widget("org.music", "Lecteur large", 4, 2, list), widget("org.agenda", "Mois", 4, 4),
            widget("org.music", "Bouton", 1, 1, 0x7f999999), widget("org.music", "Pochette", 2, 2))) manager.addInstalledProvider(info)
        manager.setAllowedToBindAppWidgets(true)
        shadowOf(widget.host).setAppWidgetIdToAllocate(51)
        var chosen = 0
        widget.choose(home, music) { chosen++ }
        val dialog = ShadowDialog.getLatestDialog()
        fun shown() = dialog.window!!.decorView.tree().filterIsInstance<android.widget.TextView>().filter { it.isShown }
            .map { it.text.toString() }
        fun touch(text: String) {
            var view: View = dialog.window!!.decorView.tree().filterIsInstance<android.widget.TextView>().first { it.text == text }
            while (!view.hasOnClickListeners()) view = view.parent as View
            view.performClick()
        }
        // One line per app, sorted, nothing drawn yet.
        assertTrue(shown().indexOf("Agenda") in 0 until shown().indexOf("Musicolet"))
        assertTrue("3 widgets" in shown() && "1 widget" in shown())
        assertFalse("Pochette" in shown())
        assertTrue(dialog.window!!.decorView.tree().none { it is WidgetPreview })
        touch("Musicolet")
        assertEquals(listOf("Bouton", "Pochette", "Lecteur large"), shown().filter { it in setOf("Bouton", "Pochette", "Lecteur large", "Mois") })
        assertTrue("4 × 2" in shown())
        // A preview is a picture: no touch, nothing read twice. An app with a broken layout still shows something.
        val previews = dialog.window!!.decorView.tree().filterIsInstance<WidgetPreview>()
        assertEquals(3, previews.size)
        assertTrue(previews.all { it.childCount == 1 && it.onInterceptTouchEvent(android.view.MotionEvent.obtain(0, 0, 0, 0f, 0f, 0)) })
        assertEquals(1, previews.count { it.getChildAt(0) !is android.widget.ImageView })
        touch("Agenda")
        assertTrue("Mois" in shown() && "Pochette" !in shown())
        touch("Agenda")
        assertFalse("Mois" in shown())
        assertEquals(0, chosen)
        touch("Musicolet")
        touch("Pochette")
        assertFalse(dialog.isShowing)
        assertEquals(1, chosen)
        assertEquals(music.copy(id = 51), widget.store.all().single())
        assertEquals("org.music.Pochette", AppWidgetManager.getInstance(home).getAppWidgetInfo(51).provider.className)
    }

    @Test fun olderWidgetsGetTheirSizeInCells() {
        val old = AppWidgetProviderInfo()
        for ((dp, cells) in listOf(40 to 1, 110 to 2, 180 to 3, 250 to 4)) {
            old.minWidth = dp * 2
            old.minHeight = 40 * 2
            assertEquals(cells to 1, old.cells(2f))
        }
        old.minWidth = 0
        assertEquals(1 to 1, old.cells(2f))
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
