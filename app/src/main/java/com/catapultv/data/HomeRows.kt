package com.catapultv.data

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.catapultv.data.plex.PlexApi
import com.catapultv.data.plex.PlexAuthException
import com.catapultv.data.plex.PlexLibraries
import com.catapultv.data.plex.PlexRowSpec
import com.catapultv.data.plex.PlexSession
import com.catapultv.data.plex.PlexSource
import com.catapultv.data.plex.PlexStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay

/**
 * L'écran « Mes rangées » : bibliothèques disponibles (serveur par serveur) et rangées choisies, dans l'ordre.
 * [onDone] reçoit la liste finale.
 */
class RowsEditorState(
    val catalog: List<PlexLibraries>,
    initial: List<PlexRowSpec>,
    private val onDone: (List<PlexRowSpec>) -> Unit,
) {
    val selected = mutableStateListOf<PlexRowSpec>().apply { addAll(initial) }

    fun isSelected(spec: PlexRowSpec) = selected.any { it.id == spec.id }

    /** Ajoute la rangée à la fin, ou la retire si elle y est déjà. */
    fun toggle(spec: PlexRowSpec) {
        if (!selected.removeAll { it.id == spec.id }) selected.add(spec)
    }

    /** Déplace la rangée [index] de [delta] (-1 = monter, +1 = descendre). Renvoie sa nouvelle place. */
    fun move(index: Int, delta: Int): Int {
        val target = index + delta
        if (index !in selected.indices || target !in selected.indices) return index
        selected.add(target, selected.removeAt(index))
        return target
    }

    fun finish() = onDone(selected.toList())
}

/**
 * Construit les rangées de l'accueil : connexion à Plex si besoin (carte avec le code),
 * puis une rangée par définition enregistrée, puis les autres sources.
 */
class HomeRows(context: Context) {
    private val store = PlexStore(context.applicationContext)
    private val api = PlexApi(store.clientId)

    /** Rangées à afficher. Vide = chargement en cours. */
    var rows by mutableStateOf<List<RowState>>(emptyList())
        private set

    /** Écran « Mes rangées » à afficher à la place de l'accueil, ou null. */
    var editor by mutableStateOf<RowsEditorState?>(null)
        private set

    /** Session Plex en cours (une fois connecté), pour rouvrir « Mes rangées ». */
    private var session: PlexSession? = null

    /** Sources hors Plex (YouTube factice en attendant l'étape 7). */
    private val otherRows get() = FakeData.rows

    suspend fun run() {
        while (true) {
            val token = store.token ?: login()
            val session = PlexSession(api, token)
            try {
                session.servers() // vérifie le jeton et la connexion à plex.tv
                this.session = session
                val specs = store.rows ?: chooseRows(session, emptyList()).also { store.rows = it }
                showRows(specs, session)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: PlexAuthException) {
                store.token = null // jeton révoqué : on redemande un code
            } catch (e: Exception) {
                Log.w(TAG, "Plex : ${e.message}")
                showMessage("Plex injoignable", "Nouvel essai dans une minute.")
                delay(RETRY_MS)
            }
        }
    }

    /** Rouvre « Mes rangées » avec les rangées actuelles (appui long sur ⚙, en attendant l'étape 6). */
    suspend fun editRows() {
        val session = session ?: return
        if (editor != null) return
        val specs = chooseRows(session, store.rows ?: emptyList())
        store.rows = specs
        showRows(specs, session)
    }

    private fun showRows(specs: List<PlexRowSpec>, session: PlexSession) {
        Log.i(TAG, "Rangées Plex : ${specs.map { it.title }}")
        rows = (specs.map { HomeRow(it.title, "Plex", PLEX_PACKAGE, PlexSource(it, session)) } + otherRows)
            .map(::RowState)
    }

    /** Ouvre l'écran « Mes rangées » et attend que l'utilisateur ait terminé. */
    private suspend fun chooseRows(session: PlexSession, initial: List<PlexRowSpec>): List<PlexRowSpec> {
        showMessage("Chargement", "Lecture des bibliothèques de tes serveurs Plex…")
        val catalog = session.catalog()
        val done = CompletableDeferred<List<PlexRowSpec>>()
        editor = RowsEditorState(catalog, initial) { done.complete(it) }
        return try { done.await() } finally { editor = null }
    }

    /** Affiche un code à saisir sur plex.tv/link et attend la connexion. Renvoie le jeton du compte. */
    private suspend fun login(): String {
        while (true) {
            val pin = try {
                api.createPin()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Code Plex : ${e.message}")
                showMessage("Plex injoignable", "Impossible d'obtenir un code de connexion. Nouvel essai dans une minute.")
                delay(RETRY_MS)
                continue
            }
            showMessage(
                title = pin.code,
                summary = "Sur un téléphone ou un ordinateur, va sur plex.tv/link et saisis ce code.",
                meta = "Connexion à Plex",
                credits = "Le code change toutes les ${pin.expiresInSeconds / 60} minutes.",
            )
            val deadline = System.currentTimeMillis() + pin.expiresInSeconds * 1000L
            while (System.currentTimeMillis() < deadline) {
                delay(2_000)
                val token = runCatching { api.pinToken(pin.id) }.getOrNull()
                if (token != null) {
                    store.token = token
                    return token
                }
            }
        }
    }

    /** Une rangée « Plex » avec une seule carte, dont la vitrine affiche le message. */
    private fun showMessage(title: String, summary: String, meta: String = "Plex", credits: String = "") {
        val item = MediaItem(id = "plex-message-$title", title = title, meta = meta, summary = summary, credits = credits)
        val row = HomeRow("Plex", "Plex", PLEX_PACKAGE) { offset, _ -> if (offset == 0) listOf(item) else emptyList() }
        rows = (listOf(row) + otherRows).map(::RowState)
    }

    private companion object {
        const val TAG = "CatapulTV"
        const val PLEX_PACKAGE = "com.plexapp.android"
        const val RETRY_MS = 60_000L
    }
}
