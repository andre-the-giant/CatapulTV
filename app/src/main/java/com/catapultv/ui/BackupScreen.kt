package com.catapultv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.catapultv.data.City
import com.catapultv.data.loadCities
import com.catapultv.data.sync.DeviceSettings
import com.catapultv.data.sync.SettingsGroup
import com.catapultv.data.sync.SettingsSync
import com.catapultv.data.sync.SyncStatus
import org.json.JSONArray
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Valeur courte de l'entrée « Sauvegarde et télés » dans les réglages. */
fun backupValue(sync: SettingsSync): String = when {
    !sync.connected -> "Désactivée"
    sync.status is SyncStatus.Failed -> "À vérifier"
    sync.shared.isNotEmpty() -> "Synchronisée"
    else -> "Activée"
}

/** Réglages > Sauvegarde et télés : sauvegarde dans Drive, reprise, et ce qui est partagé entre les télés. */
@Composable
fun BackupScreen(
    sync: SettingsSync,
    launch: (suspend () -> Unit) -> Unit,
    onConnect: () -> Unit,
    onClose: () -> Unit,
) {
    var entry by remember { mutableIntStateOf(0) }
    // Groupe à partager alors que les autres télés ont déjà une autre version : il faut choisir laquelle garder.
    var choosing by remember { mutableStateOf<SettingsGroup?>(null) }
    var nothingFound by remember { mutableStateOf(false) }
    var confirmAll by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    BackHandler { if (choosing != null) choosing = null else onClose() }

    choosing?.let { group ->
        val done = { takeOthers: Boolean -> choosing = null; launch { sync.share(group, takeOthers) } }
        SettingsFrame(
            group.label, "Quelle version garder sur toutes les télés ?",
            listOf(
                SettingsItem(
                    MenuIcon.BACKUP, "Celle des autres télés", "", "Cette télé reprend les réglages de tes autres télés.",
                    onClick = { done(true) },
                ),
                SettingsItem(
                    MenuIcon.TV, "Celle de cette télé", "", "Tes autres télés reprennent les réglages de celle-ci.",
                    onClick = { done(false) },
                ),
            ),
            0, {},
        )
        return
    }

    if (!sync.connected) {
        SettingsFrame(
            "Sauvegarde et télés", "Désactivée",
            listOf(
                SettingsItem(
                    MenuIcon.BACKUP, "Connecter Google Drive", "",
                    "Tes rangées, tes applis et ta ville seront gardées dans un dossier « CatapulTV » de ton Drive. " +
                        "CatapulTV ne voit que ce dossier, rien d'autre. C'est une connexion à part de celle de YouTube.",
                    onClick = onConnect,
                ),
            ),
            0, {},
        )
        return
    }

    val status = sync.status
    val items = buildList {
        add(
            SettingsItem(
                MenuIcon.BACKUP, "Sauvegarder maintenant",
                when (status) {
                    is SyncStatus.Working -> "En cours…"
                    is SyncStatus.Saved -> formatDate(status.at)
                    is SyncStatus.Failed -> "Échec"
                    SyncStatus.Idle -> ""
                },
                if (status is SyncStatus.Failed) "${status.message}. OK pour réessayer."
                else "La sauvegarde est automatique, dans le dossier « CatapulTV » de ton Drive. " +
                    "Tes connexions Plex et Google n'y sont jamais.",
                onClick = { launch { sync.sync() } },
            )
        )
        SettingsGroup.entries.forEach { group ->
            val shared = group in sync.shared
            add(
                SettingsItem(
                    when (group) {
                        SettingsGroup.ROWS -> MenuIcon.ROWS
                        SettingsGroup.APPS -> MenuIcon.APPS
                        SettingsGroup.CITY -> MenuIcon.CITY
                    },
                    group.label, if (shared) "Partagé" else "Propre à cette télé",
                    if (shared) "Un changement sur une télé se retrouve sur les autres. OK pour garder un réglage propre à cette télé."
                    else "Ce réglage ne concerne que cette télé. OK pour le partager avec tes autres télés.",
                    onClick = {
                        when {
                            shared -> launch { sync.unshare(group) }
                            sync.conflict(group) != null -> choosing = group
                            else -> launch { sync.share(group, takeOthers = false) }
                        }
                    },
                )
            )
        }
        add(
            SettingsItem(
                MenuIcon.TV, "Synchroniser toutes mes télés", "",
                if (confirmAll) "OK encore une fois : toutes tes télés reliées à ce compte Google prendront les réglages de celle-ci."
                else "Mêmes rangées, mêmes applis et même ville sur toutes tes télés reliées à ce compte Google" +
                    sync.others.takeIf { it.isNotEmpty() }?.joinToString(prefix = " (", postfix = ")") { it.name }.orEmpty() + ".",
                onClick = { if (confirmAll) { confirmAll = false; launch { sync.syncAll() } } else confirmAll = true },
                onFocusLost = { confirmAll = false },
            )
        )
        add(
            SettingsItem(
                MenuIcon.GUIDE, "Reprendre une sauvegarde", "",
                if (nothingFound) "Aucune sauvegarde lisible pour l'instant."
                else "Copier sur cette télé les réglages sauvegardés par l'une de tes télés.",
                onClick = { launch { nothingFound = !sync.openOffer() } },
            )
        )
        add(
            SettingsItem(
                MenuIcon.POWER, "Déconnecter Google Drive", "",
                if (confirmLogout) "OK encore une fois pour arrêter la sauvegarde sur cette télé."
                else "Arrêter la sauvegarde et la synchro sur cette télé. Les fichiers déjà dans ton Drive y restent.",
                onClick = { if (confirmLogout) sync.disconnect() else confirmLogout = true },
                onFocusLost = { confirmLogout = false },
            )
        )
    }
    SettingsFrame("Sauvegarde et télés", sync.deviceName, items, entry) { entry = it }
}

