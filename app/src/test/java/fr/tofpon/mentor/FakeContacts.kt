package fr.tofpon.mentor

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import org.robolectric.shadows.ShadowContentResolver

/** A read-only address book, laid out like Android's: a displayed name on one side, first and middle names on the other. */
internal class FakeContacts(private vararg val people: Person) : ContentProvider() {
    class Person(val name: String, val first: String? = null, val middle: String? = null, val phone: String = "0299000001")

    var broken = false
    val reads = mutableListOf<Pair<Uri, Thread>>()

    init { ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, this) }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, args: Array<out String>?, o: String?): MatrixCursor {
        reads.add(uri to Thread.currentThread())
        check(!broken)
        return MatrixCursor(p!!).apply {
            people.forEachIndexed { index, person ->
                val id = index + 1L
                when (uri) {
                    Phone.CONTENT_URI -> addRow(arrayOf<Any?>(person.name, person.phone, id))
                    ContactsContract.Contacts.CONTENT_URI -> addRow(arrayOf<Any?>(person.name))
                    ContactsContract.Data.CONTENT_URI -> {
                        check(args!![0] == StructuredName.CONTENT_ITEM_TYPE)
                        if (person.first != null && (args.size == 1 || args[1] == "$id"))
                            addRow(arrayOf<Any?>(person.first, person.middle))
                    }
                    else -> error("$uri")
                }
            }
        }
    }
    override fun onCreate() = true
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, v: ContentValues?) = error("write")
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = error("write")
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = error("write")
}
