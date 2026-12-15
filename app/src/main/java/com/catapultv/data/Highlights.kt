package com.catapultv.data

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/** Nombre de films, séries ou vidéos dans les highlights. */
const val HIGHLIGHTS_COUNT = 10

/**
 * Les highlights : les derniers éléments des [rows] étoilées, mélangés (voir [mixHighlights]).
 * Une rangée en erreur est ignorée. Une rangée lente (serveur Plex éteint…) n'est pas attendue plus de
 * [PATIENCE_MS] si les autres ont répondu ; son chargement, dans [scope], n'est jamais annulé : les rangées
 * normales attendent la même connexion au serveur.
 */
class HighlightsSource(private val rows: List<HomeRow>, private val scope: CoroutineScope) : RowSource {
    override suspend fun loadPage(offset: Int, limit: Int): List<MediaItem> {
        if (offset > 0) return emptyList()
        val loads = rows.map { row -> scope.async { load(row) } }
        withTimeoutOrNull(PATIENCE_MS) { loads.awaitAll() }
        val ready = loads.filter { it.isCompleted }.mapNotNull { it.await() }
        val lists = if (ready.any { it.isNotEmpty() }) ready else loads.awaitAll().filterNotNull()
        if (lists.isEmpty()) throw IOException("aucune rangée étoilée ne répond")
        return mixHighlights(lists, HIGHLIGHTS_COUNT)
    }

    /** Les premiers éléments d'une rangée, ou null si elle est en erreur. */
    private suspend fun load(row: HomeRow): List<MediaItem>? = try {
        val origin = ItemOrigin(row.appPackage, row.wide)
        row.source.loadPage(0, HIGHLIGHTS_COUNT).map { it.copy(origin = origin) }
    } catch (e: Exception) {
        Log.w("CatapulTV", "Highlights, « ${row.title} » : ${e.message}")
        null
    }

    private companion object {
        const val PATIENCE_MS = 4_000L
    }
}

/**
 * Mélange des rangées : le premier élément de chacune, puis le deuxième de chacune, etc., jusqu'à [count].
 * Sans doublon : ni le même élément, ni le même titre de la même année (un film présent sur deux serveurs).
 */
fun mixHighlights(lists: List<List<MediaItem>>, count: Int): List<MediaItem> {
    val longest = lists.maxOfOrNull { it.size } ?: 0
    return (0 until longest).asSequence()
        .flatMap { rank -> lists.asSequence().mapNotNull { it.getOrNull(rank) } }
        .distinctBy { it.id }
        .distinctBy { it.title.lowercase() to it.meta.substringBefore(" · ") }
        .take(count)
        .toList()
}
