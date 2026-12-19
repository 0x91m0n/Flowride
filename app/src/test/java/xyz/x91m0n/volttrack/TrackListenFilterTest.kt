package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.media.TrackListenFilter
import xyz.x91m0n.volttrack.media.TrackPlayRecordEvent

class TrackListenFilterTest {

    @Test
    fun ignoresTracksSkippedBeforeThresholdAndRecordsLongListensWithSeconds() {
        val filter = TrackListenFilter(minListenMs = 15_000L)

        // Start track A (playing)
        assertTrue(filter.onStateUpdate("Track A", "Artist 1", "", "pkg", true, 1_000L).isEmpty())
        // Skip after 10s -> must NOT emit CommitTrack
        assertTrue(filter.onTick(11_000L).isEmpty())
        val skipEvents = filter.onStateUpdate("Track B", "Artist 2", "", "pkg", true, 12_000L)
        assertTrue(skipEvents.isEmpty())

        // Play Track B for 8s, then pause for 20s -> pause time MUST NOT count
        assertTrue(filter.onTick(20_000L).isEmpty())
        assertTrue(filter.onStateUpdate("Track B", "Artist 2", "", "pkg", false, 20_000L).isEmpty())
        assertTrue(filter.onTick(40_000L).isEmpty())

        // Resume Track B and play 8 more seconds (total active play = 16s >= 15s) -> commits!
        assertTrue(filter.onStateUpdate("Track B", "Artist 2", "", "pkg", true, 40_000L).isEmpty())
        val commitEvents = filter.onTick(48_000L)
        assertEquals(1, commitEvents.size)
        val committed = commitEvents.first() as TrackPlayRecordEvent.CommitTrack
        assertEquals("Track B", committed.title)
        assertEquals(12_000L, committed.startedAtMs)
        assertEquals(16, committed.listenedSeconds)

        // Advance 20 more seconds -> updates exact listened duration
        val updateEvents = filter.onTick(68_000L)
        assertEquals(1, updateEvents.size)
        val updated = updateEvents.first() as TrackPlayRecordEvent.UpdateDuration
        assertEquals(36, updated.listenedSeconds)
    }
}
