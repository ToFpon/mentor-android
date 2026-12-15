package fr.tofpon.mentor

import android.content.ContentResolver
import android.content.ContentUris
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Instances
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// Instances expands repeating events and honours changes to a single occurrence.
internal fun ContentResolver.nextMeeting(now: ZonedDateTime = ZonedDateTime.now()): String {
    val start = now.toInstant().toEpochMilli()
    val end = now.plusDays(90).toInstant().toEpochMilli()
    val uri = Instances.CONTENT_URI.buildUpon()
    ContentUris.appendId(uri, start)
    ContentUris.appendId(uri, end)
    val selection = """
        ${Instances.VISIBLE} = 1 AND ${Instances.ALL_DAY} = 0
        AND ${Instances.BEGIN} > ? AND ${Instances.BEGIN} < ?
        AND (${Instances.STATUS} IS NULL OR ${Instances.STATUS} != ${Instances.STATUS_CANCELED})
        AND (${Instances.SELF_ATTENDEE_STATUS} IS NULL OR
            ${Instances.SELF_ATTENDEE_STATUS} != ${Attendees.ATTENDEE_STATUS_DECLINED})
    """.trimIndent()
    val rows = query(uri.build(), arrayOf(Instances.BEGIN, Instances.TITLE), selection,
        arrayOf(start.toString(), end.toString()), "${Instances.BEGIN} ASC, ${Instances.EVENT_ID} ASC")
        ?: error("Agenda indisponible")
    return rows.use {
        if (!it.moveToFirst()) return "Aucun rendez-vous avec horaire dans les 90 prochains jours."
        val at = Instant.ofEpochMilli(it.getLong(0)).atZone(now.zone)
        val day = when (at.toLocalDate()) {
            now.toLocalDate() -> "aujourd’hui"
            now.toLocalDate().plusDays(1) -> "demain"
            else -> at.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE))
        }
        val time = at.format(DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE))
        val title = it.getString(1).orEmpty().trim().replace(Regex("""\s+"""), " ")
            .take(100).ifBlank { "Rendez-vous sans titre" }
        "$title, $day à $time."
    }
}
