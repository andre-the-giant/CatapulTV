package com.catapultv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * État d'une rangée : éléments déjà chargés, chargement par pages de [PAGE_SIZE].
 * Quand on arrive à [PREFETCH_DISTANCE] éléments de la fin, on charge la page suivante en avance.
 * Une erreur ne marque pas la fin : la page sera redemandée au prochain déplacement.
 */
class RowState(val row: HomeRow) {
    val items = mutableStateListOf<MediaItem>()
    private var endReached by mutableStateOf(false)
    private var failed by mutableStateOf(false)
    private val mutex = Mutex()

    /** Rangée sans rien à montrer (source vide ou en erreur) : l'accueil la masque. */
    val isHidden: Boolean get() = items.isEmpty() && (endReached || failed)

    suspend fun loadMore() {
        if (endReached || mutex.isLocked) return
        mutex.withLock {
            try {
                val page = row.source.loadPage(items.size, PAGE_SIZE)
                failed = false
                if (page.isEmpty()) endReached = true else items.addAll(page)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("CatapulTV", "Rangée « ${row.title} » : ${e.message}")
                failed = true
            }
        }
    }

    fun needsMore(focusedIndex: Int) = !endReached && focusedIndex >= items.size - PREFETCH_DISTANCE

    companion object {
        const val PAGE_SIZE = 10
        const val PREFETCH_DISTANCE = 5
    }
}
