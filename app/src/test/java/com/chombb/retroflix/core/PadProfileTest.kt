package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PadProfileTest {
    @Test fun padMappingSurvivesProfileFile() {
        val m = PadMapping(emptyMap()).with(PadTarget.A, PadInput.Key(96)).with(PadTarget.LSTICK_UP, PadInput.Axis(1, false))
        val key = "pad_" + PadMapping.modelKey(1118, 736, "Xbox Wireless Controller")
        val back = Profile.decode(Profile.encode(mapOf(key to m.encode())))!!
        assertEquals(m.bindings, PadMapping.parse(back[key])!!.bindings)
    }
}
