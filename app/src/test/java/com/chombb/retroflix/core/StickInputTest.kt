package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickInputTest {
    @Test fun digitalSystemsUseStickAsDpad() {
        assertTrue(StickInput.stickIsDpad("snes"))
        assertTrue(StickInput.stickIsDpad("gba"))
        assertTrue(StickInput.stickIsDpad("fbneo"))
    }

    @Test fun analogSystemsKeepTheStick() {
        assertFalse(StickInput.stickIsDpad("psp"))
        assertFalse(StickInput.stickIsDpad("psx"))
        assertFalse(StickInput.stickIsDpad("n64"))
    }

    @Test fun ps1StickAlsoMovesDpadUnlessAnalogOnly() {
        assertTrue(StickInput.stickMovesDpad("psx", analogOnly = false))
        assertFalse(StickInput.stickMovesDpad("psx", analogOnly = true))
        assertFalse(StickInput.stickMovesDpad("psp", analogOnly = false))
        assertTrue(StickInput.stickMovesDpad("snes", analogOnly = true)) // no choice there
    }

    @Test fun dpadFromStick() {
        assertEquals(-1f, StickInput.dpadAxis(0f, -0.9f, true), 0f)
        assertEquals(1f, StickInput.dpadAxis(0f, 0.7f, true), 0f)
        assertEquals(0f, StickInput.dpadAxis(0f, 0.2f, true), 0f) // resting / drift
        assertEquals(0f, StickInput.dpadAxis(0f, 0.9f, false), 0f) // analog system: stick stays a stick
    }

    @Test fun hatWins() {
        assertEquals(1f, StickInput.dpadAxis(1f, -1f, true), 0f)
        assertEquals(-1f, StickInput.dpadAxis(-1f, 0f, false), 0f)
    }

    @Test fun triggers() {
        assertTrue(StickInput.triggerDown(1f))
        assertFalse(StickInput.triggerDown(0.1f))
    }
}
