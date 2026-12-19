package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.map.RiderMarkerStyle
import xyz.x91m0n.volttrack.ui.screens.HudAction

class HudAndMarkerTest {

    @Test
    fun togglesAndRoundTripsPinnedHudActions() {
        assertTrue(HudAction.parsePinned("").isEmpty())
        val one = HudAction.togglePinned("", HudAction.DASH)
        assertEquals("dash", one)
        val two = HudAction.togglePinned(one, HudAction.TRAFFIC)
        assertEquals(setOf(HudAction.DASH, HudAction.TRAFFIC), HudAction.parsePinned(two))
        val back = HudAction.togglePinned(two, HudAction.DASH)
        assertEquals(setOf(HudAction.TRAFFIC), HudAction.parsePinned(back))
        assertFalse(HudAction.DASH in HudAction.parsePinned(back))
    }

    @Test
    fun resolvesRiderMarkerStyleWithScooterDefault() {
        assertEquals(RiderMarkerStyle.SCOOTER, RiderMarkerStyle.fromId(null))
        assertEquals(RiderMarkerStyle.SCOOTER, RiderMarkerStyle.fromId("unknown"))
        assertEquals(RiderMarkerStyle.BIKE, RiderMarkerStyle.fromId("bike"))
        assertEquals(RiderMarkerStyle.ARROW, RiderMarkerStyle.fromId("arrow"))
        assertEquals(RiderMarkerStyle.DOT, RiderMarkerStyle.fromId("dot"))
        assertEquals(RiderMarkerStyle.CUSTOM, RiderMarkerStyle.fromId("custom"))
    }
}
