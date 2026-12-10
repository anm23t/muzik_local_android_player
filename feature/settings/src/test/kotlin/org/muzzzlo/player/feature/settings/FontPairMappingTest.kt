package org.muzzzlo.player.feature.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.designsystem.theme.TypefacePair
import org.muzzzlo.player.core.model.FontPair

class FontPairMappingTest {
    @Test
    fun `each setting maps onto the design system pair of the same name`() {
        FontPair.entries.forEach { assertEquals(it.name, it.typefaces().name) }
    }

    @Test
    fun `every design system pair can be chosen`() {
        assertEquals(TypefacePair.entries.toSet(), FontPair.entries.map { it.typefaces() }.toSet())
    }
}
