package fr.tofpon.mentor

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/** System-bound entry point. No audio capture in the resident service. */
class MentorVoiceService : VoiceInteractionService() {
    companion object {
        // Diagnostic for a silent system gesture. No timestamps, audio or text retained.
        internal var lockedRequests = 0
            private set
        internal fun noteLockedRequest() { lockedRequests++ }
    }

    override fun onReady() {
        super.onReady()
        setDisabledShowContext(VoiceInteractionSession.SHOW_WITH_ASSIST or
            VoiceInteractionSession.SHOW_WITH_SCREENSHOT)
    }

    override fun onLaunchVoiceAssistFromKeyguard() {
        openSystemPanel(fromKeyguard = true)
    }
}

class MentorSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession =
        object : VoiceInteractionSession(this) {
            override fun onCreate() {
                super.onCreate()
                setUiEnabled(false)
            }

            override fun onShow(args: Bundle?, showFlags: Int) {
                // Use our existing sheet, without forwarding caller data or screen contents.
                try {
                    context.openSystemPanel(fromKeyguard = false)
                } finally {
                    hide()
                }
            }
        }
}

internal fun Context.openSystemPanel(fromKeyguard: Boolean) {
    val onLockScreen = locked()
    if (onLockScreen || fromKeyguard) MentorVoiceService.noteLockedRequest()
    if (fromKeyguard && !onLockScreen) return
    if (!canListen(onLockScreen)) return
    // Only the protected keyguard callback may start a locked turn without a second tap.
    val panel = if (fromKeyguard) TilePanel::class.java else AssistantPanel::class.java
    startActivity(Intent(this, panel).setAction(Intent.ACTION_ASSIST)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
