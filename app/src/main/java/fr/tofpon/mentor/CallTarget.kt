package fr.tofpon.mentor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName

/** [firstName]: as Android stores it, null when unknown. The displayed order proves nothing (« Durand Alice »). */
internal data class CallTarget(val name: String, val number: String, val firstName: String? = null) {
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
// Called at once only when the identification is certain: the whole name or the first name. « Marie » is not
// « Anne-Marie », « Le Roy » is not « Roy », « Durand » may not be « Durand Alice ».
internal fun Command.Dial.canSkipChoice(matches: List<CallTarget>): Boolean {
    val target = matches.singleOrNull()?.takeIf { demand } ?: return false
    val said = name.key()
    return said.isNotEmpty() && (said == target.name.key() || said == target.firstName?.key())
}

/**
 * Android files « Pierre Yves Leroy » as Pierre, then Yves as a middle name: « Pierre » alone is not certain.
 * An initial (« Paul H. Martin ») changes nothing.
 */
private fun firstName(given: String?, middle: String?): String? = given?.takeIf { it.isNotBlank() }?.let {
    if (middle != null && middle.key().length > 1) "$it $middle" else it
}

/** First names of every contact (« Pierre » and « Pierre Yves »), or the certain one of a single contact. */
internal fun Context.firstNames(contact: Long? = null): List<String> =
    checkNotNull(contentResolver.query(ContactsContract.Data.CONTENT_URI,
        arrayOf(StructuredName.GIVEN_NAME, StructuredName.MIDDLE_NAME),
        "${ContactsContract.Data.MIMETYPE} = ?" + if (contact == null) "" else " AND ${ContactsContract.Data.CONTACT_ID} = ?",
        listOfNotNull(StructuredName.CONTENT_ITEM_TYPE, contact?.toString()).toTypedArray(), null)).use { cursor ->
        buildList { while (cursor.moveToNext()) {
            firstName(cursor.getString(0), cursor.getString(1))?.let(::add)
            if (contact == null) cursor.getString(0)?.let(::add)
        } }
    }.distinctBy { it.key() }

internal fun Context.findPhones(name: String): List<CallTarget> =
    phonesNamed(name).ifEmpty { name.withoutArticle()?.let(::phonesNamed).orEmpty() }

private fun Context.phonesNamed(name: String): List<CallTarget> {
    val key = name.key()
    val result = mutableListOf<Pair<CallTarget, Long>>()
    checkNotNull(contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.CONTACT_ID),
        null, null, Phone.DISPLAY_NAME)).use { cursor ->
        while (cursor.moveToNext()) {
            val label = cursor.getString(0) ?: continue
            val number = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: continue
            if (" $key " in " ${label.key()} ") result.add(CallTarget(label, number) to cursor.getLong(2))
        }
    }
    val found = result.distinctBy { (it, _) -> it.name to (it.ordinary ?: it.number) }
    val (target, contact) = found.singleOrNull() ?: return found.map { it.first }
    // Unreadable, or two accounts that disagree: unknown, so the contact is shown first.
    return listOf(target.copy(firstName = runCatching { firstNames(contact).singleOrNull() }.getOrNull()))
}

internal fun Context.contactNames(): List<String> =
    checkNotNull(contentResolver.query(ContactsContract.Contacts.CONTENT_URI,
        arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY), null, null, null)).use { cursor ->
        buildList { while (cursor.moveToNext()) cursor.getString(0)?.let(::add) }
    }.distinct()
