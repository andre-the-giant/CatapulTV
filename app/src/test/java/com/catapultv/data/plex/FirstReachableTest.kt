package com.catapultv.data.plex

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureTimeMillis

class FirstReachableTest {
    private val scope = CoroutineScope(Dispatchers.IO)
    private fun probe(ms: Long, ok: Boolean) = scope.async { delay(ms); ok }
    /** Comme une connexion réseau bloquée : sourde à l'annulation. */
    private fun stuck(ms: Long) = scope.async { Thread.sleep(ms); true }

    @Test fun `la mieux classee gagne si elle repond a temps`() = runBlocking {
        assertEquals(0, firstReachable(listOf(probe(100, true), probe(5, true)), 2_000, 1_000))
    }

    @Test fun `une adresse locale injoignable ne fait pas attendre`() = runBlocking {
        val ms = measureTimeMillis {
            assertEquals(1, firstReachable(listOf(stuck(3_000), probe(5, true)), 5_000, 100))
        }
        assertTrue("$ms ms", ms < 1_500)
    }

    @Test fun `un serveur muet est abandonne a l'heure dite`() = runBlocking {
        val ms = measureTimeMillis { assertNull(firstReachable(listOf(stuck(3_000), stuck(3_000)), 200, 100)) }
        assertTrue("$ms ms", ms < 1_500)
    }

    @Test fun `tous les essais echouent`() = runBlocking {
        assertNull(firstReachable(listOf(probe(5, false), probe(10, false)), 2_000, 1_000))
        assertNull(firstReachable(emptyList(), 2_000, 1_000))
        assertEquals(1, firstReachable(listOf(probe(5, false), probe(10, true)), 2_000, 1_000))
    }
}
