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
private const val PANEL_HOST = 0x4d57
private const val BIND = 410
private const val CONFIGURE = 411

internal class PanelWidgets(private val context: Context) {
    val store = WidgetStore(context)
    private val manager get() = AppWidgetManager.getInstance(context)
    internal val host by lazy { AppWidgetHost(context, PANEL_HOST) }
    val id get() = store.weatherId
    private var listening = false

    private fun info(widgetId: Int) = if (widgetId <= 0) null else
        runCatching { manager.getAppWidgetInfo(widgetId) }.getOrNull()

    private fun label(provider: AppWidgetProviderInfo): String {
        val name = runCatching { provider.loadLabel(context.packageManager) }.getOrNull()
            ?: provider.provider.packageName
        val (columns, rows) = provider.cells(context.resources.displayMetrics.density)
        return "$name · $columns × $rows"
    }

    fun description(spec: WidgetSettings) = info(spec.id)?.let(::label) ?: "Widget indisponible"

    private var draft: WidgetSettings? = null
    private var pending = 0
    private var providerName: String? = null

    fun save(state: Bundle) {
        state.putInt("pendingWidgetId", pending)
        state.putString("widgetDraft", draft?.encode())
        state.putString("pendingWidgetProvider", providerName)
    }

    fun restore(state: Bundle?) {
        pending = state?.getInt("pendingWidgetId") ?: 0
        draft = WidgetSettings.decode(state?.getString("widgetDraft"))
        providerName = state?.getString("pendingWidgetProvider")
    }

    private fun discard(widgetId: Int) {
        if (widgetId > 0) runCatching { host.deleteAppWidgetId(widgetId) }
    }

    private fun abort(error: Boolean = false) {
        if (store.get(pending) == null) discard(pending)
        draft = null
        pending = 0
        providerName = null
        if (error) Toast.makeText(context, "Impossible d’ajouter ce widget.", Toast.LENGTH_LONG).show()
    }

    fun remove(widgetId: Int = id) {
        store.remove(widgetId)
        discard(widgetId)
    }

    fun choose(activity: Activity, spec: WidgetSettings, refresh: () -> Unit) {
        val title = if (spec.weather) "Choisir le widget météo" else "Choisir un widget"
        val providers = runCatching { manager.installedProviders }.getOrNull().orEmpty()
            .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 &&
                it.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0 }
        val groups = providers.groupBy { it.provider.packageName }.map { (app, widgets) ->
            val name = runCatching { context.packageManager.run { getApplicationLabel(getApplicationInfo(app, 0)).toString() } }
                .getOrNull() ?: app
            WidgetGroup(app, name, widgets.sortedBy { it.cells(context.resources.displayMetrics.density).run { first * second } })
        }
        fun forecast(group: WidgetGroup) = weatherName.containsMatchIn("${group.name} ${group.packageName} " +
            group.widgets.joinToString(" ") { label(it) })
        val sorted = groups.sortedWith(compareBy({ spec.weather && !forecast(it) }, { it.name.lowercase() }))
        if (providers.isEmpty()) {
            activity.sheet(title, "Android ne propose aucun widget compatible.", listOf("Fermer"), cancel = false) {}
            return
        }
        activity.pickWidget(title,
            if (spec.weather) "La ville et les mises à jour dépendent de l’application météo."
            else "Touche une application, puis le widget à afficher pour « ${spec.phrases.first()} ».",
            sorted, open = if (sorted.size == 1 || spec.weather && forecast(sorted.first())) 0 else -1) { info ->
            bind(activity, info, spec)
            refresh()
        }
    }

    internal fun bind(activity: Activity, provider: AppWidgetProviderInfo,
                      spec: WidgetSettings = WidgetSettings(id, weather = true)) {
        if (pending != 0) return
        try {
            draft = spec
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
        val spec = draft ?: return abort(true)
        if (store.error(spec) != null || (spec.id > 0 && store.get(spec.id) != spec) ||
            (spec.weather && spec.id != id)) return abort(true)
        store.save(spec.copy(id = pending), previous = spec.id)
        draft = null
        pending = 0
        providerName = null
        discard(spec.id)
    }

    fun settingsFor(command: Command): WidgetSettings? = when (command) {
        is Command.Weather -> if (command.location.isBlank()) store.get(id) else null
        is Command.Widget -> store.get(command.id)
        else -> null
    }?.takeIf { it.enabled }

    fun open(command: Command, lockedTurn: Boolean): AppWidgetHostView? {
        if (lockedTurn || context.locked()) return null
        val widgetId = settingsFor(command)?.id ?: return null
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
