package com.catapultv.data.youtube

import android.util.Log
import android.util.Xml
import com.catapultv.data.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Petites requêtes HTTP (JSON ou XML) sans bibliothèque. */
internal object Http {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 10_000): String =
        request(url, "GET", headers, null, timeoutMs, acceptErrors = false)

    suspend fun postForm(url: String, form: Map<String, String>, acceptErrors: Boolean = false): String =
        request(
            url, "POST", mapOf("Content-Type" to "application/x-www-form-urlencoded"),
            form.entries.joinToString("&") { (k, v) -> "${k.enc()}=${v.enc()}" }, 10_000, acceptErrors,
        )

    /** Autre méthode, avec un corps (Drive). */
    suspend fun send(method: String, url: String, headers: Map<String, String>, body: String): String =
        request(url, method, headers, body, 15_000, acceptErrors = false)

    /** Code de réponse de [url] et adresse de redirection éventuelle, sans lire la page ni suivre la redirection. */
    suspend fun head(url: String, timeoutMs: Int = 4_000): Pair<Int, String?> = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "HEAD"
            c.instanceFollowRedirects = false
            // L'identité par défaut d'Android fait tout rediriger vers m.youtube.com.
            c.setRequestProperty("User-Agent", "Mozilla/5.0")
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.responseCode to c.getHeaderField("Location")
        } finally {
            c.disconnect()
        }
    }

    private suspend fun request(
        url: String, method: String, headers: Map<String, String>, body: String?, timeoutMs: Int, acceptErrors: Boolean,
    ): String = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                val bytes = body.toByteArray()
                c.doOutput = true
                c.setFixedLengthStreamingMode(bytes.size)
                c.outputStream.use { it.write(bytes) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code in 200..299 || (acceptErrors && code in 400..499)) text
            else throw YouTubeHttpException(code, url.substringBefore('?'), text)
        } finally {
            c.disconnect()
        }
    }
}

class YouTubeHttpException(val code: Int, url: String, val body: String) : IOException("HTTP $code sur $url")

internal fun String.json() = JSONObject(this)
internal fun String.enc(): String = URLEncoder.encode(this, "UTF-8")

/** Une playlist du compte. */
data class YouTubePlaylist(val id: String, val title: String, val count: Int)

/**
 * Appels à l'API YouTube Data v3 (quota : 10 000 unités par jour, 1 unité par liste demandée ici ;
 * les dernières vidéos des abonnements viennent des flux RSS des chaînes, gratuits).
 */
class YouTubeApi(private val token: suspend () -> String) {

    private suspend fun call(path: String, params: Map<String, String>): JSONObject {
        val query = params.entries.joinToString("&") { (k, v) -> "$k=${v.enc()}" }
        val url = "https://www.googleapis.com/youtube/v3/$path?$query"
        return try {
            Http.get(url, mapOf("Authorization" to "Bearer ${token()}")).json()
        } catch (e: YouTubeHttpException) {
            if (e.code == 401) throw YouTubeAuthException("Jeton YouTube refusé")
            if (e.code == 403) Log.w("CatapulTV", "YouTube 403 : ${e.body.take(300)}") // quota dépassé, API non activée…
            throw e
        }
    }

    suspend fun myChannelName(): String? =
        call("channels", mapOf("part" to "snippet", "mine" to "true")).optJSONArray("items")
            ?.optJSONObject(0)?.optJSONObject("snippet")?.optString("title")

    /** Playlists du compte (jusqu'à 200). */
    suspend fun playlists(): List<YouTubePlaylist> {
        val out = mutableListOf<YouTubePlaylist>()
        var page: String? = null
        do {
            val params = mutableMapOf("part" to "snippet,contentDetails", "mine" to "true", "maxResults" to "50")
            page?.let { params["pageToken"] = it }
            val o = call("playlists", params)
            o.optJSONArray("items").objects().forEach {
                out += YouTubePlaylist(
                    id = it.getString("id"),
                    title = it.optJSONObject("snippet")?.optString("title").orEmpty(),
                    count = it.optJSONObject("contentDetails")?.optInt("itemCount") ?: 0,
                )
            }
            page = o.optString("nextPageToken").takeIf { it.isNotEmpty() }
        } while (page != null && out.size < 200)
        return out
    }

    /** Chaînes auxquelles le compte est abonné (jusqu'à 500). */
    suspend fun subscriptions(): List<String> {
        val out = mutableListOf<String>()
        var page: String? = null
        do {
            val params = mutableMapOf("part" to "snippet", "mine" to "true", "maxResults" to "50")
            page?.let { params["pageToken"] = it }
            val o = call("subscriptions", params)
            o.optJSONArray("items").objects().mapNotNullTo(out) {
                it.optJSONObject("snippet")?.optJSONObject("resourceId")?.optString("channelId")?.takeIf { id -> id.isNotEmpty() }
            }
            page = o.optString("nextPageToken").takeIf { it.isNotEmpty() }
        } while (page != null && out.size < 500)
        return out
    }

