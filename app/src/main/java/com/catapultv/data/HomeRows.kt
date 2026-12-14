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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Une liste choisie et ordonnée (rangées Plex, applis) : cocher ajoute à la fin, décocher retire,
 * [move] déplace. [key] identifie un élément.
 */
open class OrderedSelection<T>(initial: List<T>, val key: (T) -> String) {
    val selected = mutableStateListOf<T>().apply { addAll(initial) }

    fun isSelected(item: T) = selected.any { key(it) == key(item) }

    /** Ajoute l'élément à la fin, ou le retire s'il y est déjà. */
    fun toggle(item: T) {
        if (!selected.removeAll { key(it) == key(item) }) selected.add(item)
    }

    /** Déplace l'élément [index] de [delta] (-1 = monter, +1 = descendre). Renvoie sa nouvelle place. */
    fun move(index: Int, delta: Int): Int {
        val target = index + delta
        if (index !in selected.indices || target !in selected.indices) return index
        selected.add(target, selected.removeAt(index))
        return target
    }
}

/**
 * L'écran « Mes rangées » : bibliothèques disponibles (serveur par serveur) et rangées choisies, dans l'ordre.
 * [onDone] reçoit la liste finale.
 */
class RowsEditorState(
    val catalog: List<PlexLibraries>,
    initial: List<PlexRowSpec>,
    private val onDone: (List<PlexRowSpec>) -> Unit,
) : OrderedSelection<PlexRowSpec>(initial, { it.id }) {
    fun finish() = onDone(selected.toList())
}

/** L'écran « Applis de l'accueil » : applis installées et applis choisies, dans l'ordre. */
class AppsEditorState(
    val installed: List<AppInfo>,
    initial: List<AppInfo>,
    private val onDone: (List<String>) -> Unit,
) : OrderedSelection<AppInfo>(initial, { it.packageName }) {
    fun finish() = onDone(selected.map { it.packageName })
}

/**
 * Construit les rangées de l'accueil : connexion à Plex si besoin (carte avec le code),
 * puis une rangée par définition enregistrée, puis les autres sources.
 */
class HomeRows(context: Context) {
    private val context = context.applicationContext
    private val store = PlexStore(this.context)
    private val appsStore = AppsStore(this.context)
    private val api = PlexApi(store.clientId)

    /** Rangées à afficher. Vide = chargement en cours. */
    var rows by mutableStateOf<List<RowState>>(emptyList())
        private set

    /** Écran « Mes rangées » à afficher à la place de l'accueil, ou null. */
    var editor by mutableStateOf<RowsEditorState?>(null)
        private set

    /** Écran « Applis de l'accueil » à afficher à la place de l'accueil, ou null. */
    var appsEditor by mutableStateOf<AppsEditorState?>(null)
        private set

    /** Session Plex en cours (une fois connecté), pour rouvrir « Mes rangées ». */
    private var session: PlexSession? = null

    /** Connecté à Plex : « Rangées Plex » est disponible dans les réglages. */
    val plexConnected: Boolean get() = session != null

    /** Rangées Plex actuelles (ou la carte de message pendant la connexion). */
    private var plexRows: List<HomeRow> = emptyList()

    /** Vrai tant que [plexRows] est une carte de message : elle passe alors avant les applis, pour être vue. */
    private var plexMessage = false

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

    /** Rouvre « Mes rangées » avec les rangées actuelles (Réglages > Rangées Plex). */
    suspend fun editRows() {
        val session = session ?: return
        if (editor != null || appsEditor != null) return
        val specs = chooseRows(session, store.rows ?: emptyList())
        store.rows = specs
        showRows(specs, session)
    }

    /** Ouvre « Applis de l'accueil » (Réglages), puis enregistre le choix et refait l'accueil. */
    suspend fun editApps() {
        if (appsEditor != null || editor != null) return
        val installed = withContext(Dispatchers.Default) {
            installedApps(context).also { apps -> apps.forEach { AppArtCache.get(context, it.packageName) } }
        }
        val byPackage = installed.associateBy { it.packageName }
        val current = appsStore.packagesOrDefault(byPackage.keys).mapNotNull(byPackage::get)
        val done = CompletableDeferred<List<String>>()
        appsEditor = AppsEditorState(installed, current) { done.complete(it) }
        val packages = try { done.await() } finally { appsEditor = null }
        appsStore.packages = packages
        Log.i(TAG, "Applis de l'accueil : $packages")
        publish()
    }

    private fun showRows(specs: List<PlexRowSpec>, session: PlexSession) {
        Log.i(TAG, "Rangées Plex : ${specs.map { it.title }}")
        plexRows = specs.map { HomeRow(it.title, "Plex", PLEX_PACKAGE, PlexSource(it, session)) }
        plexMessage = false
        publish()
    }

    /** Rangée « Applis » d'abord, puis les rangées Plex, puis les autres sources. */
    private fun publish() {
        val installed = context.packageManager.getInstalledPackages(0).map { it.packageName }.toSet()
        val apps = HomeRow(
            "Applis", "Applis", "", AppsSource(context, appsStore.packagesOrDefault(installed)), RowKind.APPS,
        )
        val ordered = if (plexMessage) plexRows + apps else listOf(apps) + plexRows
        rows = (ordered + otherRows).map(::RowState)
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
        val source = RowSource { offset, _ -> if (offset == 0) listOf(item) else emptyList() }
        plexRows = listOf(HomeRow("Plex", "Plex", PLEX_PACKAGE, source))
        plexMessage = true
        publish()
    }

    private companion object {
        const val TAG = "CatapulTV"
        const val PLEX_PACKAGE = "com.plexapp.android"
        const val RETRY_MS = 60_000L
    }
}
