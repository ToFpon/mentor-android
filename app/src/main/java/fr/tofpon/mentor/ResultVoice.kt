package fr.tofpon.mentor

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.atomic.AtomicReference

// Honor the old combined setting until each switch has been set independently.
internal fun SharedPreferences.voiceEnabled(key: String) =
    getBoolean(key, getBoolean("spoken", true))

/** Keep short feedback alive across a handoff to Clock or the browser, without retaining an Activity. */
internal class ResultVoice(
    private val speak: (Context, String, () -> Boolean) -> Unit = { app, text, allowed ->
        LocalVoice(app).use { it.say(text, allowed) }
    }
) {
    private val current = AtomicReference<Any?>()
    val active get() = current.get() != null
    fun cancel() { current.set(null) }

    fun announce(context: Context, text: String, lockedTurn: Boolean) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("prefs", Context.MODE_PRIVATE)
        val token = Any()
        fun permitted() = prefs.voiceEnabled("responses") && app.canListen(lockedTurn)
        if (!permitted()) return
        current.set(token)
        Thread({
            try {
                // Wake-word capture yields the recorder when active becomes true.
                synchronized(Session.recorder) {
                    fun allowed() = current.get() === token && permitted()
                    if (allowed()) runCatching { speak(app, text, ::allowed) }
                }
            } finally {
                current.compareAndSet(token, null)
            }
        }, "Mentor-result").start()
    }
}
