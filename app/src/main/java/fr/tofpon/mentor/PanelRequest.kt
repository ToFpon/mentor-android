package fr.tofpon.mentor

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/** An external ASSIST intent cannot supply executable command text. Main thread only. */
internal object PanelRequest {
    const val ACTION = "fr.tofpon.mentor.SHOW_COMMAND"
    private var pending: Pair<String, TurnResult>? = null

    fun intent(context: Context, token: String) = Intent(context, AssistantPanel::class.java)
        .setAction(ACTION).putExtra("confirmed", token)

    fun open(context: Context, command: Command) = open(context, TurnResult.Accepted(command))

    fun open(context: Context, result: TurnResult) {
        val token = UUID.randomUUID().toString()
        pending = token to result
        Handler(Looper.getMainLooper()).postDelayed({
            if (pending?.first == token) pending = null
        }, 5000)
        context.startActivity(intent(context, token))
    }

    fun take(intent: Intent): TurnResult? {
        if (intent.action != ACTION) return null
        val token = intent.getStringExtra("confirmed") ?: return null
        val current = pending
        if (current != null && current.first == token) {
            pending = null
            return current.second
        }
        return Session.takeResult?.invoke(token)
    }
}

internal fun alarmDelay(time: LocalTime, now: ZonedDateTime = ZonedDateTime.now()): String {
    val today = now.toLocalDate().atTime(time).atZone(now.zone)
    val next = if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
    val minutes = Duration.between(now, next).toMinutes()
    if (minutes == 0L) return "Dans moins d’une minute"
    return "Dans " + listOfNotNull(
        if (minutes >= 60) "${minutes / 60} h" else null,
        if (minutes % 60 != 0L) "${minutes % 60} min" else null
    ).joinToString(" ")
}

internal fun Command.panelText(now: ZonedDateTime = ZonedDateTime.now()): String = when (this) {
    is Command.Alarm -> "Réveil à $time\n${alarmDelay(time, now)}"
    is Command.Timer -> "$label\nFin prévue à ${now.plusMinutes(minutes.toLong()).format(DateTimeFormatter.ofPattern("HH:mm"))}"
    else -> label
}
