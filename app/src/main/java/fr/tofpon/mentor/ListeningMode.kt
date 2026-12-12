package fr.tofpon.mentor

import android.content.Context
import android.app.KeyguardManager
import android.media.AudioManager
import android.os.PowerManager

enum class ListeningMode(val title: String, val description: String) {
    DEMAND("À la demande", "Appui long ou orbe. Le micro se coupe après chaque demande."),
    HYBRID("Hybride", "Mot d’activation dans Mentor, appui long ailleurs."),
    ALWAYS("Permanente", "Mot d’activation dans toutes les applications, téléphone déverrouillé.");

    fun acceptsWakeWord(visible: Boolean) = this == ALWAYS || (this == HYBRID && visible)

    companion object {
        fun read(context: Context): ListeningMode {
            val value = context.getSharedPreferences("prefs", Context.MODE_PRIVATE).getString("mode", null)
            return entries.find { it.name == value } ?: DEMAND
        }
    }
}

internal fun Context.canListen(): Boolean {
    val lock = getSystemService(KeyguardManager::class.java)!!
    return getSystemService(PowerManager::class.java)!!.isInteractive &&
        !lock.isKeyguardLocked && !lock.isDeviceLocked &&
        getSystemService(AudioManager::class.java)!!.mode == AudioManager.MODE_NORMAL
}
