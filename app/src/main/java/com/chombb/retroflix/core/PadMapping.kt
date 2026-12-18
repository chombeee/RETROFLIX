package com.chombb.retroflix.core

import kotlin.math.abs

/** What the user sets in Setting → Controller, in the order the recording screen asks for them. */
enum class PadTarget(val label: String) {
    UP("▲ ATAS (D-pad)"), DOWN("▼ BAWAH (D-pad)"), LEFT("◀ KIRI (D-pad)"), RIGHT("▶ KANAN (D-pad)"),
    A("A  (butang kanan / ○)"), B("B  (butang bawah / ✕)"), X("X  (butang atas / △)"), Y("Y  (butang kiri / □)"),
    L1("L1"), R1("R1"), L2("L2"), R2("R2"), START("START"), SELECT("SELECT"),
    LSTICK_LEFT("Stick KIRI: tolak ke KIRI"), LSTICK_UP("Stick KIRI: tolak ke ATAS"),
    RSTICK_LEFT("Stick KANAN: tolak ke KIRI"), RSTICK_UP("Stick KANAN: tolak ke ATAS");

    val isStick get() = this == LSTICK_LEFT || this == LSTICK_UP || this == RSTICK_LEFT || this == RSTICK_UP
    val isDpad get() = this == UP || this == DOWN || this == LEFT || this == RIGHT
}

/** One thing a controller sends: a key code, or one direction of an axis. */
sealed class PadInput {
    data class Key(val code: Int) : PadInput()
    data class Axis(val axis: Int, val positive: Boolean) : PadInput()
}

/** Sticks, D-pad and pressed buttons worked out from a controller's axes. */
data class AxisState(
    val dpadX: Float, val dpadY: Float,
    val lx: Float, val ly: Float, val rx: Float, val ry: Float,
    val pressed: Set<PadTarget>,
)

/** When a moving axis counts as "pressed" while recording, compared with where it rests. */
object AxisCapture {
    const val PRESS = 0.5f
    fun pressed(value: Float, rest: Float): Boolean = abs(value - rest) >= PRESS && abs(value) >= PRESS

    /** Sticks and hat D-pads (Android AXIS_X, Y, Z, RX, RY, RZ, HAT_X, HAT_Y): always rest at 0. */
    private val CENTERED = setOf(0, 1, 11, 12, 13, 14, 15, 16)

    /**
     * Where [axis] rests, from the first value seen. That first event is usually the user pressing
     * something, so it only counts for other axes (triggers) sitting at an end (±1): a trigger at -1
     * is resting there, a hat D-pad at -1 is being pressed.
     */
    fun restFor(axis: Int, firstValue: Float): Float =
        if (axis !in CENTERED && abs(firstValue) >= 0.9f) firstValue else 0f
}

/**
 * A controller's buttons as the user recorded them. Stored per controller model as text
 * ("A=k:96;LSTICK_LEFT=a:0:-"), so it fits in Prefs and profile.txt. Pure Kotlin, unit tested.
 */
class PadMapping(val bindings: Map<PadTarget, PadInput>) {
    private val byKey: Map<Int, PadTarget> =
        bindings.entries.mapNotNull { (t, i) -> (i as? PadInput.Key)?.let { it.code to t } }.toMap()

    /** The target a key code was recorded for, or null. */
    fun keyTarget(code: Int): PadTarget? = byKey[code]

    /** This mapping with [target] set to [input]; [input] is taken away from any other target. */
    fun with(target: PadTarget, input: PadInput): PadMapping =
        PadMapping(bindings.filterValues { it != input } + (target to input))

    fun encode(): String = bindings.entries.joinToString(";") { (t, i) ->
        when (i) {
            is PadInput.Key -> "${t.name}=k:${i.code}"
            is PadInput.Axis -> "${t.name}=a:${i.axis}:${if (i.positive) "+" else "-"}"
        }
    }

    /** Sticks, D-pad and axis-bound buttons, given each axis' current value. */
    fun axisState(values: (Int) -> Float): AxisState {
        fun value(t: PadTarget): Float {
            val a = bindings[t] as? PadInput.Axis ?: return 0f
            // Recorded direction counts as negative ("left", "up"), like Android's own sticks.
            return if (a.positive) -values(a.axis) else values(a.axis)
        }
        fun down(t: PadTarget): Boolean {
            val a = bindings[t] as? PadInput.Axis ?: return false
            val v = values(a.axis)
            return if (a.positive) v >= AxisCapture.PRESS else v <= -AxisCapture.PRESS
        }
        val dx = (if (down(PadTarget.RIGHT)) 1f else 0f) - (if (down(PadTarget.LEFT)) 1f else 0f)
        val dy = (if (down(PadTarget.DOWN)) 1f else 0f) - (if (down(PadTarget.UP)) 1f else 0f)
        val pressed = PadTarget.values().filter { !it.isStick && !it.isDpad && down(it) }.toSet()
        return AxisState(dx, dy, value(PadTarget.LSTICK_LEFT), value(PadTarget.LSTICK_UP),
            value(PadTarget.RSTICK_LEFT), value(PadTarget.RSTICK_UP), pressed)
    }

    /** True when any axis is bound (the game must then read axes through this mapping). */
    val usesAxes: Boolean get() = bindings.values.any { it is PadInput.Axis }

    companion object {
        fun modelKey(vendor: Int, product: Int, name: String): String = "$vendor:$product:$name"

        /** Reads [encode]'s text; bad entries are skipped. Null when nothing usable. */
        fun parse(s: String?): PadMapping? {
            if (s.isNullOrBlank()) return null
            val out = LinkedHashMap<PadTarget, PadInput>()
            for (part in s.split(';')) {
                val (name, rest) = part.split('=', limit = 2).takeIf { it.size == 2 } ?: continue
                val target = runCatching { PadTarget.valueOf(name) }.getOrNull() ?: continue
                val f = rest.split(':')
                val input = when {
                    f.size == 2 && f[0] == "k" -> f[1].toIntOrNull()?.let { PadInput.Key(it) }
                    f.size == 3 && f[0] == "a" && (f[2] == "+" || f[2] == "-") ->
                        f[1].toIntOrNull()?.let { PadInput.Axis(it, f[2] == "+") }
                    else -> null
                } ?: continue
                out[target] = input
            }
            return if (out.isEmpty()) null else PadMapping(out)
        }
    }
}
