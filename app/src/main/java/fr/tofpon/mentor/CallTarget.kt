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

// A single result needs no picker. Special numbers still go through ACTION_DIAL.
// Without its article, only the exact name is called at once: « ma mère » must not reach « Grand-mère ».
internal fun Command.Dial.canSkipChoice(matches: List<CallTarget>): Boolean =
    demand && matches.size == 1 && matches.single().name.key().let { label ->
        " ${name.key()} " in " $label " || label == name.withoutArticle()?.key()
    }

internal fun Context.findPhones(name: String): List<CallTarget> =
    phonesNamed(name).ifEmpty { name.withoutArticle()?.let(::phonesNamed).orEmpty() }

private fun Context.phonesNamed(name: String): List<CallTarget> {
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
