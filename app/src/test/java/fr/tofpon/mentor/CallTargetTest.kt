package fr.tofpon.mentor

import android.content.Intent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CallTargetTest {
    private val paul = CallTarget("Paul Dupont", "06 39 98 00 01")
    private val call = Command.Dial("Paul", demand = true)

    @Test fun oneClearNameOnly() {
        val one = listOf(paul)
        assertTrue(call.canSkipChoice(one))
        assertTrue(Command.Dial("paul dupont", demand = true).canSkipChoice(one))
        assertFalse(Command.Dial("Dupont", demand = true).canSkipChoice(one))
        assertFalse(Command.Dial("Paul", demand = true, uncertain = true).canSkipChoice(one))
        assertFalse(Command.Dial("Paul").canSkipChoice(one))
        assertFalse(call.canSkipChoice(emptyList()))
        assertFalse(call.canSkipChoice(one + paul.copy(name = "Paul Martin")))
        assertFalse(call.canSkipChoice(one + paul.copy(number = "0639980002")))
    }

    @Test fun specialNumbersAndDeniedPermissionOnlyOpenDialer() {
        assertEquals(Intent.ACTION_DIAL, paul.intent(false).action)
        for (number in listOf("112", "*123#", "0639980001,12", "0639980001;23")) {
            val special = paul.copy(number = number)
            assertFalse(call.canSkipChoice(listOf(special)))
            assertEquals(Intent.ACTION_DIAL, special.intent(true).action)
        }
    }
}
