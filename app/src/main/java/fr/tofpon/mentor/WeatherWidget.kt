package fr.tofpon.mentor

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.SizeF
import android.widget.Toast

// A separate instance, never the ID of an existing widget on the launcher.
private const val WEATHER_HOST = 0x4d57
private const val WIDGET = "weatherWidgetId"
private const val BIND = 410
private const val CONFIGURE = 411

internal class WeatherWidget(private val context: Context) {
    private val prefs = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    private val manager get() = AppWidgetManager.getInstance(context)
    internal val host by lazy { AppWidgetHost(context, WEATHER_HOST) }
    val id get() = prefs.getInt(WIDGET, 0)
    private var listening = false

    private fun info(widgetId: Int) = if (widgetId <= 0) null else
        runCatching { manager.getAppWidgetInfo(widgetId) }.getOrNull()

    private fun label(provider: AppWidgetProviderInfo): String {
        val name = runCatching { provider.loadLabel(context.packageManager) }.getOrNull()
            ?: provider.provider.packageName
        val x = provider.targetCellWidth
        val y = provider.targetCellHeight
        if (x > 0 && y > 0) return "$name · $x × $y"
        val density = context.resources.displayMetrics.density
        return if (provider.minWidth > 0 && provider.minHeight > 0)
            "$name · ${(provider.minWidth / density).toInt()} × ${(provider.minHeight / density).toInt()} dp"
        else name
    }

    fun description(): String = when {
        id == 0 -> "Dis « Météo » pour afficher le widget choisi ici. Aucun widget à placer sur l’écran d’accueil."
        else -> info(id)?.let(::label) ?: "Widget indisponible · Choisis un autre widget."
    }

    private var pending = 0
    private var providerName: String? = null

    fun save(state: Bundle) {
        state.putInt("pendingWeatherId", pending)
        state.putString("pendingWeatherProvider", providerName)
    }

    fun restore(state: Bundle?) {
        pending = state?.getInt("pendingWeatherId") ?: 0
        providerName = state?.getString("pendingWeatherProvider")
    }

    private fun discard(widgetId: Int) {
        if (widgetId > 0) runCatching { host.deleteAppWidgetId(widgetId) }
    }

    private fun abort(error: Boolean = false) {
        if (pending != id) discard(pending)
        pending = 0
        providerName = null
        if (error) Toast.makeText(context, "Impossible d’ajouter ce widget.", Toast.LENGTH_LONG).show()
    }

    fun remove() {
        val old = id
        prefs.edit().remove(WIDGET).apply()
        discard(old)
    }

    fun choose(activity: Activity, refresh: () -> Unit) {
        val providers = runCatching { manager.installedProviders }.getOrNull().orEmpty()
            .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 &&
                it.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0 }
            .map { it to label(it) }
            .sortedWith(compareBy({ !weatherName.containsMatchIn(it.second + " " + it.first.provider.packageName) },
                { it.second.lowercase() }))
        if (providers.isEmpty()) {
            activity.sheet("Widget météo", "Android ne propose aucun widget compatible.", listOf("Fermer"), cancel = false) {}
            return
        }
        activity.sheet("Choisir le widget météo",
            "Choisis un widget météo. Sa ville et ses mises à jour dépendent de l’application qui le fournit.",
            providers.map { (info, name) -> "$name\n${info.provider.packageName}" }) { index ->
            bind(activity, providers[index].first)
            refresh()
        }
    }

    internal fun bind(activity: Activity, provider: AppWidgetProviderInfo) {
        if (pending != 0) return
        try {
            pending = host.allocateAppWidgetId()
            check(pending > 0)
            providerName = provider.provider.flattenToString()
            if (manager.bindAppWidgetIdIfAllowed(pending, provider.provider)) {
                configure(activity)
            } else {
                activity.startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider), BIND)
            }
        } catch (_: RuntimeException) { abort(true) }
    }

    fun result(activity: Activity, code: Int, result: Int) {
        if (pending == 0 || (code != BIND && code != CONFIGURE)) return
        // Never trust an ID returned by a third-party configuration activity.
        if (result != Activity.RESULT_OK) return abort()
        if (code == BIND) configure(activity) else accept()
    }

    private fun bound() = info(pending)?.takeIf { it.provider.flattenToString() == providerName }

    private fun configure(activity: Activity) {
        val provider = bound() ?: return abort(true)
        if (provider.configure == null) return accept()
        try {
            host.startAppWidgetConfigureActivityForResult(activity, pending, 0, CONFIGURE, null)
        } catch (_: RuntimeException) { abort(true) }
    }

    private fun accept() {
        if (bound() == null) return abort(true)
        val old = id
        prefs.edit().putInt(WIDGET, pending).apply()
        pending = 0
        providerName = null
        if (old != id) discard(old)
    }

    fun open(command: Command.Weather, lockedTurn: Boolean): AppWidgetHostView? {
        if (lockedTurn || command.location.isNotBlank() || id <= 0 || context.locked()) return null
        val widgetId = id
        val provider = info(widgetId) ?: return null
        return try {
            host.startListening()
            listening = true
            host.createView(context, widgetId, provider).apply {
                // Report the actual space in dp, not the height of each animation frame.
                addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
                    if (listening && r > l && b > t && (r - l != oldR - oldL || b - t != oldB - oldT)) {
                        val density = resources.displayMetrics.density
                        runCatching { updateAppWidgetSize(Bundle(), listOf(SizeF((r - l) / density, (b - t) / density))) }
                    }
                }
            }
        } catch (_: RuntimeException) {
            close()
            null
        }
    }

    fun close() {
        if (listening) {
            listening = false
            runCatching { host.stopListening() }
        }
    }

    companion object {
        private val weatherName = Regex("m[ée]t[ée]o|weather|forecast", RegexOption.IGNORE_CASE)
    }
}
