package ai.mannhart.angelasstudylock.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnknownSoundRuleTest {

    private val rule = UnknownSoundRule()

    // --- without notification access

    @Test
    fun `music from before the blocked app was opened goes on`() {
        rule.track(blockedAppOnScreen = false, soundPlaying = true)
        repeat(10) {
            rule.track(blockedAppOnScreen = true, soundPlaying = true)
            assertFalse(rule.mayStopAll(null, it * 1000L))
        }
    }

    @Test
    fun `sound that starts in the blocked app is stopped`() {
        rule.track(blockedAppOnScreen = false, soundPlaying = false)
        rule.track(blockedAppOnScreen = true, soundPlaying = true)
        assertTrue(rule.mayStopAll(null, 0))
    }

    @Test
    fun `sound after a break is no longer the music from before`() {
        rule.track(blockedAppOnScreen = false, soundPlaying = true)
        rule.track(blockedAppOnScreen = true, soundPlaying = false)
        rule.track(blockedAppOnScreen = true, soundPlaying = true)
        assertTrue(rule.mayStopAll(null, 0))
    }

    @Test
    fun `sound is left alone when monitoring starts in the middle of it`() {
        rule.track(blockedAppOnScreen = true, soundPlaying = true)
        assertFalse(rule.mayStopAll(null, 0))
    }

    // --- with notification access

    @Test
    fun `a playing media session is never stopped wholesale`() {
        assertFalse(rule.mayStopAll(listOf("com.spotify.music"), 0))
        assertFalse(rule.mayStopAll(listOf("com.spotify.music"), 60_000))
    }

    @Test
    fun `a short gap between two songs is ignored`() {
        assertFalse(rule.mayStopAll(emptyList(), 0))
        assertFalse(rule.mayStopAll(emptyList(), 2_000))
        assertFalse(rule.mayStopAll(listOf("com.spotify.music"), 3_000))
        assertFalse(rule.mayStopAll(emptyList(), 4_000))
    }

    @Test
    fun `lasting sound without any session is stopped`() {
        assertFalse(rule.mayStopAll(emptyList(), 0))
        assertTrue(rule.mayStopAll(emptyList(), UnknownSoundRule.NO_SESSION_MS))
    }
}
