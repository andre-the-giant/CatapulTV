package com.catapultv.data

import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * État d'une rangée : éléments déjà chargés, chargement par pages de [PAGE_SIZE].
 * Quand on arrive à [PREFETCH_DISTANCE] éléments de la fin, on charge la page suivante en avance.
 */
class RowState(val row: HomeRow) {
    val items = mutableStateListOf<MediaItem>()
    private var endReached = false
    private val mutex = Mutex()

    suspend fun loadMore() {
        if (endReached || mutex.isLocked) return
        mutex.withLock {
            val page = runCatching { row.source.loadPage(items.size, PAGE_SIZE) }.getOrDefault(emptyList())
            if (page.isEmpty()) endReached = true else items.addAll(page)
        }
    }

    fun needsMore(focusedIndex: Int) = !endReached && focusedIndex >= items.size - PREFETCH_DISTANCE

    companion object {
        const val PAGE_SIZE = 10
        const val PREFETCH_DISTANCE = 5
    }
}
