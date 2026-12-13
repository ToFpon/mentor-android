package fr.tofpon.mentor

import android.content.Context

internal fun Context.quickEnabled() = getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean("quick", true)

val Command.quick: Boolean get() = this is Command.Alarm || this is Command.Timer ||
    this is Command.Torch || this is Command.Search || this is Command.Meeting
