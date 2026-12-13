package fr.tofpon.mentor

import android.content.Context
import android.content.Intent
import android.provider.Settings
import java.util.UUID

/** Each audio block is 100 ms. A partial can only show a preview, never authorize an action. */
internal class WakeCue(private val word: String) {
    private var matches = 0
    private var misses = 0
    private var age = 0

    fun partial(text: String): Boolean {
        if (text == word || text.startsWith("$word ")) {
            matches++
            misses = 0
        } else {
            matches = 0
            misses++
        }
        // Shorter guesses often change to [unk] as the decoder gets more context.
        if (matches == 6 && age == 0) age = 1
        else if (age > 0) age++
        return age == 1
    }

    val expired get() = age > 0 && (misses >= 3 || age >= 100)

    fun reset() {
        matches = 0
        misses = 0
        age = 0
    }
}

/** A temporary view of the service's existing turn, with no second microphone session. */
internal class WakePanel {
    companion object {
        const val ACTION = "fr.tofpon.mentor.WAKE"
        private var pending: WakePanel? = null

        fun claim(intent: Intent): WakePanel? {
            val current = pending ?: return null
            if (intent.action != ACTION || intent.getStringExtra("wake") != current.token) return null
            pending = null
            return current
        }
    }

    private val token = UUID.randomUUID().toString()
    private var status = "Je t’écoute…"
    private var show: ((String) -> Unit)? = null
    private var complete: ((TurnResult) -> Unit)? = null
    @Volatile var cancelled = false
        private set

    // All operations except reading cancelled are confined to the main thread.
    fun open(context: Context) {
        if (cancelled || !context.canListen() || Session.panelVisible) return
        if (!Session.homeVisible && !Settings.canDrawOverlays(context)) return
        pending = this
        val intent = Intent(context, AssistantPanel::class.java).setAction(ACTION)
            .putExtra("wake", token)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        runCatching { context.startActivity(intent) }.onFailure { if (pending === this) pending = null }
    }

    fun attach(progress: (String) -> Unit, finish: (TurnResult) -> Unit) {
        show = progress
        complete = finish
        progress(status)
    }

    fun update(message: String) {
        status = message
        show?.invoke(message)
    }

    fun cancel() {
        cancelled = true
        detach()
    }

    private fun detach() {
        if (pending === this) pending = null
        show = null
        complete = null
    }

    /** Return false when Android blocked the panel, so the existing notification can take over. */
    fun finish(result: TurnResult): Boolean {
        val target = complete
        detach()
        target?.invoke(result)
        return cancelled || target != null
    }
}
