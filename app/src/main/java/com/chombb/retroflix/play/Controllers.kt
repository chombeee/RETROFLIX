package com.chombb.retroflix.play

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent

/**
 * Decides which player each input device controls.
 *
 * Android numbers every device that looks like a gamepad, and a TV remote can take number 1, which
 * would push the real controller to player 2. Here only real controllers (analog sticks, or X and Y
 * buttons) get player numbers, in the order Android numbered them, so the first controller is
 * always player 1. The remote is never a controller: it simply plays as player 1 too.
 */
object Controllers {
    /** Devices seen pressing a controller-only button (a remote never has these). */
    private val seen = java.util.Collections.synchronizedSet(HashSet<Int>())

    /** Controller-only buttons: a TV remote sends D-pad / OK / BACK / MENU instead. */
    fun isControllerButton(keyCode: Int) = KeyEvent.isGamepadButton(keyCode)

    /** Remember that [device] pressed a controller button (some pads report no stick and no X/Y). */
    fun noteButton(device: InputDevice?, keyCode: Int) {
        if (device != null && !device.isVirtual && isControllerButton(keyCode)) seen += device.id
    }

    /**
     * True for a physical game controller, false for a TV remote, keyboard or air mouse.
     * Some pads (source 0x701: gamepad + keyboard + D-pad, no analog stick) report neither a
     * stick nor X/Y: they count as soon as they press any controller button.
     */
    fun isController(device: InputDevice?): Boolean {
        if (device == null || device.isVirtual) return false
        if (device.id in seen || mappingFor(device) != null) return true
        val s = device.sources
        if (s and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK) return true
        if (s and InputDevice.SOURCE_GAMEPAD != InputDevice.SOURCE_GAMEPAD) return false
        val keys = device.hasKeys(KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1)
        return keys.any { it }
    }

    /** Key the recorded buttons are saved under (Setting → Controller): same model = same buttons. */
    fun modelKey(d: InputDevice): String = com.chombb.retroflix.core.PadMapping.modelKey(d.vendorId, d.productId, d.name ?: "")

    /** Recorded buttons per controller model (Setting → Controller), read once when the game starts. */
    @Volatile private var mappings: Map<String, com.chombb.retroflix.core.PadMapping> = emptyMap()

    /** Per device id, so a stick moving 100 times a second doesn't rebuild the model key each time. */
    private val byDevice = java.util.concurrent.ConcurrentHashMap<Int, com.chombb.retroflix.core.PadMapping>()
    /** Cached "no mapping" (ConcurrentHashMap can't hold null). */
    private val NONE = com.chombb.retroflix.core.PadMapping(emptyMap())

    fun loadMappings(prefs: com.chombb.retroflix.settings.Prefs) {
        mappings = prefs.padMappedModels().mapNotNull { k -> prefs.padMapping(k)?.let { k to it } }.toMap()
        byDevice.clear()
    }

    /** The buttons the user recorded for [device]'s model, or null (default layout). */
    fun mappingFor(device: InputDevice?): com.chombb.retroflix.core.PadMapping? {
        if (device == null || device.isVirtual || mappings.isEmpty()) return null
        return byDevice.getOrPut(device.id) { mappings[modelKey(device)] ?: NONE }.takeIf { it !== NONE }
    }

    /** RetroPad key a recorded target presses (null for stick directions, which are axes). */
    fun retroKeyFor(t: com.chombb.retroflix.core.PadTarget): Int? = when (t) {
        com.chombb.retroflix.core.PadTarget.UP -> KeyEvent.KEYCODE_DPAD_UP
        com.chombb.retroflix.core.PadTarget.DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
        com.chombb.retroflix.core.PadTarget.LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
        com.chombb.retroflix.core.PadTarget.RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
        // RetroPad: A = right, B = bottom, X = top, Y = left (what LibretroDroid's BUTTON_* mean).
        com.chombb.retroflix.core.PadTarget.A -> KeyEvent.KEYCODE_BUTTON_A
        com.chombb.retroflix.core.PadTarget.B -> KeyEvent.KEYCODE_BUTTON_B
        com.chombb.retroflix.core.PadTarget.X -> KeyEvent.KEYCODE_BUTTON_X
        com.chombb.retroflix.core.PadTarget.Y -> KeyEvent.KEYCODE_BUTTON_Y
        com.chombb.retroflix.core.PadTarget.L1 -> KeyEvent.KEYCODE_BUTTON_L1
        com.chombb.retroflix.core.PadTarget.R1 -> KeyEvent.KEYCODE_BUTTON_R1
        com.chombb.retroflix.core.PadTarget.L2 -> KeyEvent.KEYCODE_BUTTON_L2
        com.chombb.retroflix.core.PadTarget.R2 -> KeyEvent.KEYCODE_BUTTON_R2
        com.chombb.retroflix.core.PadTarget.START -> KeyEvent.KEYCODE_BUTTON_START
        com.chombb.retroflix.core.PadTarget.SELECT -> KeyEvent.KEYCODE_BUTTON_SELECT
        else -> null
    }

    /** Player numbers in order of first use (see [PlayerPorts]); one game per process. */
    private val ports = com.chombb.retroflix.core.PlayerPorts()
    private val logged = java.util.Collections.synchronizedSet(HashSet<Int>())

    private fun dev(d: InputDevice) = com.chombb.retroflix.core.PlayerPorts.Device(d.id, d.vendorId, d.productId)

    /** Player port (0 = player 1) for a controller button, or -1 if [device] is not a controller. */
    fun buttonPort(device: InputDevice?): Int {
        if (!isController(device)) return -1
        return ports.onButton(dev(device!!)).also { log(device, it, "button") }
    }

    /** Player port for stick / hat movement, or -1 (not a controller, or a never-used device resting). */
    fun motionPort(device: InputDevice?, active: Boolean): Int {
        if (!isController(device)) return -1
        return ports.onMotion(dev(device!!), active).also { if (it >= 0) log(device, it, "stick") }
    }

    /** Once per device: what it is and which player it got (shows up in retroflix_log.txt). */
    private fun log(d: InputDevice, port: Int, via: String) {
        if (!logged.add(d.id * 31 + port)) return
        android.util.Log.i("RetroFlix", "Input: '${d.name}' id=${d.id} vid=${d.vendorId} pid=${d.productId} " +
            "sources=0x${Integer.toHexString(d.sources)} ctrlNo=${d.controllerNumber} -> player ${port + 1} (first $via)")
    }

    /** Every input device, logged when a game starts. */
    fun logAll() {
        for (id in InputDevice.getDeviceIds()) {
            val d = InputDevice.getDevice(id) ?: continue
            val axes = d.motionRanges.joinToString(",") { MotionEvent.axisToString(it.axis).removePrefix("AXIS_") }
            android.util.Log.i("RetroFlix", "Device: '${d.name}' id=$id vid=${d.vendorId} pid=${d.productId} " +
                "sources=0x${Integer.toHexString(d.sources)} ctrlNo=${d.controllerNumber} controller=${isController(d)} axes=[$axes]")
        }
    }

    /** Buttons passed to the game. Android's A/B and X/Y sit the other way round from RetroPad's. */
    fun retroKey(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BUTTON_B
        KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BUTTON_A
        KeyEvent.KEYCODE_BUTTON_X -> KeyEvent.KEYCODE_BUTTON_Y
        KeyEvent.KEYCODE_BUTTON_Y -> KeyEvent.KEYCODE_BUTTON_X
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START,
        KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_R2,
        KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR -> keyCode
        else -> null
    }
}
