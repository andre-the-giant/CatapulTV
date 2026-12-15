package com.catapultv.data.plex

import com.catapultv.data.MediaItem
import com.catapultv.data.Rating
import com.catapultv.data.WatchState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToInt

/** Jeton refusé par Plex (révoqué ou expiré) : il faut se reconnecter. */
class PlexAuthException : IOException("Jeton Plex refusé")

/** Réponse HTTP en erreur (hors 401). */
class PlexHttpException(val code: Int, url: String) : IOException("HTTP $code sur $url")

data class PlexPin(val id: Long, val code: String, val expiresInSeconds: Int)

/** Un serveur Plex accessible au compte : le sien (owned) ou celui d'un ami. */
data class PlexServer(
    val id: String,            // clientIdentifier, fixe
    val name: String,
    val owned: Boolean,
    val accessToken: String,   // jeton propre à ce serveur (indispensable pour un serveur partagé)
    val candidateUris: List<String>, // adresses à essayer, de la meilleure à la moins bonne
)

/** Adresse qui répond, et le jeton à utiliser avec. */
data class PlexConnection(val serverId: String, val uri: String, val token: String)

data class PlexSection(val key: String, val title: String, val type: String) // type : movie, show, artist, photo

/** Appels à plex.tv et aux serveurs Plex. Réponses en JSON. */
class PlexApi(val clientId: String) {
    /** Essais d'adresses : une connexion bloquée y finit seule, sans retenir celui qui attend la réponse. */
    private val probes = CoroutineScope(SupervisorJob() + Dispatchers.IO)


    private fun headers(token: String?) = buildMap {
        put("Accept", "application/json")
        put("X-Plex-Client-Identifier", clientId)
        put("X-Plex-Product", "CatapulTV")
        put("X-Plex-Version", "0.1.0")
        put("X-Plex-Platform", "Android")
        put("X-Plex-Device", "Android TV")
        put("X-Plex-Device-Name", "CatapulTV")
        if (token != null) put("X-Plex-Token", token)
    }

