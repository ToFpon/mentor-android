package fr.tofpon.mentor

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

// VoiceInteractionSession.SHOW_WITH_ASSIST_STRUCTURE_SCREEN_CONTENT (API 37, compileSdk 35).
// This is context metadata, never evidence of a gesture.
private const val SHOW_WITH_ASSIST_STRUCTURE_SCREEN_CONTENT = 0x100

/** System-bound entry point. No audio capture in the resident service. */
class MentorVoiceService : VoiceInteractionService() {
    companion object {
        // Diagnostic for a silent system gesture. No timestamps, audio or text retained.
        internal var lockedRequests = 0
            private set
        internal var lockStatus = ""
        internal var lockSource = ""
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
    MentorVoiceService.lockSource = if (fromKeyguard) "Verrouillage" else "Session · code $showFlags"
    MentorVoiceService.lockStatus = when {
        !onLockScreen -> "Verrouillage non détecté"
        ListeningMode.read(this) != ListeningMode.DEMAND -> "Sélectionne le mode À la demande"
        !lockDemandEnabled() -> "Active À la demande sur écran verrouillé"
        !canListen(true) -> "Écran éteint ou audio occupé"
        else -> {
            // Only reached via protected callbacks. Never trust caller extras.
            // Context bits can accompany either physical or on-screen gestures.
            val contextFlags = VoiceInteractionSession.SHOW_WITH_ASSIST or
                VoiceInteractionSession.SHOW_WITH_SCREENSHOT
            val source = showFlags and (contextFlags or SHOW_WITH_ASSIST_STRUCTURE_SCREEN_CONTENT).inv()
            val gestures = VoiceInteractionSession.SHOW_SOURCE_ASSIST_GESTURE or
                VoiceInteractionSession.SHOW_SOURCE_PUSH_TO_TALK
            val direct = fromKeyguard || when {
                // Keep compatibility mode limited to the original codes 0..3.
                (showFlags and contextFlags.inv()) == 0 -> getSharedPreferences("prefs", Context.MODE_PRIVATE)
                    .getBoolean("lockUnspecifiedSession", false)
                else -> source != 0 && (source and gestures.inv()) == 0
            }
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
