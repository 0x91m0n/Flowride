package xyz.x91m0n.volttrack

import android.media.session.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.media.MediaSessionCandidate
import xyz.x91m0n.volttrack.media.MediaSessionSelector

class MediaSessionSelectorTest {

    @Test
    fun ignoresNothingWidgetsAndSystemLaunchers() {
        assertTrue(MediaSessionSelector.isIgnoredPackage("com.nothing.widgets"))
        assertTrue(MediaSessionSelector.isIgnoredPackage("com.nothing.hearthstone"))
        assertTrue(MediaSessionSelector.isIgnoredPackage("com.nothing.launcher"))
        assertTrue(MediaSessionSelector.isIgnoredPackage("com.android.systemui"))
        assertFalse(MediaSessionSelector.isIgnoredPackage("com.maxmpz.audioplayer"))
        assertFalse(MediaSessionSelector.isIgnoredPackage("in.krosbits.musicolet"))
        assertFalse(MediaSessionSelector.isIgnoredPackage("com.piyush.music"))
    }

    @Test
    fun ignoresStoppedSessionsAndKeepsPausedPlayerPinned() {
        val candidates = listOf(
            MediaSessionCandidate("com.nothing.hearthstone", "Marvel's Avengers", PlaybackState.STATE_PLAYING, 0L),
            MediaSessionCandidate("in.krosbits.musicolet", "Nightcall", PlaybackState.STATE_PAUSED, 258_000L),
            MediaSessionCandidate("com.google.android.youtube", "Stopped Video", PlaybackState.STATE_STOPPED, 120_000L)
        )

        // Even though Nothing widget reports PLAYING, it is ignored -> pins paused Musicolet
        assertEquals(1, MediaSessionSelector.selectBestIndex(candidates, "in.krosbits.musicolet"))

        // Only stopped / widget sessions -> returns -1 so nothing pops up when music stops!
        val stoppedOnly = listOf(
            MediaSessionCandidate("com.nothing.hearthstone", "Marvel's Avengers", PlaybackState.STATE_PAUSED, 0L),
            MediaSessionCandidate("in.krosbits.musicolet", "Nightcall", PlaybackState.STATE_STOPPED, 258_000L)
        )
        assertEquals(-1, MediaSessionSelector.selectBestIndex(stoppedOnly, "in.krosbits.musicolet"))
    }

    @Test
    fun selectsPausedLocalPlayerWithZeroDurationAndTransientStates() {
        val candidates = listOf(
            MediaSessionCandidate("com.nothing.hearthstone", "Marvel's Avengers", PlaybackState.STATE_PLAYING, 120_000L),
            MediaSessionCandidate("com.piyush.music", "Пятнистый ягуар", PlaybackState.STATE_PAUSED, 0L)
        )
        assertEquals(1, MediaSessionSelector.selectBestIndex(candidates, null))

        val skipping = listOf(
            MediaSessionCandidate("com.piyush.music", "Пятнистый ягуар", PlaybackState.STATE_SKIPPING_TO_NEXT, 0L)
        )
        assertEquals(0, MediaSessionSelector.selectBestIndex(skipping, null))
    }
}
