package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerPortsTest {
    private val pad = PlayerPorts.Device(id = 7, vendor = 0x2dc8, product = 0x6001)
    private val pad2 = PlayerPorts.Device(id = 9, vendor = 0x2dc8, product = 0x6001)

    @Test fun firstControllerUsedIsPlayerOne() {
        val p = PlayerPorts()
        assertEquals(0, p.onButton(pad))
        assertEquals(0, p.onMotion(pad, active = true))
    }

    @Test fun phantomJoystickThatOnlyRestsNeverTakesPlayerOne() {
        val p = PlayerPorts()
        val phantom = PlayerPorts.Device(id = 3)
        assertEquals(-1, p.onMotion(phantom, active = false))
        assertEquals(0, p.onButton(pad))
        assertEquals(0, p.onMotion(pad, active = true)) // stick reaches player 1 (what PSP reads)
    }

    @Test fun stickMovedBeforeAnyButtonStillPlayerOne() {
        val p = PlayerPorts()
        assertEquals(0, p.onMotion(pad, active = true))
        assertEquals(0, p.onButton(pad))
    }

    @Test fun stickHalfOfSameControllerSharesItsPlayer() {
        val p = PlayerPorts()
        val sticks = PlayerPorts.Device(id = 8, vendor = pad.vendor, product = pad.product)
        assertEquals(0, p.onButton(pad))
        assertEquals(0, p.onMotion(sticks, active = true))
        assertEquals(0, p.onMotion(sticks, active = false)) // releasing the stick goes to the same player
    }

    @Test fun twoIdenticalControllersAreTwoPlayers() {
        val p = PlayerPorts()
        assertEquals(0, p.onButton(pad))
        assertEquals(1, p.onButton(pad2))
        assertEquals(1, p.onMotion(pad2, active = true))
        assertEquals(0, p.onMotion(pad, active = true))
    }

    @Test fun unknownStickDeviceGetsItsOwnPlayer() {
        val p = PlayerPorts()
        assertEquals(0, p.onButton(pad))
        assertEquals(1, p.onMotion(PlayerPorts.Device(id = 20, vendor = 1, product = 2), active = true))
    }

    @Test fun unpluggingMovesPlayersUp() {
        val p = PlayerPorts()
        p.onButton(pad)
        p.onButton(pad2)
        p.forget(pad.id)
        assertEquals(0, p.onButton(pad2))
    }
}
