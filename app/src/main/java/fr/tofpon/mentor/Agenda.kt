package fr.tofpon.mentor

import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import java.time.ZoneId

internal data class Agenda(val id: Long, val name: String, val account: String)

internal fun List<Agenda>.destination(previous: Long): Agenda? =
    find { it.id == previous } ?: singleOrNull()?.takeIf { previous == -1L }

internal fun Command.Meeting.valuesFor(id: Long, zone: ZoneId): ContentValues {
    val start = date.atTime(time).atZone(zone)
    return ContentValues().apply {
        put(Events.CALENDAR_ID, id)
        put(Events.TITLE, title)
        put(Events.DTSTART, start.toInstant().toEpochMilli())
        put(Events.DTEND, start.plusHours(1).toInstant().toEpochMilli())
        put(Events.EVENT_TIMEZONE, zone.id)
    }
}

internal fun Activity.saveMeeting(meeting: Command.Meeting, report: (ActionReport) -> Unit) {
    val prefs = getSharedPreferences("prefs", Activity.MODE_PRIVATE)
    fun active(): Boolean {
        if (isFinishing || isDestroyed) return false
        if (getSystemService(android.app.KeyguardManager::class.java)!!.isDeviceLocked) {
            report(ActionReport("Téléphone verrouillé. Rendez-vous annulé."))
            return false
        }
        return true
    }
    fun save(agenda: Agenda) {
        if (!active()) return
        Thread {
            val saved = runCatching {
                val values = meeting.valuesFor(agenda.id, ZoneId.systemDefault())
                val uri = contentResolver.insert(Events.CONTENT_URI, values)
                uri != null && ContentUris.parseId(uri) > 0
            }.getOrDefault(false)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (saved) {
                    prefs.edit().putLong("agendaId", agenda.id).apply()
                    report(ActionReport("Ajouté à « ${agenda.name} » · ${meeting.label}", Dialogue.savedMeeting(meeting)))
                } else report(ActionReport("Enregistrement non confirmé. Vérifie ton agenda."))
            }
        }.start()
    }
    Thread {
        val agendas = runCatching {
            contentResolver.query(Calendars.CONTENT_URI,
                arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME),
                "${Calendars.VISIBLE}=1 AND ${Calendars.CALENDAR_ACCESS_LEVEL}>=?",
                arrayOf(Calendars.CAL_ACCESS_CONTRIBUTOR.toString()), null)?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) add(Agenda(cursor.getLong(0),
                        cursor.getString(1) ?: "Agenda", cursor.getString(2).orEmpty()))
                }
            }
        }.getOrNull().orEmpty()
        runOnUiThread {
            if (!active()) return@runOnUiThread
            val previous = prefs.getLong("agendaId", -1)
            val chosen = agendas.destination(previous)
            when {
                chosen != null -> save(chosen)
                agendas.isEmpty() -> runCatching { perform(meeting, report) }
                    .onFailure { report(ActionReport("Aucun agenda disponible.")) }
                else -> sheet("Choisir ton agenda", "Mentor retiendra ce choix pour les prochains rendez-vous.",
                    agendas.map { "${it.name} · ${it.account}" },
                    onCancel = { report(ActionReport("Rendez-vous annulé.")) }) { save(agendas[it]) }
            }
        }
    }.start()
}
