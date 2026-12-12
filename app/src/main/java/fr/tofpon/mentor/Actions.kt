package fr.tofpon.mentor

import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import java.time.ZoneId

fun Command.toIntent(): Intent = when (val command = this) {
    is Command.Alarm -> Intent(AlarmClock.ACTION_SET_ALARM)
        .putExtra(AlarmClock.EXTRA_HOUR, command.time.hour)
        .putExtra(AlarmClock.EXTRA_MINUTES, command.time.minute)
    is Command.Timer -> Intent(AlarmClock.ACTION_SET_TIMER)
        .putExtra(AlarmClock.EXTRA_LENGTH, command.minutes * 60)
    is Command.Search -> Intent(Intent.ACTION_VIEW,
        Uri.parse("https://duckduckgo.com/").buildUpon().appendQueryParameter("q", command.query).build())
    is Command.Meeting -> {
        val start = command.date.atTime(command.time).atZone(ZoneId.systemDefault())
        Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, command.title)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.toInstant().toEpochMilli())
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start.plusHours(1).toInstant().toEpochMilli())
    }
}
