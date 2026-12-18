package com.chombb.retroflix.core

/** How analog sticks and triggers reach each system's core. Pure Kotlin, unit tested. */
object StickInput {
    /** Systems whose core reads the analog sticks itself. Every other core only knows a D-pad. */
    private val analogSystems = setOf("psp", "psx", "n64")

    /** A stick or trigger pushed at least this far counts as pressed. */
    const val PRESS = 0.5f

    /** True when the left stick should also move the D-pad (the core has no analog stick). */
    fun stickIsDpad(systemId: String) = systemId !in analogSystems

    /** D-pad axis (-1, 0 or 1) from the hat D-pad, or the left stick when [stickIsDpad]. */
    fun dpadAxis(hat: Float, stick: Float, stickIsDpad: Boolean): Float = when {
        hat <= -PRESS -> -1f
        hat >= PRESS -> 1f
        stickIsDpad && stick <= -PRESS -> -1f
        stickIsDpad && stick >= PRESS -> 1f
        else -> 0f
    }

    /** True when an analog trigger (L2/R2 sent as an axis, not a button) is pressed. */
    fun triggerDown(value: Float) = value >= PRESS
}
