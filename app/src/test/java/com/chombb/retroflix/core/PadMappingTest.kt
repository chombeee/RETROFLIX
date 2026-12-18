package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PadMappingTest {
    private val empty = PadMapping(emptyMap())

    @Test fun encodeParseRoundTrip() {
        val m = empty.with(PadTarget.A, PadInput.Key(96)).with(PadTarget.LSTICK_LEFT, PadInput.Axis(0, false))
        val back = PadMapping.parse(m.encode())!!
        assertEquals(m.bindings, back.bindings)
    }

    @Test fun parseIgnoresGarbage() {
        val m = PadMapping.parse("x;;A=k:;B=k:97;NOPE=k:5;UP=a:16:?")!!
        assertEquals(mapOf(PadTarget.B to PadInput.Key(97)), m.bindings)
        assertNull(PadMapping.parse(null))
        assertNull(PadMapping.parse(""))
    }

    @Test fun rebindingMovesButton() {
        val m = empty.with(PadTarget.A, PadInput.Key(96)).with(PadTarget.B, PadInput.Key(96))
        assertEquals(PadTarget.B, m.keyTarget(96))
        assertFalse(PadTarget.A in m.bindings)
    }

    @Test fun translatesToStartSelect() {
        val m = empty.with(PadTarget.START, PadInput.Key(108)).with(PadTarget.SELECT, PadInput.Key(188))
        assertEquals(PadTarget.START, m.keyTarget(108))
        assertEquals(PadTarget.SELECT, m.keyTarget(188))
        assertNull(m.keyTarget(1))
    }

    @Test fun axisStickAndDpad() {
        val m = empty.with(PadTarget.LSTICK_LEFT, PadInput.Axis(0, false))
            .with(PadTarget.LSTICK_UP, PadInput.Axis(1, false))
            .with(PadTarget.UP, PadInput.Axis(16, false))
            .with(PadTarget.L2, PadInput.Axis(17, true))
        val values = mapOf(0 to -1f, 1 to 0.8f, 16 to -1f, 17 to 0.9f)
        val s = m.axisState { values[it] ?: 0f }
        assertEquals(-1f, s.lx, 0f)
        assertEquals(0.8f, s.ly, 0.001f) // pushed down
        assertEquals(-1f, s.dpadY, 0f)
        assertTrue(PadTarget.L2 in s.pressed)
        assertTrue(PadTarget.UP !in s.pressed) // D-pad goes through dpadX/Y
    }

    @Test fun restingTriggerIsNotAPress() {
        assertFalse(AxisCapture.pressed(-1f, rest = -1f))
        assertTrue(AxisCapture.pressed(1f, rest = -1f))
        assertFalse(AxisCapture.pressed(0.2f, rest = 0f))
        assertTrue(AxisCapture.pressed(-0.9f, rest = 0f))
    }

    @Test fun modelKeyIsStable() =
        assertEquals("1:2:USB Gamepad", PadMapping.modelKey(1, 2, "USB Gamepad"))

    @Test fun hatPressedOnFirstEventRestsAtZero() {
        // D-pad as hat axes jumps straight to -1: that first event must not become the rest value.
        assertEquals(0f, AxisCapture.restFor(16, -1f), 0f) // HAT_Y
        assertEquals(0f, AxisCapture.restFor(0, -0.7f), 0f) // stick X pushed on first event
        assertTrue(AxisCapture.pressed(-1f, AxisCapture.restFor(16, -1f)))
    }

    @Test fun triggerRestingAtMinusOneKeepsItsRest() {
        assertEquals(-1f, AxisCapture.restFor(17, -1f), 0f) // LTRIGGER resting at -1
        assertEquals(0f, AxisCapture.restFor(17, 0.3f), 0f)
    }
}
