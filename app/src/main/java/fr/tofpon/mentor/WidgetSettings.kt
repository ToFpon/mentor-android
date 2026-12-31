package fr.tofpon.mentor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

private const val PREFIX = "widget.settings."
private const val WEATHER_ID = "weatherWidgetId" // retain the instance bound before custom widgets
private val separators = Regex("""[^\p{L}\p{N}]+""")
private val marks = Regex("""\p{M}+""")

internal fun widgetPhrase(text: String): String {
    val plain = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(marks, "")
    return plain.replace(separators, " ").trim()
}

internal data class WidgetSettings(
    val id: Int = 0,
    val phrases: List<String> = emptyList(),
    val rows: Int = 0,
    val seconds: Int = 30,
    val enabled: Boolean = true,
    val weather: Boolean = false
) {
    fun encode(): String = JSONObject().apply {
        put("id", id)
        put("phrases", JSONArray(phrases))
        put("rows", rows)
        put("seconds", seconds)
        put("enabled", enabled)
        put("weather", weather)
    }.toString()

    companion object {
        fun decode(json: String?): WidgetSettings? = runCatching {
            val obj = JSONObject(json ?: return null)
            val phrases = obj.getJSONArray("phrases")
            WidgetSettings(obj.getInt("id"), List(phrases.length()) { phrases.getString(it) },
                obj.getInt("rows").coerceIn(0, 6), obj.getInt("seconds").takeIf { it in durations } ?: 30,
                obj.getBoolean("enabled"), obj.getBoolean("weather"))
        }.getOrNull()

        val durations = listOf(10, 30, 60, 0)
    }
}

internal class WidgetStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    val weatherId get() = prefs.getInt(WEATHER_ID, 0)
    fun get(id: Int): WidgetSettings? {
        if (id <= 0) return null
        return WidgetSettings.decode(prefs.getString(PREFIX + id, null))?.takeIf { it.id == id }
            ?: if (id == weatherId) WidgetSettings(id, weather = true) else null
    }

    fun all(): List<WidgetSettings> = buildList {
        this@WidgetStore.get(weatherId)?.let { add(it) }
        prefs.all.keys.filter { it.startsWith(PREFIX) }.mapNotNull { it.removePrefix(PREFIX).toIntOrNull() }
            .sorted().mapNotNull(this@WidgetStore::get).filterNot { it.weather }.forEach { add(it) }
    }

    fun error(spec: WidgetSettings): String? {
        if (!spec.weather && spec.phrases.isEmpty()) return "Indique au moins une phrase."
        val taken = all().filter { it.id != spec.id }.flatMap { it.phrases }.map(::widgetPhrase).toMutableSet()
        val previous = get(spec.id)?.phrases.orEmpty().map(::widgetPhrase)
        val boards = Boards(context)
        for (phrase in spec.phrases) {
            val key = widgetPhrase(phrase)
            if (key.isEmpty()) return "Indique une phrase avec des lettres ou des chiffres."
            if (key in setOf("meteo", "lola", "mentor", "athena") ||
                Commands.parse(phrase) != null || Commands.parse(key) != null)
                return "« $phrase » est déjà une commande ou un nom d’activation."
            if (key !in previous && boards.match(key) != null)
                return "« $phrase » est déjà utilisé par un widget natif."
            if (!taken.add(key)) return "« $phrase » est déjà utilisé."
        }
        return null
    }

    fun save(spec: WidgetSettings, previous: Int = spec.id) {
        require(spec.id > 0)
        val edit = prefs.edit().putString(PREFIX + spec.id, spec.encode())
        if (spec.weather) edit.putInt(WEATHER_ID, spec.id)
        if (previous != spec.id && previous > 0) edit.remove(PREFIX + previous)
        edit.apply()
    }

    fun remove(id: Int) {
        val edit = prefs.edit().remove(PREFIX + id)
        if (weatherId == id) edit.remove(WEATHER_ID)
        edit.apply()
    }
}

// Exact phrases only. Never reinterpret part of an alarm, call or web query as a widget.
internal fun Context.parseRequest(text: String): Command? {
    val command = recognize(text)
    // An explicit « cherche … » is a choice. A plain question, a forecast or a destination
    // leaves only because Mentor decides so.
    return when {
        command is Command.Weather && command.location.isNotEmpty() && asksAboutContact(text, place = true) ->
            Command.Search("météo ${command.location}", Command.Search.Origin.IMPLIED, aboutContact = true)
        command is Command.Search && command.origin == Command.Search.Origin.IMPLIED && !command.personal &&
            asksAboutContact(command.query) -> Command.Search(command.query, command.origin, aboutContact = true)
        command is Command.Navigate && asksAboutContact(text, place = true) -> Command.Navigate(command.place, aboutContact = true)
        else -> command
    }
}

/** Compared on the phone, only if the user already gave access to the contacts. Unreadable contacts: ask. */
private fun Context.asksAboutContact(question: String, place: Boolean = false): Boolean {
    if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) !=
        android.content.pm.PackageManager.PERMISSION_GRANTED) return false
    return runCatching { Privacy.namesContact(question, contactNames(), firstNames(), place) }.getOrDefault(true)
}

private fun Context.recognize(text: String): Command? {
    val parsed = Commands.parse(text)
    if (parsed != null && parsed !is Command.Search) return parsed
    val key = widgetPhrase(text)
    if (key.isEmpty()) return parsed
    if (parsed == null) {
        WidgetStore(this).all().singleOrNull { spec ->
            spec.phrases.any { widgetPhrase(it) == key }
        }?.let { return if (it.enabled) Command.Widget(it.id) else null }
    }
    return Boards(this).match(key) ?: parsed
}
