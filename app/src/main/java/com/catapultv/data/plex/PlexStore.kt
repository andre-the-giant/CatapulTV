package com.catapultv.data.plex

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Ce qu'une rangée Plex montre dans une bibliothèque. */
enum class PlexContent(val label: String) {
    RECENT("ajouts récents"),
    ON_DECK("en cours"),
    ALL("tout"),
}

/**
 * Définition d'une rangée Plex : un serveur, une bibliothèque de ce serveur, un contenu.
 * Les noms (serveur, bibliothèque) sont gardés pour titrer la rangée sans appel réseau.
 */
data class PlexRowSpec(
    val serverId: String,
    val serverName: String,
    val sectionKey: String,
    val sectionTitle: String,
    val sectionType: String, // movie ou show
    val content: PlexContent,
) {
    val title: String get() = "$sectionTitle · ${content.label} · $serverName"

    /** Identité d'une rangée : même serveur, même bibliothèque, même contenu. */
    val id: String get() = "$serverId/$sectionKey/${content.name}"

    fun toJson(): JSONObject = JSONObject()
        .put("serverId", serverId).put("serverName", serverName)
        .put("sectionKey", sectionKey).put("sectionTitle", sectionTitle)
        .put("sectionType", sectionType).put("content", content.name)

    companion object {
        fun fromJson(o: JSONObject) = PlexRowSpec(
            serverId = o.getString("serverId"),
            serverName = o.optString("serverName"),
            sectionKey = o.getString("sectionKey"),
            sectionTitle = o.optString("sectionTitle"),
            sectionType = o.optString("sectionType"),
            content = runCatching { PlexContent.valueOf(o.getString("content")) }.getOrDefault(PlexContent.RECENT),
        )
    }
}

/** Réglages Plex gardés sur la télé uniquement (préférences privées de l'appli). */
class PlexStore(context: Context) {
    private val prefs = context.getSharedPreferences("plex", Context.MODE_PRIVATE).apply {
        // Anciennes rangées créées automatiquement : effacées pour proposer le choix.
        if (contains("rows")) edit().remove("rows").apply()
    }

    /** Identifiant de cet appareil auprès de Plex, tiré une fois pour toutes. */
    val clientId: String
        get() = prefs.getString(KEY_CLIENT_ID, null)
            ?: UUID.randomUUID().toString().also { prefs.edit().putString(KEY_CLIENT_ID, it).apply() }

    var token: String?
        get() = prefs.getString(KEY_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_TOKEN, value).apply()

    /** Rangées choisies, dans l'ordre. null = jamais définies (on proposera celles par défaut). */
    var rows: List<PlexRowSpec>?
        get() = prefs.getString(KEY_ROWS, null)?.let { raw ->
            runCatching {
                val arr = JSONArray(raw)
                List(arr.length()) { PlexRowSpec.fromJson(arr.getJSONObject(it)) }
            }.getOrNull()
        }
        set(value) = prefs.edit().putString(
            KEY_ROWS, value?.let { list -> JSONArray().apply { list.forEach { put(it.toJson()) } }.toString() }
        ).apply()

    private companion object {
        const val KEY_CLIENT_ID = "client_id"
        const val KEY_TOKEN = "token"
        const val KEY_ROWS = "row_specs"
    }
}
