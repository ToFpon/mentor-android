package fr.tofpon.mentor

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.os.Build

private const val PIXEL_WEATHER = "com.google.android.apps.weather"

// A city search cannot select a day or forecast period.
private val forecastPeriod = Regex(
    """\b(?:aujourd['’]hui|demain|ce soir|matin|après[- ]midi|nuit|semaine|week[- ]?end|lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche|jours?)\b""",
    RegexOption.IGNORE_CASE
)

// Android can select a weather app, but it doesn't define a forecast-by-city intent.
// Only pass the city to an exported search activity belonging to a weather provider.
internal fun Context.weatherTargets(location: String): List<Pair<String, Intent>> {
    if (forecastPeriod.containsMatchIn(location)) return emptyList()
    val pm = packageManager
    val providers = linkedMapOf<String, Intent>()
    if (Build.VERSION.SDK_INT >= 33) {
        val category = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_WEATHER)
        val apps = pm.queryIntentActivities(category, 0).filter { it.activityInfo.exported }
        if (location.isBlank() && apps.any { it.isDefault }) {
            return listOf("Météo" to Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_WEATHER))
        }
        for (app in apps) {
            val info = app.activityInfo
            providers[info.packageName] = Intent(category).setClassName(info.packageName, info.name)
        }
    }
    // Some releases expose only the launcher icon.
    pm.getLaunchIntentForPackage(PIXEL_WEATHER)?.let { providers.putIfAbsent(PIXEL_WEATHER, it) }
    val city = location.removePrefix("à ").trim()
    return providers.mapNotNull { (pkg, launcher) ->
        val target = if (location.isBlank()) launcher else {
            val search = Intent(Intent.ACTION_SEARCH).setPackage(pkg)
            val activity = pm.queryIntentActivities(search, 0).firstOrNull {
                it.activityInfo.exported && it.activityInfo.packageName == pkg
            }?.activityInfo ?: return@mapNotNull null
            search.setClassName(pkg, activity.name).putExtra(SearchManager.QUERY, city)
        }
        val name = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }
            .getOrDefault(pkg)
        name to target
    }
}
