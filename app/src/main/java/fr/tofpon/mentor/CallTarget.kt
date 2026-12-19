package fr.tofpon.mentor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone

internal data class CallTarget(val name: String, val number: String) {
    val label get() = "$name · $number"
    // Never auto-dial short codes, service codes, extensions or post-dial instructions.
    val ordinary = number.replace(Regex("""[ .()-]"""), "").takeIf { it.matches(Regex("""\+?[0-9]{9,15}""")) }

    fun intent(direct: Boolean): Intent {
        val call = direct && ordinary != null
        return Intent(if (call) Intent.ACTION_CALL else Intent.ACTION_DIAL,
            Uri.fromParts("tel", if (call) ordinary else number, null))
    }
}

internal fun Command.Dial.canSkipChoice(matches: List<CallTarget>): Boolean {
    val target = matches.singleOrNull() ?: return false
    val key = name.key()
    val full = target.name.key()
    return demand && !uncertain && target.ordinary != null && key.any(Char::isLetter) &&
        (key == full || key == full.substringBefore(' '))
}

internal fun Context.findPhones(name: String): List<CallTarget> {
    val key = name.key()
    val result = mutableListOf<CallTarget>()
    checkNotNull(contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER),
        null, null, Phone.DISPLAY_NAME)).use { cursor ->
        while (cursor.moveToNext()) {
            val label = cursor.getString(0) ?: continue
            val number = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: continue
            if (" $key " in " ${label.key()} ") result.add(CallTarget(label, number))
        }
    }
    return result.distinctBy { it.name to (it.ordinary ?: it.number) }
}
