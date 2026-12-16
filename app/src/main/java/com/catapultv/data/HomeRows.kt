package com.catapultv.data

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.catapultv.data.plex.PlexApi
import com.catapultv.data.plex.PlexAuthException
import com.catapultv.data.plex.PlexContent
import com.catapultv.data.plex.PlexLibraries
import com.catapultv.data.plex.PlexSession
import com.catapultv.data.plex.PlexSource
import com.catapultv.data.plex.PlexStore
import com.catapultv.data.youtube.DriveAccount
import com.catapultv.data.youtube.GoogleAccount
import com.catapultv.data.youtube.SubscriptionFeedCache
import com.catapultv.data.youtube.YouTubeAccount
import com.catapultv.data.youtube.YouTubeContent
import com.catapultv.data.youtube.YouTubeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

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
    val plexNote: String?, // pourquoi Plex ne propose rien (compte non connecté), ou null
    val youtube: YouTubeCatalog,
    initial: List<RowSpec>,
    private val onDone: (List<RowSpec>) -> Unit,
) : OrderedSelection<RowSpec>(initial, { it.id }) {
    /** Met ou retire l'étoile d'une rangée choisie (les rangées étoilées alimentent les highlights). */
    fun toggleStar(item: RowSpec) {
        val index = selected.indexOfFirst { it.id == item.id }
        if (index >= 0) selected[index] = selected[index].withStar(!selected[index].starred)
    }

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

/** Écran de connexion (Plex, YouTube) : le code à saisir sur [url], ou un message d'attente / d'erreur. */
/** [qrUrl] : adresse du code QR (connexion depuis le téléphone), null s'il n'y en a pas. */
data class DeviceLogin(
    val code: String?, val url: String, val message: String, val qrUrl: String? = null,
    val forDrive: Boolean = false, // connexion Google pour la sauvegarde (Drive) plutôt que pour YouTube
)

/** Issue d'une tentative de connexion à Plex avec un jeton. */
private enum class PlexConnect { OK, REVOKED, UNREACHABLE }

/**
 * Construit les rangées de l'accueil : les highlights (si des rangées sont étoilées), la rangée « Applis », puis une rangée par définition enregistrée
 * (Plex, YouTube). Plex est facultatif : sans compte connecté, ses rangées sont simplement absentes ;
 * on le connecte depuis l'accueil guidé ou Réglages > Compte Plex.
 * [fixedRows] : rangées imposées, sans aucune connexion (tests de l'accueil).
 */
class HomeRows(context: Context, private val fixedRows: List<RowState>? = null) {
    private val context = context.applicationContext
    private val plexStore = PlexStore(this.context)
    private val rowsStore = RowsStore(this.context)
    private val appsStore = AppsStore(this.context)
    private val api = PlexApi(plexStore.clientId)
    val youtube = YouTubeAccount(this.context)
    val drive = DriveAccount(this.context)
    private val feeds = SubscriptionFeedCache()
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Rangées à afficher. Vide = chargement en cours. */
    var rows by mutableStateOf<List<RowState>>(emptyList())
        private set

    /** Écran « Rangées de l'accueil » à afficher à la place de l'accueil, ou null. */
    var editor by mutableStateOf<RowsEditorState?>(null)

    /** Écran de réglage en cours de chargement : (titre, message), affiché avant [editor] ou [appsEditor]. */
    var editorLoading by mutableStateOf<Pair<String, String>?>(null)
        private set

    /** Écran « Applis de l'accueil » à afficher à la place de l'accueil, ou null. */
    var appsEditor by mutableStateOf<AppsEditorState?>(null)
        private set

    /** Écran de connexion Google (YouTube ou Drive) à afficher à la place de l'accueil, ou null. */
    var googleLogin by mutableStateOf<DeviceLogin?>(null)
        private set

    /** Écran de connexion Plex à afficher à la place de l'accueil, ou null. */
    var plexLogin by mutableStateOf<DeviceLogin?>(null)
        private set

    /** Session Plex en cours (une fois connecté). Les réglages des rangées l'attendent. */
    private var session by mutableStateOf<PlexSession?>(null)

    /** Connecté à Plex. */
    val plexConnected: Boolean get() = session != null

    /** Un compte Plex ou YouTube est connecté : « Rangées de l'accueil » est disponible dans les réglages. */
    val canEditRows: Boolean get() = session != null || youtube.connected

    /** Rangées des sources (Plex, YouTube), dans l'ordre choisi. */
    private var mediaRows: List<HomeRow> = emptyList()

    /** Les highlights : derniers éléments des rangées étoilées. Null si aucune n'est étoilée. */
    private var highlightsRow: HomeRow? = null

    /** Carte de message Plex (code de connexion, injoignable, chargement) : passe avant les applis, pour être vue. */
    private var messageRow: HomeRow? = null

    /**
     * Au lancement : sans compte Plex, l'accueil s'affiche tout de suite. Avec un compte, on attend d'être
     * connecté (pour ne pas refaire l'accueil sous les yeux) ; Plex injoignable : carte de message, nouvel essai.
     */
    suspend fun run() {
        if (fixedRows != null) { rows = fixedRows; return }
        while (true) {
            val token = plexStore.token ?: break
            when (connectPlex(token)) {
                PlexConnect.OK -> break
                PlexConnect.REVOKED -> { plexStore.token = null; break } // à reconnecter dans les réglages
                PlexConnect.UNREACHABLE -> {
                    showMessage("Plex injoignable", "Nouvel essai dans une minute.")
                    delay(RETRY_MS)
                }
            }
        }
        // Rangées enregistrées ; sinon les anciennes rangées Plex (avant YouTube).
        val specs = savedSpecs()
        if (rowsStore.specs == null && specs.isNotEmpty()) rowsStore.specs = specs
        showRows(specs)
    }

    /** Rangées et applis enregistrées, telles quelles (sauvegarde, synchro) ; les changer refait l'accueil s'il est affiché. */
    var savedRows: String?
        get() = rowsStore.raw
        set(value) { rowsStore.raw = value; if (rows.isNotEmpty()) showRows(savedSpecs()) }

    var savedApps: String?
        get() = appsStore.raw
        set(value) { appsStore.raw = value; if (rows.isNotEmpty()) publish() }

    private fun savedSpecs(): List<RowSpec> =
        rowsStore.specs ?: plexStore.rows?.map { RowSpec.Plex(it) } ?: emptyList()

    /** Vérifie le jeton et la connexion à plex.tv ; si tout va bien, la session est prête. */
    private suspend fun connectPlex(token: String): PlexConnect {
        val candidate = PlexSession(api, token)
        return try {
            candidate.servers()
            session = candidate
            PlexConnect.OK
        } catch (e: CancellationException) {
            throw e
        } catch (e: PlexAuthException) {
            PlexConnect.REVOKED
        } catch (e: Exception) {
            Log.w(TAG, "Plex : ${e.message}")
            PlexConnect.UNREACHABLE
        }
    }

    /**
     * Connexion du compte Plex (accueil guidé, Réglages) : code à saisir sur plex.tv/link, renouvelé s'il expire.
     * Une fois connecté, ouvre « Rangées de l'accueil ». Annuler la coroutine (Retour) ferme l'écran.
     */
    suspend fun loginPlex() {
        if (plexLogin != null || session != null) return
        try {
            while (true) {
                val token = plexStore.token ?: awaitPlexPin()
                plexStore.token = token
                when (connectPlex(token)) {
                    PlexConnect.OK -> break
                    PlexConnect.REVOKED -> plexStore.token = null
                    PlexConnect.UNREACHABLE -> {
                        plexLogin = DeviceLogin(null, "", "Plex injoignable. Nouvel essai dans une minute.")
                        delay(RETRY_MS)
                    }
                }
            }
        } finally {
            plexLogin = null
        }
        editRows()
    }

    /** Déconnecte Plex (Réglages) : ses rangées disparaissent de l'accueil, mais restent enregistrées. */
    fun logoutPlex() {
        plexStore.token = null
        session = null
        showRows(savedSpecs())
    }

    /** Rouvre « Rangées de l'accueil » avec les rangées actuelles (Réglages). */
    suspend fun editRows() {
        if (!canEditRows || editor != null || appsEditor != null) return
        val specs = chooseRows(savedSpecs())
        rowsStore.specs = specs
        showRows(specs)
    }

    /** Ouvre « Applis de l'accueil » (Réglages), puis enregistre le choix et refait l'accueil. */
    suspend fun editApps() {
        if (appsEditor != null || editor != null) return
        editorLoading = "Applis de l'accueil" to "Lecture des applis installées sur la télé…"
        val installed = try {
            withContext(Dispatchers.Default) {
                installedApps(context).also { apps ->
                    apps.forEach { ensureActive(); AppArtCache.get(context, it.packageName) } // Retour annule tout de suite
                }
            }
        } finally { editorLoading = null }
        val byPackage = installed.associateBy { it.packageName }
        val current = appsStore.chosen(byPackage.keys).mapNotNull(byPackage::get)
        val done = CompletableDeferred<List<String>>()
        appsEditor = AppsEditorState(installed, current) { done.complete(it) }
        val packages = try { done.await() } finally { appsEditor = null }
        appsStore.packages = keepMissingApps(packages, appsStore.packages.orEmpty(), byPackage.keys)
        Log.i(TAG, "Applis de l'accueil : $packages")
        publish()
    }

    /**
     * Connexion du compte YouTube (Réglages). Une fois connecté, ouvre « Rangées de l'accueil » pour y ajouter des
     * rangées YouTube. Annuler la coroutine (Retour) ferme l'écran.
     */
    suspend fun loginYouTube() {
        if (!loginGoogle(youtube, forDrive = false)) return
        feeds.clear()
        editRows()
    }

    /** Connexion de Google Drive (sauvegarde des réglages) : un code à part, YouTube n'est pas touché. */
    suspend fun loginDrive(): Boolean = loginGoogle(drive, forDrive = true)

    /** Code à saisir sur google.com/device, renouvelé s'il expire. Faux si la connexion n'est pas possible. */
    private suspend fun loginGoogle(account: GoogleAccount, forDrive: Boolean): Boolean {
        if (!account.configured || googleLogin != null) return false
        try {
            while (true) {
                googleLogin = DeviceLogin(null, "", "Demande d'un code à Google…", forDrive = forDrive)
                val code = try {
                    account.createDeviceCode()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Google, code : ${e.message}")
                    googleLogin = DeviceLogin(
                        null, "", "Google ne répond pas (${e.message}). Nouvel essai dans 30 secondes.", forDrive = forDrive,
                    )
                    delay(30_000)
                    continue
                }
                val url = if (code.url.startsWith("http")) code.url else "https://${code.url}"
                googleLogin = DeviceLogin(code.userCode, code.url, "", qrUrl = url, forDrive = forDrive)
                if (account.awaitLogin(code)) return true
            }
        } finally {
            googleLogin = null
        }
    }

    /** Déconnecte YouTube (Réglages) : ses rangées affichent alors une carte d'explication. */
    fun logoutYouTube() {
        youtube.disconnect()
        feeds.clear()
        showRows(savedSpecs())
    }

    private fun showRows(specs: List<RowSpec>) {
        Log.i(TAG, "Rangées : ${specs.map { it.id }}")
        mediaRows = specs.mapNotNull(::toHomeRow)
        highlightsRow = specs.filter { it.starred }.mapNotNull(::newestFirst).distinctBy { it.id }.mapNotNull(::toHomeRow)
            .takeIf { it.isNotEmpty() }
            ?.let { HomeRow("Highlights", "Highlights", "", HighlightsSource(it, background), RowKind.HIGHLIGHTS) }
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

    /**
     * La rangée à lire pour avoir les derniers éléments de [spec] dans les highlights : « tout » est classé par titre,
     * on lit donc les ajouts récents de la même bibliothèque. YouTube non connecté : rien (pas de carte d'explication).
     */
    private fun newestFirst(spec: RowSpec): RowSpec? = when (spec) {
        is RowSpec.Plex ->
            if (spec.spec.content == PlexContent.ALL) spec.copy(spec = spec.spec.copy(content = PlexContent.RECENT)) else spec
        is RowSpec.YouTube -> spec.takeIf { youtube.configured && youtube.connected }
    }

    /** Highlights, puis « Applis » (un message Plex passe devant), puis les rangées des sources. */
    private fun publish() {
        val installed = context.packageManager.getInstalledPackages(0).map { it.packageName }.toSet()
        val apps = HomeRow(
            "Applis", "Applis", "", AppsSource(context, appsStore.chosen(installed)), RowKind.APPS,
        )
        val ordered = listOfNotNull(messageRow, highlightsRow, apps) + mediaRows
        rows = ordered.map(::RowState)
    }

    /** Ouvre l'écran « Rangées de l'accueil » et attend que l'utilisateur ait terminé. */
    private suspend fun chooseRows(initial: List<RowSpec>): List<RowSpec> {
        editorLoading = "Rangées de l'accueil" to "Lecture des bibliothèques Plex et des playlists YouTube…"
        val (plex, yt) = try {
            coroutineScope {
                val plex = async { session?.catalog() ?: emptyList() }
                val yt = async { youtubeCatalog() }
                plex.await() to yt.await()
            }
        } finally { editorLoading = null }
        val done = CompletableDeferred<List<RowSpec>>()
        val plexNote = when {
            session == null -> "Compte non connecté : Réglages > Compte Plex"
            plex.isEmpty() -> "Aucun serveur trouvé"
            else -> null
        }
        editor = RowsEditorState(plex, plexNote, yt, initial) { done.complete(it) }
        return try { done.await() } finally { editor = null }
    }

    private suspend fun youtubeCatalog(): YouTubeCatalog {
        if (!youtube.configured) return YouTubeCatalog("Identifiants Google manquants (voir docs/PROGRESS.md, étape 7)", emptyList())
        if (!youtube.connected) return YouTubeCatalog("Compte non connecté : Réglages > Compte YouTube", emptyList())
        val fixed = listOf(YouTubeContent.SUBSCRIPTIONS, YouTubeContent.TRENDING, YouTubeContent.LIKED).map { RowSpec.YouTube(it) }
        val playlists = try {
            // Hors de cette coroutine : une requête réseau bloquée ne retient ni l'écran, ni Retour.
            withTimeout(CATALOG_MS) { background.async { youtube.api.playlists() }.await() }.map { RowSpec.YouTube(YouTubeContent.PLAYLIST, it.id, it.title) }
        } catch (e: TimeoutCancellationException) {
            return YouTubeCatalog("Playlists : YouTube ne répond pas", fixed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "YouTube, playlists : ${e.message}")
            return YouTubeCatalog("Playlists illisibles pour l'instant", fixed)
        }
        return YouTubeCatalog(null, fixed + playlists)
    }

    /** Affiche un code à saisir sur plex.tv/link (écran de connexion) et attend la connexion. Renvoie le jeton. */
    private suspend fun awaitPlexPin(): String {
        while (true) {
            plexLogin = DeviceLogin(null, "", "Demande d'un code à Plex…")
            val pin = try {
                api.createPin()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Code Plex : ${e.message}")
                plexLogin = DeviceLogin(null, "", "Plex ne répond pas. Nouvel essai dans une minute.")
                delay(RETRY_MS)
                continue
            }
            // Deuxième code, long, pour le code QR (page de connexion de Plex) ; facultatif.
            val strong = try { api.createPin(strong = true) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            plexLogin = DeviceLogin(pin.code, "https://plex.tv/link", "", strong?.let(api::authUrl))
            val deadline = System.currentTimeMillis() + pin.expiresInSeconds * 1000L
            while (System.currentTimeMillis() < deadline) {
                delay(2_000)
                val token = listOfNotNull(pin, strong).firstNotNullOfOrNull { p -> runCatching { api.pinToken(p.id) }.getOrNull() }
                if (token != null) return token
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
        const val CATALOG_MS = 12_000L
    }
}
