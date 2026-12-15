package com.catapultv.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class HighlightsTest {
    private fun item(id: String, title: String = id, meta: String = "2026 · 1 h 49") =
        MediaItem(id = id, title = title, meta = meta, summary = "", credits = "")

    private fun ids(vararg lists: List<MediaItem>, count: Int = 10) = mixHighlights(lists.toList(), count).map { it.id }

    @Test fun `une rangee apres l'autre, dix au total`() {
        val rows = listOf("a", "b", "c").map { r -> List(10) { item("$r$it") } }
        assertEquals(listOf("a0", "b0", "c0", "a1", "b1", "c1", "a2", "b2", "c2", "a3"), ids(*rows.toTypedArray()))
    }

    @Test fun `une rangee courte est completee par les autres`() {
        assertEquals(listOf("a0", "b0", "b1", "b2"), ids(listOf(item("a0")), List(3) { item("b$it") }, count = 4))
        assertEquals(emptyList<String>(), ids())
    }

    @Test fun `pas de doublon, meme sur deux serveurs`() {
        val mine = listOf(item("s1-1", "Dune", "2021 · 2 h 35"), item("s1-2", "Alien"))
        val friend = listOf(item("s2-9", "dune", "2021 · 2 h 36"), item("s2-8", "Dune", "1984 · 2 h 17"), item("s1-2", "Alien"))
        assertEquals(listOf("s1-1", "s1-2", "s2-8"), ids(mine, friend))
    }

    @Test fun `une rangee en erreur est ignoree et chaque element garde son appli`() = runBlocking {
        fun row(pkg: String, wide: Boolean, source: RowSource) = HomeRow(pkg, pkg, pkg, source, wide = wide)
        val rows = listOf(
            row("plex", false) { _, _ -> listOf(item("p")) },
            row("panne", false) { _, _ -> throw java.io.IOException("serveur éteint") },
            row("youtube", true) { _, _ -> listOf(item("y")) },
        )
        val source = HighlightsSource(rows, CoroutineScope(Dispatchers.Default))
        assertEquals(
            listOf("p" to ItemOrigin("plex", false), "y" to ItemOrigin("youtube", true)),
            source.loadPage(0, 10).map { it.id to it.origin },
        )
        assertEquals(emptyList<MediaItem>(), source.loadPage(10, 10))
    }
}
