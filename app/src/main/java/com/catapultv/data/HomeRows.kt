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
import com.catapultv.data.plex.PlexSession
import com.catapultv.data.plex.PlexSource
import com.catapultv.data.plex.PlexStore
import com.catapultv.data.youtube.SubscriptionFeedCache
import com.catapultv.data.youtube.YouTubeAccount
import com.catapultv.data.youtube.YouTubeContent
import com.catapultv.data.youtube.YouTubeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Une liste choisie et ordonnée (rangées, applis) : cocher ajoute à la fin, décocher retire,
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

/** Ce que YouTube propose comme rangées, ou pourquoi il ne propose rien ([note]). */
data class YouTubeCatalog(val note: String?, val options: List<RowSpec.YouTube>)

/**
 * L'écran « Rangées de l'accueil » : sources disponibles (bibliothèques Plex serveur par serveur, YouTube)
 * et rangées choisies, dans l'ordre. [onDone] reçoit la liste finale.
 */
class RowsEditorState(
    val plexCatalog: List<PlexLibraries>,
    val youtube: YouTubeCatalog,
    initial: List<RowSpec>,
    private val onDone: (List<RowSpec>) -> Unit,
) : OrderedSelection<RowSpec>(initial, { it.id }) {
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

/** Écran de connexion YouTube : le code à saisir sur [url], ou un message d'attente / d'erreur. */
data class YouTubeLogin(val code: String?, val url: String, val message: String)

/**
 * Construit les rangées de l'accueil : connexion à Plex si besoin (carte avec le code),
 * puis la rangée « Applis », puis une rangée par définition enregistrée (Plex, YouTube).
 */
class HomeRows(context: Context) {
    private val context = context.applicationContext
    private val plexStore = PlexStore(this.context)
    private val rowsStore = RowsStore(this.context)
    private val appsStore = AppsStore(this.context)
    private val api = PlexApi(plexStore.clientId)
    val youtube = YouTubeAccount(this.context)
    private val feeds = SubscriptionFeedCache()

    /** Rangées à afficher. Vide = chargement en cours. */
    var rows by mutableStateOf<List<RowState>>(emptyList())
        private set

    /** Écran « Rangées de l'accueil » à afficher à la place de l'accueil, ou null. */
    var editor by mutableStateOf<RowsEditorState?>(null)
        private set

    /** Écran « Applis de l'accueil » à afficher à la place de l'accueil, ou null. */
    var appsEditor by mutableStateOf<AppsEditorState?>(null)
        private set

    /** Écran de connexion YouTube à afficher à la place de l'accueil, ou null. */
    var youtubeLogin by mutableStateOf<YouTubeLogin?>(null)
        private set

    /** Session Plex en cours (une fois connecté). Les réglages des rangées l'attendent. */
    private var session by mutableStateOf<PlexSession?>(null)

    /** Connecté à Plex : « Rangées de l'accueil » est disponible dans les réglages. */
    val plexConnected: Boolean get() = session != null

    /** Rangées des sources (Plex, YouTube), dans l'ordre choisi. */
    private var mediaRows: List<HomeRow> = emptyList()

    /** Carte de message Plex (code de connexion, injoignable, chargement) : passe avant les applis, pour être vue. */
    private var messageRow: HomeRow? = null

    suspend fun run() {
        while (true) {
            val token = plexStore.token ?: login()
            val session = PlexSession(api, token)
            try {
                session.servers() // vérifie le jeton et la connexion à plex.tv
                this.session = session
                // Rangées enregistrées ; sinon les anciennes rangées Plex (avant YouTube) ; sinon on les fait choisir.
                val specs = rowsStore.specs
                    ?: plexStore.rows?.map { RowSpec.Plex(it) }
                    ?: chooseRows(emptyList())
                rowsStore.specs = specs
                showRows(specs)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: PlexAuthException) {
                plexStore.token = null // jeton révoqué : on redemande un code
            } catch (e: Exception) {
                Log.w(TAG, "Plex : ${e.message}")
                showMessage("Plex injoignable", "Nouvel essai dans une minute.")
                delay(RETRY_MS)
            }
        }
    }

    /** Rouvre « Rangées de l'accueil » avec les rangées actuelles (Réglages). */
    suspend fun editRows() {
        if (session == null || editor != null || appsEditor != null) return
        val specs = chooseRows(rowsStore.specs ?: emptyList())
        rowsStore.specs = specs
        showRows(specs)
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

    /**
     * Connexion du compte YouTube (Réglages) : code à saisir sur google.com/device, renouvelé s'il expire.
     * Une fois connecté, ouvre « Rangées de l'accueil » pour y ajouter des rangées YouTube.
     * Annuler la coroutine (Retour) ferme l'écran.
     */
    suspend fun loginYouTube() {
        if (!youtube.configured || youtubeLogin != null) return
        try {
            while (true) {
                youtubeLogin = YouTubeLogin(null, "", "Demande d'un code à Google…")
                val code = try {
                    youtube.createDeviceCode()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "YouTube, code : ${e.message}")
                    youtubeLogin = YouTubeLogin(null, "", "Google ne répond pas (${e.message}). Nouvel essai dans 30 secondes.")
                    delay(30_000)
                    continue
                }
                youtubeLogin = YouTubeLogin(code.userCode, code.url, "")
                if (youtube.awaitLogin(code)) break
            }
        } finally {
            youtubeLogin = null
        }
        feeds.clear()
        editRows()
    }

    /** Déconnecte YouTube (Réglages) : ses rangées affichent alors une carte d'explication. */
    fun logoutYouTube() {
        youtube.disconnect()
        feeds.clear()
        rowsStore.specs?.let(::showRows)
    }

    private fun showRows(specs: List<RowSpec>) {
        Log.i(TAG, "Rangées : ${specs.map { it.id }}")
        mediaRows = specs.mapNotNull(::toHomeRow)
        messageRow = null
        publish()
    }

    private fun toHomeRow(spec: RowSpec): HomeRow? = when (spec) {
        is RowSpec.Plex -> session?.let { HomeRow(spec.caption, "Plex", PLEX_PACKAGE, PlexSource(spec.spec, it)) }
        is RowSpec.YouTube -> HomeRow(
            spec.caption, "YouTube", YOUTUBE_PACKAGE,
            YouTubeSource(spec.content, spec.playlistId, youtube, feeds), wide = true,
        )
    }

    /** Rangée « Applis » d'abord (sauf pendant un message Plex), puis les rangées des sources. */
    private fun publish() {
        val installed = context.packageManager.getInstalledPackages(0).map { it.packageName }.toSet()
        val apps = HomeRow(
            "Applis", "Applis", "", AppsSource(context, appsStore.packagesOrDefault(installed)), RowKind.APPS,
        )
        val ordered = messageRow?.let { listOf(it, apps) } ?: (listOf(apps) + mediaRows)
        rows = ordered.map(::RowState)
    }

    /** Ouvre l'écran « Rangées de l'accueil » et attend que l'utilisateur ait terminé. */
    private suspend fun chooseRows(initial: List<RowSpec>): List<RowSpec> {
        showMessage("Chargement", "Lecture des bibliothèques Plex et des playlists YouTube…")
        val (plex, yt) = coroutineScope {
            val plex = async { session?.catalog() ?: emptyList() }
            val yt = async { youtubeCatalog() }
            plex.await() to yt.await()
        }
        val done = CompletableDeferred<List<RowSpec>>()
        editor = RowsEditorState(plex, yt, initial) { done.complete(it) }
        return try { done.await() } finally { editor = null }
    }

    private suspend fun youtubeCatalog(): YouTubeCatalog {
        if (!youtube.configured) return YouTubeCatalog("Identifiants Google manquants (voir docs/PROGRESS.md, étape 7)", emptyList())
        if (!youtube.connected) return YouTubeCatalog("Compte non connecté : Réglages > Compte YouTube", emptyList())
        val fixed = listOf(YouTubeContent.SUBSCRIPTIONS, YouTubeContent.TRENDING, YouTubeContent.LIKED).map { RowSpec.YouTube(it) }
        val playlists = try {
            youtube.api.playlists().map { RowSpec.YouTube(YouTubeContent.PLAYLIST, it.id, it.title) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "YouTube, playlists : ${e.message}")
            return YouTubeCatalog("Playlists illisibles pour l'instant", fixed)
        }
        return YouTubeCatalog(null, fixed + playlists)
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
                    plexStore.token = token
                    return token
                }
            }
        }
    }

    /** Une rangée « Plex » avec une seule carte, dont la vitrine affiche le message. */
    private fun showMessage(title: String, summary: String, meta: String = "Plex", credits: String = "") {
        val item = MediaItem(id = "plex-message-$title", title = title, meta = meta, summary = summary, credits = credits)
        val source = RowSource { offset, _ -> if (offset == 0) listOf(item) else emptyList() }
        messageRow = HomeRow("Plex", "Plex", PLEX_PACKAGE, source)
        publish()
    }

    private companion object {
        const val TAG = "CatapulTV"
        const val PLEX_PACKAGE = "com.plexapp.android"
        const val YOUTUBE_PACKAGE = "com.google.android.youtube.tv"
        const val RETRY_MS = 60_000L
    }
}
