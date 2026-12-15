package com.catapultv.data.youtube

import org.junit.Assert.assertEquals
import org.junit.Test

class ShortsTest {
    @Test fun `seules les videos de trois minutes au plus peuvent etre des Shorts`() {
        listOf("PT14S", "PT1M", "PT3M").forEach { assertEquals(it, true, canBeShort(it)) }
        // Plus longue, en direct (durée nulle), illisible.
        listOf("PT3M30S", "PT1H2M3S", "P0D", "PT0S", "").forEach { assertEquals(it, false, canBeShort(it)) }
    }
}
