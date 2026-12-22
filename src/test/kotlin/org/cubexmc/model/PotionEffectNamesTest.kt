package org.cubexmc.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PotionEffectNamesTest {
    @Test
    fun `renamed effects also try the name used before 1_20_5`() {
        assertEquals(listOf("STRENGTH", "INCREASE_DAMAGE"), PotionEffectNames.candidates(" strength "))
        assertEquals(listOf("JUMP_BOOST", "JUMP"), PotionEffectNames.candidates("JUMP_BOOST"))
    }

    @Test
    fun `other names are used as written`() {
        assertEquals(listOf("SPEED"), PotionEffectNames.candidates("speed"))
        assertEquals(listOf("INCREASE_DAMAGE"), PotionEffectNames.candidates("INCREASE_DAMAGE"))
    }
}
