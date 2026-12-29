package ai.mannhart.angelasstudylock.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStopperTest {

    @Test
    fun `without notification access everything is stopped`() {
        assertTrue(MediaStopper.mustStopAll(null))
    }

    @Test
    fun `sound without any playing session is stopped`() {
        assertTrue(MediaStopper.mustStopAll(emptyList()))
    }

    @Test
    fun `known players are not stopped wholesale`() {
        assertFalse(MediaStopper.mustStopAll(listOf("com.spotify.music")))
    }
}