    private suspend fun request(
        url: String, token: String? = null, method: String = "GET", timeoutMs: Int = 10_000,
    ): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            headers(token).forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (method == "POST") {
                c.doOutput = true
                c.setFixedLengthStreamingMode(0)
            }
            when (val code = c.responseCode) {
                in 200..299 -> c.inputStream.bufferedReader().use { it.readText() }
                401 -> throw PlexAuthException()
                else -> throw PlexHttpException(code, url.substringBefore('?'))
            }
        } finally {
            c.disconnect()
        }
    }

    // --- Connexion par code (plex.tv/link) ---

    /** [strong] : code long pour la page de connexion de Plex (code QR) ; sinon code court pour plex.tv/link. */
    suspend fun createPin(strong: Boolean = false): PlexPin {
        val o = JSONObject(request("$PLEX_TV/pins?strong=$strong", method = "POST"))
        return PlexPin(o.getLong("id"), o.getString("code"), o.optInt("expiresIn", 900))
    }

    /** Jeton du compte une fois le code saisi sur plex.tv/link, sinon null. */
    suspend fun pinToken(id: Long): String? {
        val o = JSONObject(request("$PLEX_TV/pins/$id"))
        return if (o.isNull("authToken")) null else o.getString("authToken").ifBlank { null }
    }

    /** Page de connexion de Plex liée au code long [pin] : ouverte par le code QR, elle jumelle la télé sans rien saisir. */
    fun authUrl(pin: PlexPin): String =
        "https://app.plex.tv/auth#?clientID=${URLEncoder.encode(clientId, "UTF-8")}" +
            "&code=${URLEncoder.encode(pin.code, "UTF-8")}" +
            "&context%5Bdevice%5D%5Bproduct%5D=CatapulTV"

    // --- Serveurs ---

    /** Serveurs du compte : le sien d'abord, puis ceux partagés par des amis. */
    suspend fun servers(token: String): List<PlexServer> {
        val arr = JSONArray(request("$PLEX_TV/resources?includeHttps=1&includeRelay=1", token))
        return arr.objects()
            .filter { it.optString("provides").split(',').contains("server") }
            .map { r ->
                val connections = r.optJSONArray("connections").objects()
                PlexServer(
                    id = r.getString("clientIdentifier"),
                    name = r.optString("name"),
                    owned = r.optBoolean("owned"),
                    accessToken = r.optString("accessToken").ifBlank { token },
                    candidateUris = rankUris(connections),
                )
            }
            .sortedByDescending { it.owned }
    }

    /**
     * Ordre d'essai : réseau local, puis adresse publique, puis relais Plex (plus lent, en dernier recours).
     * Uniquement en https (adresses plex.direct) : Android refuse le http non chiffré par défaut.
     */
    private fun rankUris(connections: List<JSONObject>): List<String> {
        val https = connections.filter { it.optString("protocol") == "https" }
        val local = https.filter { it.optBoolean("local") && !it.optBoolean("relay") }
        val remote = https.filter { !it.optBoolean("local") && !it.optBoolean("relay") }
        val relay = https.filter { it.optBoolean("relay") }
        return (local + remote + relay).map { it.getString("uri") }.distinct()
    }

    /**
     * Essaie toutes les adresses en même temps et garde la mieux classée qui répond. Dès qu'une adresse a répondu, les
     * mieux classées n'ont plus que [BETTER_MS] : l'adresse locale d'un serveur partagé, injoignable d'ici, ne fait plus
     * attendre. Au plus [CONNECT_MS] en tout, même si le réseau bloque (les essais restants finissent en arrière-plan).
     */
    suspend fun connect(server: PlexServer): PlexConnection? {
        val index = firstReachable(server.candidateUris.map { uri ->
            probes.async { runCatching { request("$uri/identity", server.accessToken, timeoutMs = CONNECT_MS.toInt()) }.isSuccess }
        }, CONNECT_MS, BETTER_MS)
        return index?.let { PlexConnection(server.id, server.candidateUris[it], server.accessToken) }
    }

    // --- Bibliothèques et éléments ---

    suspend fun sections(conn: PlexConnection): List<PlexSection> {
        val mc = JSONObject(request("${conn.uri}/library/sections", conn.token)).getJSONObject("MediaContainer")
        return mc.optJSONArray("Directory").objects().map {
            PlexSection(it.getString("key"), it.optString("title"), it.optString("type"))
        }
    }

    /** Une page d'éléments de [path] (chemin avec éventuels paramètres), convertis pour l'accueil. */
    suspend fun items(conn: PlexConnection, path: String, start: Int, size: Int): List<MediaItem> {
        val sep = if ('?' in path) '&' else '?'
        val url = "${conn.uri}$path${sep}X-Plex-Container-Start=$start&X-Plex-Container-Size=$size"
        val mc = JSONObject(request(url, conn.token)).getJSONObject("MediaContainer")
        return mc.optJSONArray("Metadata").objects().map { toMediaItem(conn, it) }
    }

    private fun toMediaItem(conn: PlexConnection, m: JSONObject): MediaItem {
        val type = m.optString("type")
        val episode = type == "episode"
        val meta = buildList {
            if (episode) {
                add("S${m.optInt("parentIndex")} · É${m.optInt("index")}")
                m.optString("title").ifBlank { null }?.let(::add)
            } else {
                m.optInt("year").takeIf { it > 0 }?.toString()?.let(::add)
            }
            m.optLong("duration").takeIf { it > 0 && type != "show" }?.let { add(formatDuration(it)) }
            if (type == "show") m.optInt("childCount").takeIf { it > 0 }?.let { add(if (it == 1) "1 saison" else "$it saisons") }
            m.optJSONArray("Genre").objects().take(3).map { it.optString("tag") }
                .filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { add(it.joinToString(", ")) }
            m.optString("contentRating").ifBlank { null }?.let(::add)
        }.joinToString(" · ")

        val watch = when (type) {
            "show", "season" -> WatchState(watched = m.optInt("leafCount") > 0 && m.optInt("viewedLeafCount") >= m.optInt("leafCount"))
            else -> {
                val duration = m.optLong("duration")
                val offset = m.optLong("viewOffset")
                val progress = if (duration > 0 && offset > 0) (offset.toFloat() / duration).coerceIn(0f, 1f) else 0f
                WatchState(watched = m.optInt("viewCount") > 0 && progress == 0f, progress = progress)
            }
        }
        val poster = if (episode) m.optString("grandparentThumb").ifBlank { m.optString("parentThumb") } else m.optString("thumb")
        val art = m.optString("art").ifBlank { m.optString("grandparentArt") }
        val logo = m.optJSONArray("Image").objects().firstOrNull { it.optString("type") == "clearLogo" }?.optString("url").orEmpty()

        return MediaItem(
            id = "plex-${conn.serverId}-${m.optString("ratingKey")}",
            title = if (episode) m.optString("grandparentTitle") else m.optString("title"),
            meta = meta,
            summary = m.optString("summary"),
            credits = m.optJSONArray("Role").objects().take(4).joinToString(", ") { it.optString("tag") },
            posterUrl = imageUrl(conn, poster, 300, 450),
            backdropUrl = imageUrl(conn, art, 1280, 720),
            logoUrl = imageUrl(conn, logo, 1000, 400, png = true), // affiché jusqu'à 920 × 300 px
            watch = watch,
            openUri = detailsUri(conn.serverId, m),
            ratings = ratings(m),
        )
    }

    /**
     * Lien qui ouvre la fiche dans l'appli Plex Android TV (ses routes internes, trouvées dans l'appli).
     * Le slug sert à Plex pour les infos complémentaires (distribution…) : il doit correspondre au titre.
     * (plex://watch/video?uri=server://… lance directement la lecture : pas ce qu'on veut.)
     */
    private fun detailsUri(serverId: String, m: JSONObject): String? {
        val key = m.optString("ratingKey").ifBlank { return null }
        val base = "plex://libraries/$serverId"
        return when (m.optString("type")) {
            "movie" -> "$base/movie/${slug(m, "")}/$key"
            "show" -> "$base/show/${slug(m, "")}/$key"
            "episode" -> "$base/show/${slug(m, "grandparent")}/${m.optString("grandparentRatingKey")}" +
                "/s/${m.optInt("parentIndex")}/${m.optString("parentRatingKey")}/e/${m.optInt("index")}/$key"
            else -> null
        }
    }

    /**
     * Notes : tableau Rating s'il est là (fiche détaillée), sinon les champs rating / audienceRating
     * des listes, dont la source est donnée par l'image (imdb://, rottentomatoes://, themoviedb://).
     */
    private fun ratings(m: JSONObject): List<Rating> {
        val raw = m.optJSONArray("Rating").objects().map { it.optString("image") to it.optDouble("value") }
            .ifEmpty {
                listOf(
                    m.optString("ratingImage") to m.optDouble("rating"),
                    m.optString("audienceRatingImage") to m.optDouble("audienceRating"),
                )
            }
        return raw.mapNotNull { (image, value) -> toRating(image, value) }.distinctBy { it.source }
    }

    private fun toRating(image: String, value: Double): Rating? {
        if (value.isNaN() || value <= 0) return null
        val score = String.format(Locale.CANADA_FRENCH, "%.1f", value)
        val percent = "${(value * 10).roundToInt()} %"
        return when {
            image.startsWith("imdb://") -> Rating("IMDb", score)
            image.startsWith("themoviedb://") -> Rating("TMDB", score)
            image.startsWith("rottentomatoes://image.rating.ripe") ||
                image.startsWith("rottentomatoes://image.rating.rotten") -> Rating("🍅", percent)
            image.startsWith("rottentomatoes://") -> Rating("🍿", percent) // upright / spilled : le public
            else -> null
        }
    }

    /** Slug fourni par le serveur, sinon fabriqué à partir du titre (« Red One » → « red-one »). */
    private fun slug(m: JSONObject, prefix: String): String {
        val field = if (prefix.isEmpty()) "slug" else "${prefix}Slug"
        val title = if (prefix.isEmpty()) "title" else "${prefix}Title"
        return m.optString(field).ifBlank {
            Normalizer.normalize(m.optString(title), Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "").lowercase()
                .replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "item" }
        }
    }

    /** Image redimensionnée par le serveur (moins lourde à charger, surtout par le relais). */
    private fun imageUrl(conn: PlexConnection, path: String, width: Int, height: Int, png: Boolean = false): String? {
        if (path.isBlank()) return null
        val encoded = URLEncoder.encode(path, "UTF-8")
        // Logo : PNG pour garder la transparence, et pas d'agrandissement forcé (minSize/upscale).
        val sizing = if (png) "&format=png" else "&minSize=1&upscale=1"
        return "${conn.uri}/photo/:/transcode?width=$width&height=$height$sizing" +
            "&url=$encoded&X-Plex-Token=${conn.token}"
    }

    private fun formatDuration(ms: Long): String {
        val minutes = ms / 60_000
        return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${"%02d".format(minutes % 60)}"
    }

    companion object {
        private const val PLEX_TV = "https://plex.tv/api/v2"
        private const val CONNECT_MS = 10_000L
        private const val BETTER_MS = 2_500L
    }
}

/**
 * Place du premier essai réussi dans [probes] (classés du meilleur au moins bon), ou null si aucun ne réussit en
 * [maxMs]. Après une première réussite, les essais mieux classés ont encore [betterMs] pour répondre.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun firstReachable(probes: List<Deferred<Boolean>>, maxMs: Long, betterMs: Long): Int? = try {
    val first = withTimeoutOrNull(maxMs) {
        val left = probes.withIndex().toMutableList()
        var found: Int? = null
        while (found == null && left.isNotEmpty()) {
            val (index, ok) = select<Pair<Int, Boolean>> { left.forEach { (i, probe) -> probe.onAwait { i to it } } }
            if (ok) found = index else left.removeAll { it.index == index }
        }
        found
    }
    if (first == null) null else {
        val better = probes.take(first)
        withTimeoutOrNull(betterMs) { better.joinAll() }
        better.indexOfFirst { it.isCompleted && !it.isCancelled && it.getCompleted() }.takeIf { it >= 0 } ?: first
    }
} finally {
    probes.forEach { it.cancel() }
}

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else List(length()) { getJSONObject(it) }