    /**
     * Dernières vidéos de toutes les chaînes suivies, les plus récentes d'abord (identifiants seulement).
     * Flux RSS de chaque chaîne (gratuit, 8 à la fois) ; si le flux ne répond pas, liste des mises en ligne de la chaîne.
     */
    suspend fun subscriptionFeed(channels: List<String>, maxAgeDays: Long = 30): List<String> = coroutineScope {
        val limit = Semaphore(8)
        val oldest = Instant.now().minus(Duration.ofDays(maxAgeDays))
        channels.map { channel ->
            async {
                limit.withPermit {
                    runCatching { channelRss(channel) }.recoverCatching { channelUploads(channel) }
                        .onFailure { Log.w("CatapulTV", "Chaîne $channel : ${it.message}") }
                        .getOrDefault(emptyList())
                }
            }
        }.awaitAll().flatten()
            .filter { it.second.isAfter(oldest) }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinct()
    }

    /** (identifiant, date de publication) des 15 dernières vidéos d'une chaîne, d'après son flux RSS, sans les Shorts. */
    private suspend fun channelRss(channelId: String): List<Pair<String, Instant>> {
        val xml = Http.get("https://www.youtube.com/feeds/videos.xml?channel_id=$channelId", timeoutMs = 8_000)
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(xml.reader())
        }
        val out = mutableListOf<Pair<String, Instant>>()
        var id: String? = null
        var inEntry = false
        var short = false // le lien d'un Short est « youtube.com/shorts/… »
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG) when (parser.name) {
                "entry" -> { inEntry = true; id = null; short = false }
                "yt:videoId" -> if (inEntry) id = parser.nextText()
                "link" -> if (inEntry) short = "/shorts/" in parser.getAttributeValue(null, "href").orEmpty()
                "published" -> if (inEntry) {
                    val date = runCatching { Instant.parse(parser.nextText()) }.getOrNull()
                    if (id != null && date != null && !short) out += id!! to date
                }
            } else if (parser.eventType == XmlPullParser.END_TAG && parser.name == "entry") inEntry = false
        }
        return out
    }

    /** Repli sans RSS : les 10 dernières mises en ligne de la chaîne (playlist « UU… », 1 unité). */
    private suspend fun channelUploads(channelId: String): List<Pair<String, Instant>> {
        if (!channelId.startsWith("UC")) return emptyList()
        val o = call("playlistItems", mapOf("part" to "contentDetails", "playlistId" to "UU" + channelId.drop(2), "maxResults" to "10"))
        return o.optJSONArray("items").objects().mapNotNull {
            val d = it.optJSONObject("contentDetails") ?: return@mapNotNull null
            val date = runCatching { Instant.parse(d.optString("videoPublishedAt")) }.getOrNull() ?: return@mapNotNull null
            d.optString("videoId").takeIf { id -> id.isNotEmpty() }?.let { id -> id to date }
        }
    }

    /** Une page de résultats : les vidéos et le jeton de la page suivante (null = fin). */
    data class Page(val items: List<MediaItem>, val next: String?)

    /** Vidéos les plus populaires au Canada. */
    suspend fun trending(pageToken: String?, size: Int): Page =
        videoPage(mapOf("chart" to "mostPopular", "regionCode" to "CA"), pageToken, size)

    /** Vidéos aimées par le compte. */
    suspend fun liked(pageToken: String?, size: Int): Page =
        videoPage(mapOf("myRating" to "like"), pageToken, size)

    /** Vidéos d'une playlist, dans son ordre. */
    suspend fun playlist(playlistId: String, pageToken: String?, size: Int): Page {
        val params = mutableMapOf("part" to "contentDetails", "playlistId" to playlistId, "maxResults" to "$size")
        pageToken?.let { params["pageToken"] = it }
        val o = call("playlistItems", params)
        val ids = o.optJSONArray("items").objects().mapNotNull { it.optJSONObject("contentDetails")?.optString("videoId") }
        return Page(videos(ids), o.optString("nextPageToken").takeIf { it.isNotEmpty() })
    }

    /** Détails de vidéos (50 au plus), dans l'ordre demandé ; les vidéos supprimées ou privées et les Shorts sont absents. */
    suspend fun videos(ids: List<String>): List<MediaItem> {
        if (ids.isEmpty()) return emptyList()
        val o = call("videos", mapOf("part" to PARTS, "id" to ids.take(50).joinToString(","), "hl" to "fr"))
        val byId = withoutShorts(o.optJSONArray("items").objects()).associate { it.getString("id") to toMediaItem(it) }
        return ids.mapNotNull(byId::get)
    }

    private suspend fun videoPage(filter: Map<String, String>, pageToken: String?, size: Int): Page {
        val params = filter + mapOf("part" to PARTS, "maxResults" to "$size", "hl" to "fr") +
            (pageToken?.let { mapOf("pageToken" to it) } ?: emptyMap())
        val o = call("videos", params)
        return Page(withoutShorts(o.optJSONArray("items").objects()).map(::toMediaItem), o.optString("nextPageToken").takeIf { it.isNotEmpty() })
    }

    /**
     * Retire les Shorts. L'API ne les signale pas, mais « youtube.com/shorts/ID » répond 200 pour un Short et redirige
     * pour une vraie vidéo. On ne demande que pour les vidéos assez courtes pour en être. Dans le doute, la vidéo reste.
     */
    private suspend fun withoutShorts(videos: List<JSONObject>): List<JSONObject> = coroutineScope {
        videos.map { v ->
            async {
                val length = v.optJSONObject("contentDetails")?.optString("duration").orEmpty()
                v.takeUnless { canBeShort(length) && isShort(v.getString("id")) }
            }
        }.awaitAll().filterNotNull()
    }

    private suspend fun isShort(id: String): Boolean = knownShorts[id] ?: try {
        val (code, location) = Http.head("https://www.youtube.com/shorts/$id")
        when {
            code == 200 -> true
            "/watch" in location.orEmpty() -> false
            else -> null // YouTube ne répond pas normalement : on redemandera la prochaine fois
        }?.also { knownShorts[id] = it } ?: false
    } catch (e: IOException) {
        false
    }

    private fun toMediaItem(v: JSONObject): MediaItem {
        val id = v.getString("id")
        val s = v.optJSONObject("snippet") ?: JSONObject()
        val title = s.optJSONObject("localized")?.optString("title")?.takeIf { it.isNotEmpty() } ?: s.optString("title")
        val description = (s.optJSONObject("localized")?.optString("description")?.takeIf { it.isNotEmpty() }
            ?: s.optString("description"))
            .lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("http") }.joinToString(" ")
            .take(400)
        val channel = s.optString("channelTitle")
        val published = runCatching { Instant.parse(s.optString("publishedAt")) }.getOrNull()
        val duration = v.optJSONObject("contentDetails")?.optString("duration")?.let(::formatDuration)
        val views = v.optJSONObject("statistics")?.optString("viewCount")?.toLongOrNull()
        val live = s.optString("liveBroadcastContent") == "live"
        val thumbs = s.optJSONObject("thumbnails")
        return MediaItem(
            id = "yt-$id",
            title = title,
            meta = listOfNotNull(
                published?.let(::relativeDate),
                if (live) "En direct" else duration,
                views?.let { "${compact(it)} vues" },
            ).joinToString(" · "),
            summary = description,
            credits = channel,
            // Miniature 16:9 sans bandes noires (mqdefault existe toujours) ; grande image si elle existe.
            posterUrl = "https://i.ytimg.com/vi/$id/mqdefault.jpg",
            backdropUrl = thumbs?.optJSONObject("maxres")?.optString("url")
                ?: thumbs?.optJSONObject("medium")?.optString("url"),
            openUri = "https://www.youtube.com/watch?v=$id",
            badge = if (live) "EN DIRECT" else duration,
        )
    }

    private companion object {
        const val PARTS = "snippet,contentDetails,statistics"
        val knownShorts = ConcurrentHashMap<String, Boolean>()
    }
}

