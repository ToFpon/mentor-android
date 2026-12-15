package fr.tofpon.mentor

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class PaletteTest {
    private fun channels(c: Int) = listOf(c ushr 24, c shr 16 and 0xff, c shr 8 and 0xff, c and 0xff)

    @Test fun violetIsUntouched() {
        for (c in listOf(0xffc7acff, 0x33180932, 0xff100d1c, 0x00916fff)) {
            assertEquals(c.toInt(), Palette.tint(c.toInt(), 0f))
        }
    }

    @Test fun whitesAndGreysNeverMove() {
        for (c in listOf(0xffffffff, 0x33ffffff, 0xff000000, 0xff808080, 0x02ffffff)) {
            assertEquals(c.toString(16), c.toInt(), Palette.tint(c.toInt(), 120f))
        }
    }

    @Test fun onlyTheHueTurns() {
        val lavender = 0xffc7acff.toInt()
        val blue = Palette.tint(lavender, 218f - Palette.VIOLET)
        val before = Palette.toHsv(lavender)
        val after = Palette.toHsv(blue)
        assertEquals(before[0] + 218f - Palette.VIOLET, after[0], 1f)   // turned by exactly blue − violet
        assertEquals(before[1], after[1], .01f)          // same saturation
        assertEquals(before[2], after[2], .01f)          // same brightness: text contrast unchanged
        assertEquals(0xff, blue ushr 24)                 // same opacity
    }

    @Test fun opacityIsKept() {
        val veil = 0xf21a102d.toInt()
        assertEquals(0xf2, Palette.tint(veil, 100f) ushr 24)
        assertEquals(0x00, Palette.tint(0x008237ff, -40f) ushr 24)
    }

    @Test fun hsvRoundTrip() {
        for (c in listOf(0xffc7acff, 0xff493570, 0xff8ceaff, 0xffdd5eff, 0xff302442, 0x8c120923)) {
            val back = Palette.fromHsv(c.toInt() ushr 24, Palette.toHsv(c.toInt()))
            channels(c.toInt()).zip(channels(back)).forEach { (a, b) -> assertTrue(c.toString(16), abs(a - b) <= 1) }
        }
    }

    @Test fun greyAccentHasNoHue() {
        assertNull(Palette.hueOf(0xff8a8a8a.toInt()))       // monochrome wallpaper: keep Mentor's violet
        assertEquals(Palette.VIOLET, Palette.hueOf(0xff9c6cff.toInt())!!, 3f)
    }

    @Test fun everyChoiceHasALabel() {
        assertEquals("violet", Palette.choices.keys.first())
        assertTrue("system" in Palette.choices)
        assertEquals(7, Palette.choices.size)
    }
}
