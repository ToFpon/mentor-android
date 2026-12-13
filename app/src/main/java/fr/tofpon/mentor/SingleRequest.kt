package fr.tofpon.mentor

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import org.vosk.Model
import org.vosk.android.StorageService

/** Only wake-word modes need the Vosk model. */
object FrenchModel {
    @Volatile private var cached: Model? = null
    fun get(context: Context): Model = cached ?: synchronized(this) {
        cached ?: Model(StorageService.sync(context.applicationContext, "model", "voice")).also { cached = it }
    }
}

class SingleRequest(private val context: Context, private val lockedTurn: Boolean = false, private val status: (String) -> Unit) {
    @Volatile private var cancelled = false
    fun cancel() { cancelled = true }
    private fun allowed() = !cancelled && Session.panelVisible && context.canListen(lockedTurn)

    internal fun run(): TurnResult = synchronized(Session.recorder) {
        if (!allowed()) return TurnResult.Cancelled
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 55)
        try {
            SpeechTurn(context, ::allowed, status).run(tone, lockedTurn = lockedTurn)
        } finally {
            tone.release()
        }
    }
}
