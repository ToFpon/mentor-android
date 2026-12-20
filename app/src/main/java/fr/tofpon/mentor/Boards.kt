package fr.tofpon.mentor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

internal enum class Block(val title: String) {
    NOTICES("Notifications récentes"), MAIL("Mails notifiés"), NOTES("Notes"), EVENTS("Agenda"), BIRTHDAYS("Anniversaires"), BATTERY("Batterie"), WEATHER("Widget météo")
}

internal val Block.sourceKey: String
    get() = when (this) {
        Block.MAIL -> "mailApps"
        Block.NOTICES -> "noticeApps"
        else -> error("Cette rubrique ne lit pas les notifications")
    }

internal data class BoardSpec(val id: String, val phrases: List<String>, val blocks: List<Block>,
                              val days: Int = 7, val seconds: Int = 0, val limit: Int = 0, val height: Int = 50) {
    fun encode() = JSONObject().apply {
        put("phrases", JSONArray(phrases))
        put("blocks", JSONArray(blocks.map { it.name }))
        put("days", days)
        put("seconds", seconds)
        put("limit", limit)
        put("height", height)
    }.toString()

    companion object {
        val defaults = listOf(
            BoardSpec("agenda", listOf("Mon agenda", "Montre-moi mon agenda", "Mes rendez-vous"), listOf(Block.EVENTS)),
            BoardSpec("birthdays", listOf("Mes anniversaires", "Mes prochains anniversaires"), listOf(Block.BIRTHDAYS), 90),
            BoardSpec("notifications", listOf("Mes notifications", "Notifications récentes", "Mes dernières notifications"), listOf(Block.NOTICES)),
            BoardSpec("mail", listOf("Mes mails", "Mes derniers mails", "Derniers mails notifiés", "Mes mails notifiés"), listOf(Block.MAIL)),
            BoardSpec("notes", listOf("Mes notes", "Montre-moi mes notes", "Mes notes personnelles"), listOf(Block.NOTES)),
            BoardSpec("morning", listOf("Mon résumé du matin", "Mon tableau de bord"),
                listOf(Block.BATTERY, Block.EVENTS, Block.BIRTHDAYS), 7, limit = 5)
        )
        fun decode(id: String, json: String) = runCatching {
            val obj = JSONObject(json)
            fun list(key: String) = obj.getJSONArray(key).let { a -> List(a.length()) { a.getString(it) } }
            BoardSpec(id, list("phrases"), list("blocks").map(Block::valueOf),
                obj.getInt("days").coerceIn(1,90), obj.getInt("seconds").takeIf { it in WidgetSettings.durations } ?: 0,
                obj.getInt("limit").coerceIn(0,100), obj.getInt("height").coerceIn(30,65))
                .takeIf { it.phrases.isNotEmpty() && it.blocks.isNotEmpty() }
        }.getOrNull()
    }
}

internal class Boards(context: Context) {
    val prefs = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    private val prefix = "board."
    fun all() = buildList<BoardSpec> {
        val custom = prefs.all.filterKeys { it.startsWith(prefix) }.mapNotNull { (k,v) ->
            BoardSpec.decode(k.removePrefix(prefix), v.toString())
        }.associateBy { it.id }
        for (spec in BoardSpec.defaults) add(custom[spec.id] ?: spec)
        addAll(custom.values.filter { item -> none { it.id == item.id } }.sortedBy { it.phrases.first() })
    }

    fun match(key: String): Command.Board? {
        val days = when (key) {
            "mon agenda aujourd hui", "mon agenda du jour" -> 1
            "mon agenda sur 7 jours", "mon agenda sur sept jours" -> 7
            "mon agenda sur 30 jours", "mon agenda sur trente jours" -> 30
            "mon agenda sur 90 jours", "mon agenda sur trois mois", "mon agenda sur quatre vingt dix jours" -> 90
            "mon agenda de la semaine", "qu est ce que j ai cette semaine", "mon agenda cette semaine" -> 8 - LocalDate.now().dayOfWeek.value
            "mon agenda du mois", "mon agenda ce mois ci" -> LocalDate.now().let { it.lengthOfMonth() - it.dayOfMonth + 1 }
            else -> null
        }
        if (days != null) return Command.Board("agenda", days)
        return all().firstOrNull { spec -> spec.phrases.any { widgetPhrase(it) == key } }?.let { Command.Board(it.id) }
    }

    fun save(spec: BoardSpec) = prefs.edit().putString(prefix + spec.id, spec.encode()).apply()
    fun remove(id: String) = prefs.edit().remove(prefix + id).apply()
}
