package fr.tofpon.mentor

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.provider.CalendarContract
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import fr.tofpon.mentor.Command.Schedule
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private val stamp = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy à HH:mm", Locale.FRANCE)
private fun ZonedDateTime.millis() = toInstant().toEpochMilli()

internal data class CalendarChange(val item: CalendarItem, val newStart: ZonedDateTime?) {
    val action get() = if (newStart == null) "Supprimer" else "Déplacer"
    val detail get() = listOfNotNull(item.name, item.calendar, item.start.format(stamp),
        newStart?.let { "Nouvel horaire\n${it.format(stamp)}" }).joinToString("\n")
}

internal fun CalendarItem.plan(request: Schedule, now: ZonedDateTime = ZonedDateTime.now()): CalendarChange? {
    if (!request.editing || allDay || !start.isAfter(now) || !end.isAfter(start)) return null
    if (request.kind == Schedule.Kind.DELETE) return CalendarChange(this, null)
    val next = request.shiftMinutes?.let { start.plusMinutes(it.toLong()) } ?: run {
        val local = (request.destination ?: start.toLocalDate()).atTime(request.at ?: return null)
        if (start.zone.rules.getValidOffsets(local).size != 1) return null
        local.atZone(start.zone)
    }
    if (!next.isAfter(now) || next == start) return null
    return CalendarChange(this, next)
}

// Both checks and the single write run in the same CalendarProvider transaction.
// No series, detached occurrence, invitation or read-only calendar can be edited.
internal fun ContentResolver.commitChange(change: CalendarChange, allowed: () -> Boolean): Boolean {
    val (item, next) = change
    val uri = ContentUris.withAppendedId(Events.CONTENT_URI, item.id)
    if (item.allDay || item.id <= 0 || item.title.isBlank()) return false
    val expected = ContentValues().apply {
        put(Events.CALENDAR_ID, item.calendarId)
        put(Events.TITLE, item.title)
        put(Events.DTSTART, item.start.millis())
        put(Events.DTEND, item.end.millis())
        put(Events.CALENDAR_DISPLAY_NAME, item.calendar)
        put(Events.DELETED, 0)
        put(Events.VISIBLE, 1)
        put(Events.ALL_DAY, 0)
    }
    val editable = """
        ${Events.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_EDITOR}
        AND (${Events.ORGANIZER} IS NULL OR ${Events.ORGANIZER} = '' OR ${Events.ORGANIZER} = ${Events.OWNER_ACCOUNT})
        AND (${Events.STATUS} IS NULL OR ${Events.STATUS} != ${Events.STATUS_CANCELED})
        AND ${Events.RRULE} IS NULL AND ${Events.RDATE} IS NULL
        AND ${Events.ORIGINAL_ID} IS NULL AND ${Events.ORIGINAL_SYNC_ID} IS NULL
    """.trimIndent()
    val check = ContentProviderOperation.newAssertQuery(uri).withSelection(editable, null)
        .withValues(expected).withExpectedCount(1).build()
    val guests = ContentProviderOperation.newAssertQuery(Attendees.CONTENT_URI)
        .withSelection("${Attendees.EVENT_ID}=? AND (${Attendees.ATTENDEE_RELATIONSHIP} IS NULL OR " +
            "${Attendees.ATTENDEE_RELATIONSHIP} != ${Attendees.RELATIONSHIP_ORGANIZER})",
            arrayOf(item.id.toString())).withExpectedCount(0).build()
    val write = if (next == null) ContentProviderOperation.newDelete(uri)
        else ContentProviderOperation.newUpdate(uri)
            .withValue(Events.DTSTART, next.millis())
            .withValue(Events.DTEND, next.millis() + (item.end.millis() - item.start.millis()))
    val now = Instant.now()
    if (item.start.zone != ZoneId.systemDefault() || !item.start.toInstant().isAfter(now) ||
        (next != null && !next.toInstant().isAfter(now)) || !allowed()) return false
    val operations = arrayListOf(check, guests, write.withExpectedCount(1).build())
    return applyBatch(CalendarContract.AUTHORITY, operations).last().count == 1
}
