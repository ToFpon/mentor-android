package fr.tofpon.mentor

import android.content.ContentResolver
import android.content.ContentUris
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Instances
import fr.tofpon.mentor.Command.Schedule
import fr.tofpon.mentor.Command.Schedule.Kind.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class CalendarItem(val id: Long, val title: String, val start: ZonedDateTime,
                                val end: ZonedDateTime, val allDay: Boolean, val calendar: String,
                                val calendarId: Long, val color: Int? = null) {
    val name get() = title.trim().replace(Regex("""\s+"""), " ").take(120).ifBlank { "Événement sans titre" }
    fun describe(today: LocalDate): String {
        val date = when (start.toLocalDate()) {
            today -> "aujourd’hui"
            today.plusDays(1) -> "demain"
            else -> start.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRANCE))
        }
        return if (allDay) "$name, $date, toute la journée" else "$name, $date à ${start.format(hour)}"
    }
}

private val hour = DateTimeFormatter.ofPattern("HH:mm")
private val birthday = Regex("""(?i)\b(?:anniversaires?|anniv|birthdays?)\b""")

internal fun CalendarItem.isBirthday() = birthday.containsMatchIn(title) || birthday.containsMatchIn(calendar)

internal fun ContentResolver.items(request: Schedule, now: ZonedDateTime = ZonedDateTime.now(), boardDays: Int? = null): List<CalendarItem> {
    val today = now.toLocalDate()
    val from = request.day ?: today
    val until = from.plusDays(when {
        boardDays != null -> boardDays.coerceIn(1, 90).toLong()
        request.day != null -> 1L
        request.kind == BIRTHDAY -> 366L
        else -> 90L
    })
    // Android stores all-day boundaries at midnight UTC, even west of Greenwich.
    fun midnight(date: LocalDate, zone: ZoneId) = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val low = minOf(midnight(from, now.zone), midnight(from, ZoneOffset.UTC))
    val high = maxOf(midnight(until, now.zone), midnight(until, ZoneOffset.UTC))
    val uri = Instances.CONTENT_URI.buildUpon()
    ContentUris.appendId(uri, low)
    ContentUris.appendId(uri, high)
    val fields = arrayOf(Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.END,
        Instances.ALL_DAY, Instances.CALENDAR_DISPLAY_NAME, Instances.CALENDAR_ID)
    val projection = if (boardDays == null) fields else fields + Instances.DISPLAY_COLOR
    val where = """
        ${Instances.VISIBLE}=1 AND (${Instances.STATUS} IS NULL OR ${Instances.STATUS}!=${Instances.STATUS_CANCELED})
        AND (${Instances.SELF_ATTENDEE_STATUS} IS NULL OR ${Instances.SELF_ATTENDEE_STATUS}!=${Attendees.ATTENDEE_STATUS_DECLINED})
    """.trimIndent()
    val found = mutableListOf<CalendarItem>()
    val word = Regex("""[\p{L}\p{N}]+""")
    fun words(text: String) = word.findAll(text.lowercase()).map { it.value }.toSet()
    val wanted = words(request.title)
    query(uri.build(), projection, where, null, "${Instances.BEGIN} ASC, ${Instances.EVENT_ID} ASC")?.use { c ->
        while (c.moveToNext()) {
            val allDay = c.getInt(4) != 0
            val zone = if (allDay) ZoneOffset.UTC else now.zone
            fun instant(i: Int) = Instant.ofEpochMilli(c.getLong(i)).atZone(zone)
            val item = CalendarItem(c.getLong(0), c.getString(1).orEmpty(), instant(2), instant(3),
                allDay, c.getString(5).orEmpty(), c.getLong(6),
                if (boardDays != null && !c.isNull(7)) c.getInt(7) else null)
            if (item.start >= until.atStartOfDay(zone) || item.end <= from.atStartOfDay(zone)) continue
            if (boardDays == null && request.kind != DAY && !allDay && !item.start.isAfter(now)) continue
            if (request.kind == BIRTHDAY && !item.isBirthday()) continue
            if (request.editing) {
                if (allDay || item.start.toLocalDate() < from) continue
                if (request.sourceTime != null && item.start.toLocalTime().withSecond(0).withNano(0) != request.sourceTime) continue
                if (request.title.isNotBlank() && (wanted.isEmpty() || !words(item.title).containsAll(wanted))) continue
            }
            found.add(item)
        }
    } ?: error("Agenda indisponible")
    val ordered = found.sortedWith(compareBy({ it.start.toLocalDate() }, { !it.allDay }, { it.start }))
    return if (request.first) ordered.takeWhile { it.start == ordered.first().start } else ordered
}

internal fun Schedule.summary(items: List<CalendarItem>, today: LocalDate = LocalDate.now()): String {
    val dayLabel = if (day == today) "aujourd’hui" else "demain"
    if (items.isEmpty()) return when (kind) {
        DAY -> "Aucun événement $dayLabel."
        BIRTHDAY -> "Aucun anniversaire identifié dans les 366 prochains jours."
        EVENT -> "Aucun événement dans les 90 prochains jours."
        else -> "Aucun rendez-vous avec horaire ne correspond à ta demande."
    }
    if (kind != DAY) return items.first().describe(today) + "."
    return items.joinToString("\n") { item ->
        val whenText = when {
            item.allDay -> "Toute la journée"
            item.start.toLocalDate() < this.day -> "Déjà en cours à minuit"
            else -> item.start.format(hour)
        }
        "$whenText · ${item.name}."
    }
}
