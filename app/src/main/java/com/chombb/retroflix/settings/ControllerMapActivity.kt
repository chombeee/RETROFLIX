package com.chombb.retroflix.settings

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.chombb.retroflix.core.AxisCapture
import com.chombb.retroflix.core.PadInput
import com.chombb.retroflix.core.PadMapping
import com.chombb.retroflix.core.PadTarget
import com.chombb.retroflix.play.Controllers
import com.chombb.retroflix.ui.Fonts
import kotlin.math.abs

/**
 * Setting → Controller → set buttons. Asks for each [PadTarget] in turn and records whatever the
 * chosen controller sends: any key code, or one direction of any axis. Keys and axes from other
 * devices (the TV remote) steer the screen: OK skips a button the controller doesn't have,
 * BACK cancels. Saved per controller model, so every game uses it.
 */
class ControllerMapActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var title: TextView
    private lateinit var big: TextView
    private lateinit var hint: TextView

    /** Controller being set, or -1 while waiting for the user to press something on it. */
    private var deviceId = -1
    private var step = 0
    private var mapping = PadMapping(emptyMap())
    /** Where each axis rests (triggers often rest at -1), captured on its first event. */
    private val rest = HashMap<Int, Float>()
    /** After an axis was recorded, wait until every axis is back at rest before the next step. */
    private var waitRelease = false
    /**
     * Many pads send L2/R2 (or the D-pad) as a key AND an axis at once: after recording one,
     * the other must not be taken for the next button.
     */
    private var lastRecord = 0L
    private fun tooSoon() = android.os.SystemClock.uptimeMillis() - lastRecord < SETTLE_MS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        title = text(26f)
        big = text(40f)
        hint = text(18f).apply { alpha = 0.7f }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xFF101010.toInt())
            addView(title); addView(big); addView(hint)
        })
        Fonts.apply(title); Fonts.apply(big); Fonts.apply(hint)
        val id = intent.getIntExtra(EXTRA_DEVICE, -1)
        if (id >= 0 && InputDevice.getDevice(id) != null) choose(id) else show()
    }

    private fun text(size: Float) = TextView(this).apply {
        setTextColor(0xFFFFFFFF.toInt())
        textSize = size
        gravity = Gravity.CENTER
        tag = "font:opensans_semibold"
        setPadding(40, 20, 40, 20)
    }

    private fun device(): InputDevice? = InputDevice.getDevice(deviceId)

    private fun choose(id: Int) {
        deviceId = id
        step = 0
        rest.clear()
        // Start from what was saved before, so a skipped button keeps its old setting.
        mapping = device()?.let { prefs.padMapping(Controllers.modelKey(it)) } ?: PadMapping(emptyMap())
        show()
    }

    private fun show() {
        val targets = PadTarget.values()
        if (deviceId < 0) {
            title.text = "Set butang controller"
            big.text = "Tekan mana-mana butang pada controller yang nak diset"
            hint.text = "Tekan butang A / B / START pada controller (bukan remote)     BACK di remote = batal"
            return
        }
        title.text = "Set butang: ${device()?.name ?: "controller"}"
        big.text = "Tekan butang untuk:\n${targets[step].label}"
        hint.text = "(${step + 1} / ${targets.size})     OK di remote = langkau  ·  BACK di remote = batal"
    }

    private fun record(input: PadInput) {
        lastRecord = android.os.SystemClock.uptimeMillis()
        waitRelease = true
        mapping = mapping.with(PadTarget.values()[step], input)
        next()
    }

    private fun next() {
        step++
        if (step < PadTarget.values().size) return show()
        val d = device()
        if (d != null) {
            prefs.setPadMapping(Controllers.modelKey(d), mapping)
            Toast.makeText(this, "Controller disimpan: ${d.name}", Toast.LENGTH_LONG).show()
        }
        finish()
    }

    private fun isOk(code: Int) = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER ||
        code == KeyEvent.KEYCODE_NUMPAD_ENTER

    /**
     * Only a controller may be chosen, never the TV remote (a real device too): a gamepad button,
     * or a device that is a gamepad / joystick. The remote's D-pad, OK, MENU and BACK never choose.
     */
    private fun looksLikeController(d: InputDevice?, code: Int): Boolean {
        if (d == null || d.isVirtual) return false
        if (KeyEvent.isGamepadButton(code) || Controllers.isController(d)) return true
        val s = d.sources
        val padLike = s and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
            s and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK
        val remoteKey = isOk(code) || code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_MENU ||
            code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN ||
            code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
        return padLike && !remoteKey
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return true
        val code = event.keyCode
        val fromTarget = deviceId >= 0 && event.deviceId == deviceId
        when {
            fromTarget && code == KeyEvent.KEYCODE_UNKNOWN ->
                hint.text = "Butang ini tak dikenali oleh Android. Cuba butang lain, atau OK di remote = langkau"
            fromTarget -> if (!tooSoon()) record(PadInput.Key(code))
            code == KeyEvent.KEYCODE_BACK -> finish()
            deviceId >= 0 && isOk(code) -> next() // skip
            deviceId < 0 && looksLikeController(event.device, code) -> choose(event.deviceId)
        }
        return true
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val d = event.device ?: return true
        if (event.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK) return true
        if (deviceId < 0) {
            // A drifting stick on an idle pad must not choose it: only a real push does.
            val pushed = d.motionRanges.any { abs(event.getAxisValue(it.axis)) >= AxisCapture.PRESS }
            if (d.isVirtual || !pushed) return true
            choose(d.id)
        }
        if (d.id != deviceId) return true
        val axes = d.motionRanges.map { it.axis }.distinct()
        for (a in axes) if (a !in rest) rest[a] = AxisCapture.restFor(a, event.getAxisValue(a))
        if (waitRelease) {
            if (axes.all { abs(event.getAxisValue(it) - (rest[it] ?: 0f)) < 0.3f }) {
                waitRelease = false
            } else if (android.os.SystemClock.uptimeMillis() - lastRecord > RELEASE_TIMEOUT_MS) {
                // Still not back after a while: a trigger whose resting place was guessed wrong.
                // Take where the non-centred axes are now as their rest, so recording can go on.
                for (a in axes) if (AxisCapture.restFor(a, 1f) != 0f) rest[a] = event.getAxisValue(a)
                waitRelease = false
            }
            return true
        }
        if (tooSoon()) return true
        val moved = axes.firstOrNull { AxisCapture.pressed(event.getAxisValue(it), rest[it] ?: 0f) } ?: return true
        record(PadInput.Axis(moved, event.getAxisValue(moved) > 0))
        return true
    }

    companion object {
        const val EXTRA_DEVICE = "device"
        private const val SETTLE_MS = 400L
        private const val RELEASE_TIMEOUT_MS = 1500L
    }
}
