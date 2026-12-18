package com.chombb.retroflix.core

import kotlin.math.abs

/**
 * Picks the TV output mode for a game. Most games run at 60 frames a second; when the TV box
 * outputs 50 Hz (common in Malaysia / PAL), LibretroDroid can't follow the screen's refresh and
 * paces frames with a timer instead, so every few frames one is shown twice or dropped: the game
 * jerks now and then. Switching the output to ~60 Hz at the same resolution makes every game
 * frame match one screen refresh. Pure Kotlin, unit tested.
 */
object DisplayModes {
    data class Mode(val id: Int, val width: Int, val height: Int, val hz: Float)

    /** Close enough to count as the same rate (LibretroDroid's own tolerance is similar). */
    private const val TOLERANCE = 0.5f

    /** The mode to ask for, or null when the current one is already right or nothing better exists. */
    fun pick(current: Mode, supported: List<Mode>, contentHz: Float = 60f): Mode? {
        if (abs(current.hz - contentHz) < TOLERANCE) return null
        return supported
            .filter { it.width == current.width && it.height == current.height && abs(it.hz - contentHz) < TOLERANCE }
            .minByOrNull { abs(it.hz - contentHz) }
    }
}
