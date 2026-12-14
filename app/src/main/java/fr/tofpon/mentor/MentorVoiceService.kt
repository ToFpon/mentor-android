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
        internal var lockStatus = ""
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
                    context.openSystemPanel(fromKeyguard = false, showFlags = showFlags) { intent ->
                        startAssistantActivity(intent)
                    }
                } finally {
                    hide()
                }
            }
        }
}

internal fun Context.openSystemPanel(
    fromKeyguard: Boolean,
    showFlags: Int = 0,
    launchLocked: (Intent) -> Unit = { startActivity(it) }
) {
    val onLockScreen = locked()
    if (!onLockScreen && !fromKeyguard) {
        if (canListen()) startActivity(Intent(this, AssistantPanel::class.java)
            .setAction(Intent.ACTION_ASSIST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return
    }
    MentorVoiceService.noteLockedRequest()
    MentorVoiceService.lockStatus = when {
        !onLockScreen -> "Verrouillage non détecté"
        ListeningMode.read(this) != ListeningMode.DEMAND -> "Sélectionne le mode À la demande"
        !lockDemandEnabled() -> "Active À la demande sur écran verrouillé"
        !canListen(true) -> "Écran éteint ou audio occupé"
        else -> {
            // Trust only the protected callbacks. Ignore context bits, but require a tap
            // for missing, mixed or unknown sources. Never infer a gesture from extras.
            val contextFlags = VoiceInteractionSession.SHOW_WITH_ASSIST or
                VoiceInteractionSession.SHOW_WITH_SCREENSHOT
            val source = showFlags and contextFlags.inv()
            val direct = fromKeyguard || source == VoiceInteractionSession.SHOW_SOURCE_ASSIST_GESTURE
            val panel = if (direct) LockedVoicePanel::class.java else LockedAssistPanel::class.java
            try {
                launchLocked(Intent(this, panel).setAction(Intent.ACTION_ASSIST)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                if (fromKeyguard) "Ouverture demandée par le verrouillage" else "Ouverture demandée par l’assistant"
            } catch (_: SecurityException) {
                "Ouverture refusée par Android"
            } catch (_: IllegalStateException) {
                "Session d’assistance indisponible"
            } catch (_: android.content.ActivityNotFoundException) {
                "Panneau indisponible"
            }
        }
    }
}
