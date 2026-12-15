package com.catapultv.data.youtube

import com.catapultv.data.MediaItem
import com.catapultv.data.RowSource
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Ce qu'une rangée YouTube montre. */
enum class YouTubeContent(val label: String) {
    SUBSCRIPTIONS("Abonnements"),
    TRENDING("Tendances · Canada"),
    LIKED("Vidéos aimées"),
    PLAYLIST("Playlist"),
}

/**
 * Les éléments d'une rangée YouTube, page par page. Sans compte connecté (ou sans identifiants Google),
 * une seule carte qui explique quoi faire.
 */
class YouTubeSource(
    private val content: YouTubeContent,
    private val playlistId: String?,
    private val account: YouTubeAccount,
    private val feeds: SubscriptionFeedCache,
) : RowSource {
    private var nextToken: String? = null
    private var done = false
    private var cursor = 0 // abonnements : prochain identifiant du fil à demander
    private val seen = HashSet<String>() // une vidéo en double (playlist) ferait deux fois la même clé

    override suspend fun loadPage(offset: Int, limit: Int): List<MediaItem> {
        if (offset == 0) { nextToken = null; done = false; cursor = 0; seen.clear() }
        // Les Shorts sont retirés : une page peut arriver presque vide, on lit alors les suivantes pour la compléter.
        val items = mutableListOf<MediaItem>()
        for (round in 1..MAX_ROUNDS) {
            val page = load(offset + items.size, limit) ?: break
            page.filterTo(items) { seen.add(it.id) }
            if (items.size >= limit) break
        }
        return items
    }

    /** Une page (parfois vide, si elle n'avait que des Shorts), ou null quand il n'y a plus rien. */
    private suspend fun load(offset: Int, limit: Int): List<MediaItem>? {
        if (!account.configured) return message(offset, "Identifiants Google manquants",
            "Ajoute youtube.clientId et youtube.clientSecret dans local.properties, puis recompile (voir docs/PROGRESS.md, étape 7).")
        if (!account.connected) return message(offset, "YouTube non connecté",
            "Va dans Réglages (⚙) > Compte YouTube pour connecter ton compte.")
        val api = account.api
        return when (content) {
            YouTubeContent.SUBSCRIPTIONS -> subscriptionPage(api, limit)
            YouTubeContent.TRENDING -> tokenPage { api.trending(it, limit) }
            YouTubeContent.LIKED -> tokenPage { api.liked(it, limit) }
            YouTubeContent.PLAYLIST -> tokenPage { api.playlist(playlistId ?: return null, it, limit) }
        }
    }

    /** Abonnements : on avance dans le fil ; les vidéos supprimées entre-temps sont sautées. */
    private suspend fun subscriptionPage(api: YouTubeApi, limit: Int): List<MediaItem>? {
        val ids = feeds.ids(api)
        while (cursor < ids.size) {
            val chunk = ids.subList(cursor, minOf(cursor + limit, ids.size))
            cursor += chunk.size
            val items = api.videos(chunk)
            if (items.isNotEmpty()) return items
        }
        return null
    }

    /** Pages à jeton : la page suivante part du jeton gardé (les pages sont demandées dans l'ordre). */
    private suspend inline fun tokenPage(load: (String?) -> YouTubeApi.Page): List<MediaItem>? {
        if (done) return null
        val page = load(nextToken)
        nextToken = page.next
        if (page.next == null) done = true
        return page.items
    }

    private fun message(offset: Int, title: String, summary: String): List<MediaItem>? =
        if (offset > 0) null
        else listOf(MediaItem(id = "yt-message", title = title, meta = "YouTube", summary = summary, credits = ""))

    private companion object {
        const val MAX_ROUNDS = 5 // une playlist remplie de Shorts ne doit pas épuiser le quota
    }
}

/**
 * Fil des abonnements (identifiants des vidéos récentes), gardé 30 min : le recalculer lit le flux de chaque chaîne.
 * Partagé par toutes les rangées « Abonnements ».
 */
class SubscriptionFeedCache {
    private val mutex = Mutex()
    private var ids: List<String> = emptyList()
    private var loadedAt = 0L

    suspend fun ids(api: YouTubeApi): List<String> = mutex.withLock {
        if (ids.isEmpty() || System.currentTimeMillis() - loadedAt > MAX_AGE_MS) {
            ids = api.subscriptionFeed(api.subscriptions())
            loadedAt = System.currentTimeMillis()
        }
        ids
    }

    fun clear() {
        ids = emptyList()
    }

    private companion object {
        const val MAX_AGE_MS = 30 * 60_000L
    }
}
