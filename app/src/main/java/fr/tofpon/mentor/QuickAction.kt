package fr.tofpon.mentor

import android.content.Context
import org.json.JSONObject

internal fun Context.quickEnabled() = getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean("quick", true)

val Command.quick: Boolean get() = this is Command.Alarm || this is Command.Timer ||
    this is Command.Torch || this is Command.Search || this is Command.Meeting

// Only the unrestricted decoder can authorize a shortcut. Never trust a grammar repair.
internal fun JSONObject.reliableFor(text: String): Boolean {
    if (text.isBlank() || text != optString("text").trim()) return false
    val words = optJSONArray("result") ?: return false
    val tokens = text.split(Regex("""\s+"""))
    return words.length() == tokens.size && tokens.indices.all { i ->
        val item = words.optJSONObject(i) ?: return false
        item.optString("word") == tokens[i] && item.optDouble("conf") in 0.85..1.0
    }
}
