package com.catapultv.data.sync

import org.json.JSONObject

/** Les réglages sauvegardés, par groupe : chacun peut être partagé entre les télés ou propre à chacune. */
enum class SettingsGroup(val key: String, val label: String) {
    ROWS("rows", "Rangées de l'accueil"),
    APPS("apps", "Applis de l'accueil"),
    CITY("city", "Ville de la météo"),
}

/**
 * Un groupe sur une télé. [value] : le réglage tel qu'enregistré sur la télé (null = jamais réglé ; ville "" = aucune).
 * [modified] : date du choix fait par l'utilisateur, gardée telle quelle quand une autre télé le reprend.
 */
data class GroupState(val value: String?, val modified: Long, val shared: Boolean)

/**
 * Le fichier d'une télé dans le Drive de l'utilisateur. Chaque télé n'écrit que le sien et lit ceux des autres :
 * il n'y a donc jamais deux télés qui écrivent au même endroit. Aucun jeton Plex ou Google dedans.
 * [syncAll] : date à laquelle « Synchroniser toutes mes télés » a été choisi sur cette télé (0 = jamais).
 */
data class DeviceSettings(
    val id: String,
    val name: String,
    val saved: Long,
    val syncAll: Long,
    val groups: Map<SettingsGroup, GroupState>,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("version", VERSION).put("id", id).put("name", name).put("saved", saved).put("syncAll", syncAll)
        .put("groups", JSONObject().apply {
            groups.forEach { (group, g) ->
                put(group.key, JSONObject().put("value", g.value).put("modified", g.modified).put("shared", g.shared))
            }
        })

    /** Au moins un réglage à reprendre. */
    val isUseful: Boolean get() = groups.values.any { !it.value.isNullOrEmpty() }

    companion object {
        private const val VERSION = 1

        /** null si le fichier est illisible (vide, abîmé, modifié à la main). */
        fun parse(text: String): DeviceSettings? = runCatching {
            val o = JSONObject(text)
            val groups = o.getJSONObject("groups")
            DeviceSettings(
                id = o.getString("id"), name = o.optString("name", "Télé"),
                saved = o.optLong("saved"), syncAll = o.optLong("syncAll"),
                groups = SettingsGroup.entries.mapNotNull { group ->
                    groups.optJSONObject(group.key)?.let {
                        val value = if (it.isNull("value")) null else it.getString("value")
                        group to GroupState(value, it.optLong("modified"), it.optBoolean("shared"))
                    }
                }.toMap(),
            )
        }.getOrNull()
    }
}

/** Les règles de la synchro, sans réseau ni Android (testées dans `SyncRulesTest`). */
object SyncRules {

    /** La version partagée la plus récente de ce groupe sur les autres télés. */
    fun newestShared(group: SettingsGroup, others: List<DeviceSettings>): GroupState? =
        others.mapNotNull { it.groups[group] }.filter { it.shared && it.value != null }.maxByOrNull { it.modified }

    /** Ce que cette télé doit reprendre des autres : ses groupes partagés dont il existe une version plus récente. */
    fun toAdopt(mine: Map<SettingsGroup, GroupState>, others: List<DeviceSettings>): Map<SettingsGroup, GroupState> =
        mine.filterValues { it.shared }.mapNotNull { (group, local) ->
            newestShared(group, others)?.takeIf { it.modified > local.modified }?.let { group to it }
        }.toMap()

    /**
     * Groupes à passer en « partagé » parce qu'une autre télé a demandé « Synchroniser toutes mes télés ».
     * La décision la plus récente l'emporte : un groupe réglé ici après cette demande ([decidedAt]) ne bouge pas.
     */
    fun toJoin(
        mine: Map<SettingsGroup, GroupState>, decidedAt: Map<SettingsGroup, Long>, others: List<DeviceSettings>,
    ): Set<SettingsGroup> {
        val asked = others.maxOfOrNull { it.syncAll } ?: 0
        return mine.filter { (group, g) ->
            !g.shared && asked > (decidedAt[group] ?: 0) && newestShared(group, others) != null
        }.keys
    }

    /**
     * Point de départ de « Synchroniser toutes mes télés » depuis une télé qu'on vient d'installer : la version
     * partagée la plus récente, sinon celle de la sauvegarde la plus récente.
     */
    fun startingPoint(devices: List<DeviceSettings>): Map<SettingsGroup, String> =
        SettingsGroup.entries.mapNotNull { group ->
            val value = newestShared(group, devices)?.value
                ?: devices.sortedByDescending { it.saved }.firstNotNullOfOrNull { it.groups[group]?.value }
            value?.let { group to it }
        }.toMap()
}
