package com.catapultv.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.catapultv.BuildConfig
import com.catapultv.data.BootSetting
import com.catapultv.data.homeServiceEnabled
import com.catapultv.data.loadCities
import com.catapultv.data.youtube.YouTubeAccount

/** Une entrée des réglages (aussi « Sauvegarde et télés ») : icône, titre, valeur courte (dans la liste), explication (dans le panneau de droite). */
internal class SettingsItem(
    val icon: MenuIcon,
    val title: String,
    val value: String,
    val detail: String,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
    val onFocusLost: () -> Unit = {},
)

/**
 * Réglages de CatapulTV (OK sur ⚙), style « Ciné ambiant » : fond flouté de l'accueil, liste en verre à gauche,
 * à droite le détail de l'entrée sélectionnée (grande icône, valeur actuelle, explication). Retour = accueil.
 */
@Composable
fun SettingsScreen(
    plexConnected: Boolean,
    canEditRows: Boolean,
    youtube: YouTubeAccount,
    cityId: String?,
    focusedEntry: Int,               // entrée sélectionnée à l'ouverture : celle d'où l'on revient
    onEntryFocused: (Int) -> Unit,
    onApps: () -> Unit,
    onRows: () -> Unit,
    onPlexLogin: () -> Unit,
    onPlexLogout: () -> Unit,
    onYouTubeLogin: () -> Unit,
    onYouTubeLogout: () -> Unit,
    backupValue: String,
    onBackup: () -> Unit,
    onCity: () -> Unit,
    onOnboarding: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val cityName = remember(cityId) { cityId?.let { id -> loadCities(context).firstOrNull { it.id == id }?.name ?: id } }
    var confirmLogout by remember { mutableStateOf(false) }      // YouTube : deux OK pour déconnecter
    var confirmPlexLogout by remember { mutableStateOf(false) }  // Plex : pareil
    val homeService = remember { homeServiceEnabled(context) }
    val bootSetting = remember { BootSetting(context) }
    var openOnBoot by remember { mutableStateOf(bootSetting.enabled) }
    BackHandler(onBack = onClose)

    val items = listOf(
        SettingsItem(
            MenuIcon.APPS, "Applis de l'accueil", "Première rangée",
            "Choisir les applis de la première rangée de l'accueil, et leur ordre.",
            onClick = onApps,
        ),
        SettingsItem(
            MenuIcon.ROWS, "Rangées de l'accueil", if (canEditRows) "Plex et YouTube" else "Aucun compte connecté",
            if (canEditRows) "Ajouter, retirer et réordonner les rangées Plex et YouTube."
            else "Disponible une fois connecté à Plex ou à YouTube.",
            enabled = canEditRows, onClick = onRows,
        ),
        SettingsItem(
            MenuIcon.PLEX, "Compte Plex", if (plexConnected) "Connecté" else "Non connecté",
            when {
                !plexConnected -> "OK pour se connecter avec un code à saisir sur plex.tv/link."
                confirmPlexLogout -> "OK encore une fois pour déconnecter le compte."
                else -> "Tes films et séries, et ceux des serveurs partagés avec toi. OK pour se déconnecter."
            },
            onClick = {
                when {
                    !plexConnected -> onPlexLogin()
                    confirmPlexLogout -> { confirmPlexLogout = false; onPlexLogout() }
                    else -> confirmPlexLogout = true
                }
            },
            onFocusLost = { confirmPlexLogout = false },
        ),
        SettingsItem(
            MenuIcon.YOUTUBE, "Compte YouTube",
            when {
                !youtube.configured -> "Indisponible"
                youtube.connected -> youtube.accountName ?: "Connecté"
                else -> "Non connecté"
            },
            when {
                !youtube.configured -> "Identifiants Google manquants dans la compilation (voir docs/PROGRESS.md, étape 7)."
                !youtube.connected -> "OK pour se connecter avec un code à saisir sur google.com/device. Accès en lecture seule."
                confirmLogout -> "OK encore une fois pour déconnecter le compte."
                else -> "Abonnements, playlists, vidéos aimées. OK pour se déconnecter."
            },
            enabled = youtube.configured,
            onClick = {
                when {
                    !youtube.connected -> onYouTubeLogin()
                    confirmLogout -> { confirmLogout = false; onYouTubeLogout() }
                    else -> confirmLogout = true
                }
            },
            onFocusLost = { confirmLogout = false },
        ),
        SettingsItem(
            MenuIcon.BACKUP, "Sauvegarde et télés", backupValue,
            "Sauvegarder les réglages dans ton Google Drive, les retrouver après une réinstallation, " +
                "ou garder les mêmes sur toutes tes télés.",
            enabled = youtube.configured, onClick = onBackup,
        ),
        SettingsItem(
            MenuIcon.CITY, "Ville de la météo", cityName ?: "Aucune",
            if (cityName != null) "Météo d'Environnement Canada pour $cityName, en haut de l'accueil."
            else "Aucune ville : pas de météo en haut de l'accueil.",
            onClick = onCity,
        ),
        SettingsItem(
            MenuIcon.GUIDE, "Accueil guidé", "Premier lancement",
            "Revoir les écrans du premier lancement : touche Home, ville, applis, comptes.",
            onClick = onOnboarding,
        ),
        SettingsItem(
            MenuIcon.POWER, "Ouvrir au démarrage", if (openOnBoot) "Oui" else "Non",
            if (!homeService) "Demande le service « CatapulTV — touche Home », à activer dans Accueil guidé."
            else if (openOnBoot) "CatapulTV s'ouvre quand la télé démarre. OK pour laisser l'accueil Google TV."
            else "L'accueil Google TV s'affiche quand la télé démarre. OK pour ouvrir CatapulTV à la place.",
            onClick = { openOnBoot = !openOnBoot; bootSetting.enabled = openOnBoot },
        ),
        SettingsItem(
            MenuIcon.TV, "Réglages de la télé", "Android",
            "Réseau, image, son, applis… Les réglages Android de la télé.",
            onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } },
        ),
    )
    SettingsFrame("Réglages", "CatapulTV ${BuildConfig.VERSION_NAME} · Your Web Squad", items, focusedEntry, onEntryFocused)
}

