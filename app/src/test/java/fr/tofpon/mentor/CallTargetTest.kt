package fr.tofpon.mentor

import android.content.*
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CallTargetTest {
    private val paul = CallTarget("Paul Dupont", "06 39 98 00 01")
    private val call = Command.Dial("Paul", demand = true)

    @Test fun onlyOneMatchSkipsPickerInDemandMode() {
        val one = listOf(paul)
        assertTrue(call.canSkipChoice(one))
        assertTrue(Command.Dial("paul dupont", demand = true).canSkipChoice(one))
        assertTrue(Command.Dial("Dupont", demand = true).canSkipChoice(one))
        assertFalse(Command.Dial("Paul").canSkipChoice(one))
        assertFalse(call.canSkipChoice(emptyList()))
        assertFalse(call.canSkipChoice(one + paul.copy(name = "Paul Martin")))
        assertFalse(call.canSkipChoice(one + paul.copy(number = "0639980002")))
    }

    @Test fun articleIsDroppedOnlyForTheExactContact() {
        val dentist = CallTarget("Dentiste", "0299000001")
        val granny = CallTarget("Grand-mère", "0299000002")
        val contacts = listOf(dentist, granny, CallTarget("Anne Le Goff", "0299000003"))
        ShadowContentResolver.registerProviderInternal(ContactsContract.AUTHORITY, object : ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri): String? = null
            override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) =
                MatrixCursor(p).apply { contacts.forEach { addRow(arrayOf(it.name, it.number)) } }
            override fun insert(uri: Uri, v: ContentValues?): Uri? = null
            override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
            override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
        })
        fun direct(name: String): Pair<List<String>, Boolean> {
            val found = RuntimeEnvironment.getApplication().findPhones(name)
            return found.map { it.name } to Command.Dial(name, demand = true).canSkipChoice(found)
        }
        assertEquals(listOf("Dentiste") to true, direct("le dentiste"))
        assertEquals(listOf("Grand-mère") to false, direct("ma mère"))
        assertEquals(listOf("Grand-mère") to true, direct("ma grand-mère"))
        assertEquals(listOf("Anne Le Goff") to true, direct("Le Goff"))
        assertEquals(emptyList<String>() to false, direct("le plombier"))
    }

    @Test fun specialNumbersAndDeniedPermissionOnlyOpenDialer() {
        assertEquals(Intent.ACTION_DIAL, paul.intent(false).action)
        for (number in listOf("112", "*123#", "0639980001,12", "0639980001;23")) {
            val special = paul.copy(number = number)
            assertTrue(call.canSkipChoice(listOf(special)))
            assertEquals(Intent.ACTION_DIAL, special.intent(true).action)
        }
    }
}