/** Un Short dure 3 minutes au plus (avec une petite marge : les durées sont arrondies). Durée nulle : un direct. */
internal fun canBeShort(iso: String): Boolean =
    runCatching { Duration.parse(iso) }.getOrNull()?.seconds in 1L..185L

/** « PT1H2M3S » → « 1:02:03 » ; « PT4M5S » → « 4:05 ». */
internal fun formatDuration(iso: String): String? {
    val d = runCatching { Duration.parse(iso) }.getOrNull() ?: return null
    if (d.isZero) return null
    val h = d.toHours()
    val m = d.toMinutesPart()
    val s = d.toSecondsPart()
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** « il y a 3 h », « il y a 2 j », « 4 mars », « 4 mars 2024 ». */
internal fun relativeDate(date: Instant, now: Instant = Instant.now()): String {
    val age = Duration.between(date, now)
    return when {
        age.toMinutes() < 60 -> "il y a ${age.toMinutes().coerceAtLeast(1)} min"
        age.toHours() < 24 -> "il y a ${age.toHours()} h"
        age.toDays() < 7 -> "il y a ${age.toDays()} j"
        else -> {
            val local = date.atZone(ZoneId.systemDefault())
            val sameYear = local.year == now.atZone(ZoneId.systemDefault()).year
            local.format(DateTimeFormatter.ofPattern(if (sameYear) "d MMM" else "d MMM yyyy", Locale.CANADA_FRENCH))
        }
    }
}

/** 1 234 → « 1,2 k » ; 3 400 000 → « 3,4 M ». */
internal fun compact(n: Long): String {
    val nf = NumberFormat.getNumberInstance(Locale.CANADA_FRENCH).apply { maximumFractionDigits = 1 }
    return when {
        n >= 1_000_000_000 -> "${nf.format(n / 1e9)} G"
        n >= 1_000_000 -> "${nf.format(n / 1e6)} M"
        n >= 1_000 -> "${nf.format(n / 1e3)} k"
        else -> "$n"
    }
}

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else List(length()) { getJSONObject(it) }