/** Le cadre commun : titre et liste en verre à gauche, détail de l'entrée sélectionnée à droite. */
@Composable
internal fun SettingsFrame(
    title: String,
    subtitle: String,
    items: List<SettingsItem>,
    focusedEntry: Int,
    onEntryFocused: (Int) -> Unit,
) {
    var current by remember { mutableIntStateOf(focusedEntry) }
    val entryFocus = remember(items.size) { List(items.size) { FocusRequester() } }
    RequestInitialFocus(entryFocus[focusedEntry.coerceIn(0, items.size - 1)])

    Row(
        Modifier.fillMaxSize().menuBackground()
            .padding(horizontal = Safe.horizontal + 16.dp, vertical = Safe.vertical + 16.dp)
    ) {
        // --- Liste ---
        Column(Modifier.width(440.dp).fillMaxHeight()) {
            Text(title, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = MenuText)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, fontSize = 15.sp, color = MenuTextFaint)
            Spacer(Modifier.height(22.dp))
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(vertical = 6.dp, horizontal = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items.forEachIndexed { i, item ->
                    SettingsEntry(
                        item,
                        Modifier.focusRequester(entryFocus[i]).onFocusChanged {
                            if (it.isFocused) { current = i; onEntryFocused(i) } else item.onFocusLost()
                        },
                    )
                }
            }
        }
        Spacer(Modifier.width(48.dp))
        // --- Détail de l'entrée sélectionnée ---
        val item = items[current.coerceIn(0, items.size - 1)]
        Column(Modifier.weight(1f).fillMaxHeight().padding(top = 86.dp)) {
            MenuIconView(item.icon, MenuText.copy(alpha = if (item.enabled) 0.9f else 0.4f), size = 72.dp)
            Spacer(Modifier.height(28.dp))
            Text(item.title, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = MenuText)
            Spacer(Modifier.height(6.dp))
            Text(item.value, fontSize = 18.sp, color = Accent)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.width(56.dp).height(1.dp).background(Hairline))
            Spacer(Modifier.height(18.dp))
            Text(item.detail, fontSize = 19.sp, color = MenuTextDim, lineHeight = 28.sp, modifier = Modifier.width(420.dp))
        }
    }
}

/** Une entrée : icône, titre, valeur à droite. Verre au repos, verre clair et contour blanc quand sélectionnée. */
@Composable
private fun SettingsEntry(item: SettingsItem, modifier: Modifier) {
    Surface(
        onClick = item.onClick,
        enabled = item.enabled,
        modifier = modifier.fillMaxWidth().height(56.dp),
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        colors = glassColors(),
        border = glassBorder(),
        scale = glassScale(),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            MenuIconView(item.icon, LocalContentColor.current.copy(alpha = 0.85f), size = 20.dp)
            Spacer(Modifier.width(16.dp))
            Text(item.title, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(
                item.value, fontSize = 14.sp, color = LocalContentColor.current.copy(alpha = 0.55f),
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End,
                modifier = Modifier.width(140.dp).padding(start = 8.dp),
            )
        }
    }
}
