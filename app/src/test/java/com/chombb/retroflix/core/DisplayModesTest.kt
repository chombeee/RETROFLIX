package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisplayModesTest {
    private val p50 = DisplayModes.Mode(1, 1920, 1080, 50f)
    private val p60 = DisplayModes.Mode(2, 1920, 1080, 60f)
    private val p5994 = DisplayModes.Mode(3, 1920, 1080, 59.94f)
    private val uhd60 = DisplayModes.Mode(4, 3840, 2160, 60f)

    @Test fun switches50HzTo60() = assertEquals(p60, DisplayModes.pick(p50, listOf(p50, p60, uhd60)))

    @Test fun accepts5994() = assertEquals(p5994, DisplayModes.pick(p50, listOf(p50, p5994)))

    @Test fun keepsAlready60() = assertNull(DisplayModes.pick(p60, listOf(p50, p60)))

    @Test fun neverChangesResolution() = assertNull(DisplayModes.pick(p50, listOf(p50, uhd60)))

    @Test fun nothingToPick() = assertNull(DisplayModes.pick(p50, listOf(p50)))
}