/**
 * « Réglages retrouvés » : proposé tout seul quand la connexion à Drive trouve une installation antérieure, ou depuis
 * Réglages > Reprendre une sauvegarde. [firstTime] : accueil guidé en cours. [onDone] : vrai si des réglages sont repris.
 */
@Composable
fun RestoreScreen(
    sync: SettingsSync,
    found: List<DeviceSettings>,
    firstTime: Boolean,
    launch: (suspend () -> Unit) -> Unit,
    onDone: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val cities = remember { loadCities(context) }
    BackHandler { if (!firstTime) { sync.cancelOffer(); onDone(false) } }
    val items = buildList {
        found.forEach { device ->
            add(
                SettingsItem(
                    MenuIcon.TV, device.name + if (device.id == sync.deviceId) " (cette télé)" else "", formatDate(device.saved),
                    "Reprendre ces réglages : ${summary(device, cities)}. Cette télé restera ensuite indépendante.",
                    onClick = { onDone(true); launch { sync.restore(device) } },
                )
            )
        }
        add(
            SettingsItem(
                MenuIcon.BACKUP, "Synchroniser toutes mes télés", "",
                "Reprendre les réglages les plus récents, et garder les mêmes sur toutes tes télés à partir de maintenant.",
                onClick = { onDone(true); launch { sync.syncAll() } },
            )
        )
        add(
            SettingsItem(
                MenuIcon.POWER, if (firstTime) "Repartir de zéro" else "Garder les réglages actuels", "",
                if (firstTime) "Régler cette télé comme une nouvelle. Si elle avait une sauvegarde, la nouvelle la remplacera."
                else "Ne rien changer sur cette télé.",
                onClick = { onDone(false); launch { sync.keepCurrent() } },
            )
        )
    }
    SettingsFrame("Réglages retrouvés", "CatapulTV était déjà installé avec ce compte Google.", items, 0) {}
}

/** « 6 rangées, 4 applis, météo de Kingston ». */
private fun summary(device: DeviceSettings, cities: List<City>): String {
    fun count(group: SettingsGroup) =
        device.groups[group]?.value?.let { runCatching { JSONArray(it).length() }.getOrNull() } ?: 0
    fun plural(n: Int, word: String) = "$n $word${if (n > 1) "s" else ""}"
    val city = device.groups[SettingsGroup.CITY]?.value?.let { id -> cities.firstOrNull { it.id == id }?.name }
    return listOf(
        plural(count(SettingsGroup.ROWS), "rangée"), plural(count(SettingsGroup.APPS), "appli"),
        city?.let { "météo de $it" } ?: "pas de météo",
    ).joinToString()
}

private val DateFormat = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.CANADA_FRENCH)
private fun formatDate(ms: Long): String =
    if (ms <= 0) "" else DateFormat.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
