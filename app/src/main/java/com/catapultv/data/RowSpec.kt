package com.catapultv.data

import android.content.Context
import com.catapultv.data.plex.PlexRowSpec
import com.catapultv.data.youtube.YouTubeContent
import org.json.JSONArray
import org.json.JSONObject

/**
 * Définition d'une rangée de l'accueil (après la rangée « Applis ») : une appli et une source.
 * [id] l'identifie ; [caption] la titre sous le logo (lignes séparées par « · ») ; [subtitle] la décrit dans les réglages.
 * [starred] : rangée étoilée, ses derniers éléments passent dans les highlights.
 */
sealed interface RowSpec {
    val id: String
    val name: String
    val subtitle: String
    val caption: String
    val starred: Boolean
    fun withStar(starred: Boolean): RowSpec
    fun toJson(): JSONObject

    data class Plex(val spec: PlexRowSpec, override val starred: Boolean = false) : RowSpec {
        override val id get() = "plex/${spec.id}"
        override val name get() = spec.sectionTitle
        override val subtitle get() = "Plex · ${spec.content.label} · ${spec.serverName}"
        override val caption get() = spec.title
        override fun withStar(starred: Boolean) = copy(starred = starred)
        override fun toJson(): JSONObject = spec.toJson().put("app", "plex").putStar(starred)
    }

    data class YouTube(
        val content: YouTubeContent, val playlistId: String? = null, val playlistTitle: String? = null,
        override val starred: Boolean = false,
    ) : RowSpec {
        override val id get() = "youtube/${content.name}/${playlistId.orEmpty()}"
        override val name get() = if (content == YouTubeContent.PLAYLIST) playlistTitle ?: "Playlist" else content.label
        override val subtitle get() = if (content == YouTubeContent.PLAYLIST) "YouTube · playlist" else "YouTube"
        override val caption get() = if (content == YouTubeContent.PLAYLIST) "$name · playlist" else content.label
        override fun withStar(starred: Boolean) = copy(starred = starred)
        override fun toJson(): JSONObject = JSONObject().put("app", "youtube").put("content", content.name)
            .put("playlistId", playlistId).put("playlistTitle", playlistTitle)
            .putStar(starred)
    }

    companion object {
        fun fromJson(o: JSONObject): RowSpec? = when (o.optString("app")) {
            "plex" -> Plex(PlexRowSpec.fromJson(o), o.optBoolean(KEY_STAR))
            "youtube" -> runCatching { YouTubeContent.valueOf(o.getString("content")) }.getOrNull()?.let {
                YouTube(
                    it, o.optString("playlistId").ifEmpty { null }, o.optString("playlistTitle").ifEmpty { null },
                    o.optBoolean(KEY_STAR),
                )
            }
            else -> null
        }

        private const val KEY_STAR = "star"

        /** Écrite seulement si la rangée est étoilée : les réglages déjà enregistrés ne changent pas. */
        private fun JSONObject.putStar(starred: Boolean) = apply { if (starred) put(KEY_STAR, true) }
    }
}

/** Les rangées choisies (toutes applis confondues), dans l'ordre, gardées sur la télé. */
class RowsStore(context: Context) {
    private val prefs = context.getSharedPreferences("rows", Context.MODE_PRIVATE)

    /** Texte enregistré tel quel (sauvegarde et synchro des réglages). */
    var raw: String?
        get() = prefs.getString(KEY_SPECS, null)
        set(value) = prefs.edit().putString(KEY_SPECS, value).apply()

    /** null = jamais enregistrées ici (on reprend alors les anciennes rangées Plex, s'il y en a). */
    var specs: List<RowSpec>?
        get() = prefs.getString(KEY_SPECS, null)?.let { raw ->
            runCatching {
                val arr = JSONArray(raw)
                List(arr.length()) { RowSpec.fromJson(arr.getJSONObject(it)) }.filterNotNull()
            }.getOrNull()
        }
        set(value) = prefs.edit().putString(
            KEY_SPECS, value?.let { list -> JSONArray().apply { list.forEach { put(it.toJson()) } }.toString() }
        ).apply()

    private companion object {
        const val KEY_SPECS = "specs"
    }
}
