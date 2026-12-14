package com.catapultv.data.plex

import android.util.Log
import com.catapultv.data.MediaItem
import com.catapultv.data.RowSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** Les bibliothèques films/séries d'un serveur, ou la raison pour laquelle on n'a pas pu les lire. */
data class PlexLibraries(val server: PlexServer, val sections: List<PlexSection>, val error: String?)

/**
 * Une session Plex : la liste des serveurs (lue une fois sur plex.tv) et, pour chacun,
 * l'adresse qui répond (cherchée au premier besoin puis gardée).
 */
class PlexSession(val api: PlexApi, private val token: String) {
    private val mutex = Mutex()
    private var servers: List<PlexServer>? = null
    private val connections = mutableMapOf<String, CompletableDeferred<PlexConnection?>>()

    suspend fun servers(): List<PlexServer> = mutex.withLock {
        servers ?: api.servers(token).also { servers = it }
    }

    /** Adresse du serveur : cherchée une seule fois même si plusieurs rangées la demandent en même temps. */
    suspend fun connection(serverId: String): PlexConnection {
        val server = servers().firstOrNull { it.id == serverId }
            ?: throw IOException("Serveur $serverId introuvable sur ce compte")
        var mine = false
        val pending = mutex.withLock {
            connections[serverId]?.takeUnless { it.isCompleted && it.getCompleted() == null }
                ?: CompletableDeferred<PlexConnection?>().also { connections[serverId] = it; mine = true }
        }
        if (mine) {
            try {
                val conn = runCatching { api.connect(server) }.getOrNull()
                Log.i("CatapulTV", "Serveur « ${server.name} » : ${conn?.uri ?: "aucune adresse ne répond"} (essayées : ${server.candidateUris.size})")
                pending.complete(conn)
            } finally {
                pending.complete(null) // annulé en cours de route : ne pas laisser les autres attendre
            }
        }
        return pending.await() ?: throw IOException("Serveur « ${server.name} » injoignable")
    }

    /** Toutes les bibliothèques films/séries de tous les serveurs (lues en parallèle), le sien d'abord. */
    suspend fun catalog(): List<PlexLibraries> = coroutineScope {
        servers().map { server ->
            async {
                runCatching { api.sections(connection(server.id)) }.fold(
                    onSuccess = { list -> PlexLibraries(server, list.filter { it.type == "movie" || it.type == "show" }, null) },
                    onFailure = {
                        Log.w("CatapulTV", "Bibliothèques de « ${server.name} » : ${it.message}")
                        PlexLibraries(server, emptyList(), it.message ?: "erreur")
                    },
                )
            }
        }.awaitAll()
    }
}

/** Les éléments d'une rangée Plex, page par page. */
class PlexSource(private val spec: PlexRowSpec, private val session: PlexSession) : RowSource {
    /** Chemins à essayer dans l'ordre ; on garde le premier que le serveur accepte. */
    private var paths: List<String> = pathsFor(spec)

    override suspend fun loadPage(offset: Int, limit: Int): List<MediaItem> {
        val conn = session.connection(spec.serverId)
        while (true) {
            try {
                return session.api.items(conn, paths.first(), offset, limit)
            } catch (e: PlexHttpException) {
                if (paths.size == 1 || e.code !in 400..499) throw e
                paths = paths.drop(1) // tri refusé par ce serveur : on passe au suivant
            }
        }
    }

    private fun pathsFor(spec: PlexRowSpec): List<String> {
        val base = "/library/sections/${spec.sectionKey}"
        val type = if (spec.sectionType == "show") 2 else 1
        return when (spec.content) {
            PlexContent.RECENT ->
                if (spec.sectionType == "show")
                    listOf("$base/all?type=2&sort=episode.addedAt:desc", "$base/all?type=2&sort=addedAt:desc")
                else listOf("$base/all?type=1&sort=addedAt:desc")
            PlexContent.ON_DECK -> listOf("$base/onDeck")
            PlexContent.ALL -> listOf("$base/all?type=$type&sort=titleSort")
        }
    }
}
