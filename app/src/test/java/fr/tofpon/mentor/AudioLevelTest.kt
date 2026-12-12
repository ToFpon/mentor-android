package fr.tofpon.mentor

import org.junit.Assert.*
import org.junit.Test

class AudioLevelTest {
    @Test fun ignoresSilenceAndUnusedSamples() {
        assertEquals(0f, AudioLevel.measure(shortArrayOf(0, 0, 10000), 2))
        assertEquals(0f, AudioLevel.measure(shortArrayOf(), 0))
    }

    @Test fun louderVoiceMovesRibbonsFurther() {
        val quiet = AudioLevel.measure(shortArrayOf(300, -300), 2)
        val loud = AudioLevel.measure(shortArrayOf(3000, -3000), 2)
        assertTrue(quiet > 0f && loud > quiet)
        assertEquals(1f, AudioLevel.measure(shortArrayOf(Short.MIN_VALUE), 1))
    }
}
