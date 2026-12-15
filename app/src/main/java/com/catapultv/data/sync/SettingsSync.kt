package com.catapultv.data.sync

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.catapultv.data.CityStore
import com.catapultv.data.HomeRows
import com.catapultv.data.youtube.YouTubeAuthException
import com.catapultv.data.youtube.YouTubeHttpException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** État de la sauvegarde, pour les réglages. */
sealed interface SyncStatus {
    data object Idle : SyncStatus
    data object Working : SyncStatus
    data class Saved(val at: Long) : SyncStatus
    data class Failed(val message: String) : SyncStatus
}

/**
 * Sauvegarde des réglages dans le Drive de l'utilisateur, reprise après réinstallation et synchro entre télés.
 * - Sauvegarde : dès que Drive est connecté, cette télé tient à jour son propre fichier ([DeviceSettings]).
 * - Reprise : à la connexion, si des fichiers existent déjà, [offer] les propose ; rien n'est écrit avant la réponse,
 *   pour ne pas écraser la sauvegarde d'avant la réinstallation.
 * - Synchro : pour chaque groupe « partagé », la version la plus récente de toutes les télés gagne ([SyncRules]).
 */
class SettingsSync(context: Context, private val homeRows: HomeRows, private val city: CityStore) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("sync", Context.MODE_PRIVATE)
    private val account = homeRows.drive
    private val drive = DriveFiles(account::accessToken)
    private val mutex = Mutex()
    private val cache = HashMap<String, Pair<String, DeviceSettings?>>() // fichier → (date Drive, contenu)

    /** Identifiant de cette télé : le même après une réinstallation (il ne change qu'à la remise à zéro de la télé). */
    @SuppressLint("HardwareIds")
    val deviceId: String = Settings.Secure.getString(app.contentResolver, Settings.Secure.ANDROID_ID) ?: "tele"
    val deviceName: String = Settings.Global.getString(app.contentResolver, Settings.Global.DEVICE_NAME)
        ?.takeIf { it.isNotBlank() } ?: Build.MODEL

    val connected: Boolean get() = account.connected

    var status by mutableStateOf<SyncStatus>(prefs.getLong(KEY_SAVED, 0).let { if (it > 0) SyncStatus.Saved(it) else SyncStatus.Idle })
        private set

    /** Sauvegardes trouvées à proposer (écran « Réglages retrouvés »), ou null. Cette télé d'abord, puis la plus récente. */
    var offer by mutableStateOf<List<DeviceSettings>?>(null)
        private set

    /** Groupes partagés avec les autres télés. */
    var shared by mutableStateOf(SettingsGroup.entries.filter { prefs.getBoolean("shared_${it.key}", false) }.toSet())
        private set

    /** Les autres télés vues à la dernière lecture. */
    var others by mutableStateOf<List<DeviceSettings>>(emptyList())
        private set

    /** Vrai une fois que l'utilisateur a répondu à [offer] (ou qu'il n'y avait rien à proposer). */
    private var ready: Boolean
        get() = prefs.getBoolean(KEY_READY, false)
        set(value) = prefs.edit().putBoolean(KEY_READY, value).apply()

    // --- Actions de l'utilisateur ---

    /** Juste après la connexion du compte : cherche une installation antérieure. */
    suspend fun afterLogin() {
        if (!connected) return
        ready = false
        prefs.edit().remove(KEY_UPLOADED).apply()
        cache.clear()
        sync()
    }

    /** Réglages > Reprendre une sauvegarde. Faux s'il n'y en a aucune. */
    suspend fun openOffer(): Boolean {
        guarded { offer = readAll().useful().ifEmpty { null } }
        return offer != null
    }

    /** Copie les réglages de [device] sur cette télé, une seule fois : elle reste ensuite indépendante. */
    suspend fun restore(device: DeviceSettings) {
        val now = now()
        device.groups.forEach { (group, g) -> g.value?.let { apply(group, it, now) } }
        decide(SettingsGroup.entries, share = false)
        finishOffer()
    }

    /** « Synchroniser toutes mes télés » : tous les groupes partagés, ici et sur les télés qui n'ont rien décidé. */
    suspend fun syncAll() {
        val now = now()
        // Depuis l'écran « Réglages retrouvés », on part des sauvegardes ; depuis les réglages, de cette télé.
        offer?.let { SyncRules.startingPoint(it).forEach { (group, value) -> apply(group, value, now) } }
            ?: SettingsGroup.entries.forEach { if (read(it) != null) record(it, read(it), now) }
        prefs.edit().putLong(KEY_SYNC_ALL, now).apply()
        decide(SettingsGroup.entries, share = true)
        finishOffer()
    }

    /** Garde les réglages de cette télé tels quels (« Repartir de zéro » à l'installation). */
    suspend fun keepCurrent() {
        // À la première connexion seulement : depuis les réglages, refermer l'écran ne change pas les partages.
        if (!ready && shared.isEmpty()) decide(SettingsGroup.entries, share = false)
        finishOffer()
    }

    fun cancelOffer() { offer = null }

    /** Arrête la sauvegarde sur cette télé ; les fichiers déjà dans Drive y restent. */
    fun disconnect() {
        account.disconnect()
        offer = null
        status = SyncStatus.Idle
        prefs.edit().remove(KEY_SAVED).apply()
    }

    /** Version des autres télés pour ce groupe, si elle existe et diffère de celle d'ici (il faut alors choisir). */
    fun conflict(group: SettingsGroup): GroupState? =
        SyncRules.newestShared(group, others)?.takeIf { it.value != read(group) }

    /** Partage ce groupe ; [takeOthers] : reprendre la version des autres télés plutôt que celle d'ici. */
    suspend fun share(group: SettingsGroup, takeOthers: Boolean) {
        record(group, read(group), if (takeOthers) 0 else now())
        decide(listOf(group), share = true)
        sync()
    }

    suspend fun unshare(group: SettingsGroup) {
        decide(listOf(group), share = false)
        sync()
    }

    // --- Synchro ---

    /** Un tour complet : lire les autres télés, reprendre ce qui est plus récent, enregistrer cette télé. */
    suspend fun sync() {
        if (!connected || offer != null) return
        guarded {
            noteLocalChanges()
            val files = drive.list()
            val all = readAll(files)
            if (!ready) {
                val found = all.useful()
                if (found.isNotEmpty()) { offer = found; status = SyncStatus.Idle; return@guarded }
                ready = true
            }
            others = all.filter { it.id != deviceId }
            val mine = localGroups()
            SyncRules.toJoin(mine, decidedAt(), others).forEach { group ->
                // Invitée par une autre télé : cette télé reprend la version commune.
                record(group, read(group), 0)
                prefs.edit().putBoolean("shared_${group.key}", true).apply()
                shared = shared + group
            }
            SyncRules.toAdopt(localGroups(), others).forEach { (group, g) -> apply(group, g.value!!, g.modified) }
            upload(files)
            val now = System.currentTimeMillis()
            prefs.edit().putLong(KEY_SAVED, now).apply()
            status = SyncStatus.Saved(now)
        }
    }

    /** N'écrit que si quelque chose a changé depuis la dernière écriture. */
    private suspend fun upload(files: List<DriveFile>) {
        val groups = localGroups()
        val fingerprint = DeviceSettings(deviceId, deviceName, 0, prefs.getLong(KEY_SYNC_ALL, 0), groups).toJson().toString()
        val existing = files.firstOrNull { it.deviceId == deviceId }
        if (existing != null && prefs.getString(KEY_UPLOADED, null) == fingerprint) return
        val content = DeviceSettings(
            deviceId, deviceName, System.currentTimeMillis(), prefs.getLong(KEY_SYNC_ALL, 0), groups,
        ).toJson().toString(2)
        drive.write(existing, deviceId, "$deviceName.json", content)
        prefs.edit().putString(KEY_UPLOADED, fingerprint).apply()
        Log.i(TAG, "Réglages enregistrés dans Drive")
    }

    private suspend fun readAll(files: List<DriveFile>? = null): List<DeviceSettings> =
        (files ?: drive.list()).mapNotNull { file ->
            cache[file.id]?.takeIf { it.first == file.modified }?.second
                ?: DeviceSettings.parse(drive.read(file)).also { cache[file.id] = file.modified to it }
        }

    private fun List<DeviceSettings>.useful() = filter { it.isUseful }
        .sortedWith(compareByDescending<DeviceSettings> { it.id == deviceId }.thenByDescending { it.saved })

    /** Une seule opération Drive à la fois ; les erreurs vont dans [status], jamais de plantage. */
    private suspend fun guarded(block: suspend () -> Unit) = mutex.withLock {
        val before = status
        status = SyncStatus.Working
        try {
            block()
            if (status == SyncStatus.Working) status = before
        } catch (e: CancellationException) {
            status = before
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Drive : ${e.message} ${(e as? YouTubeHttpException)?.body?.take(300).orEmpty()}")
            status = SyncStatus.Failed(
                when {
                    e is YouTubeAuthException || (e as? YouTubeHttpException)?.code == 401 -> "Google Drive à reconnecter"
                    (e as? YouTubeHttpException)?.code == 403 -> "Accès refusé par Google Drive"
                    else -> "Google Drive ne répond pas"
                }
            )
        }
    }

    private suspend fun finishOffer() {
        offer = null
        ready = true
        sync()
    }

    // --- Réglages de cette télé ---

    private fun read(group: SettingsGroup): String? = when (group) {
        SettingsGroup.ROWS -> homeRows.savedRows
        SettingsGroup.APPS -> homeRows.savedApps
        SettingsGroup.CITY -> city.cityId.orEmpty()
    }

    /** Applique une valeur venue de Drive et retient la date du choix d'origine. */
    private fun apply(group: SettingsGroup, value: String, modified: Long) {
        if (value != read(group)) {
            Log.i(TAG, "Réglage repris de Drive : ${group.key}")
            when (group) {
                SettingsGroup.ROWS -> homeRows.savedRows = value
                SettingsGroup.APPS -> homeRows.savedApps = value
                SettingsGroup.CITY -> city.setId(value.ifEmpty { null })
            }
        }
        record(group, read(group), modified)
    }

    private fun record(group: SettingsGroup, value: String?, modified: Long) =
        prefs.edit().putString("value_${group.key}", value).putLong("modified_${group.key}", modified).apply()

    /** Repère ce que l'utilisateur a changé ici depuis la dernière fois : il suffit de comparer. */
    private fun noteLocalChanges() = SettingsGroup.entries.forEach { group ->
        val value = read(group)
        val known = prefs.contains("modified_${group.key}")
        if (!known) record(group, value, if (value.isNullOrEmpty()) 0 else now())
        else if (value != prefs.getString("value_${group.key}", null)) record(group, value, now())
    }

    private fun localGroups() = SettingsGroup.entries.associateWith {
        GroupState(read(it), prefs.getLong("modified_${it.key}", 0), it in shared)
    }

    private fun decidedAt() = SettingsGroup.entries.associateWith { prefs.getLong("decided_${it.key}", 0) }

    /** Choix explicite de l'utilisateur pour [groups] : seule une demande plus récente d'une autre télé peut le changer. */
    private fun decide(groups: Collection<SettingsGroup>, share: Boolean) {
        val now = now()
        prefs.edit().apply {
            groups.forEach { putBoolean("shared_${it.key}", share).putLong("decided_${it.key}", now) }
        }.apply()
        shared = if (share) shared + groups else shared - groups.toSet()
    }

    /** L'heure, mais toujours après la dernière version connue, au cas où l'horloge d'une télé serait en retard. */
    private fun now(): Long = maxOf(
        System.currentTimeMillis(),
        (others + offer.orEmpty()).flatMap { d -> d.groups.values.map { it.modified } + d.syncAll }.maxOfOrNull { it + 1 } ?: 0,
    )

    private companion object {
        const val TAG = "CatapulTV"
        const val KEY_READY = "ready"
        const val KEY_SAVED = "saved_at"
        const val KEY_UPLOADED = "uploaded"
        const val KEY_SYNC_ALL = "sync_all"
    }
}
