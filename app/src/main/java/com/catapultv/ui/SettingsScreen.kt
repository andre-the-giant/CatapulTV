package com.catapultv.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.catapultv.data.loadCities
import com.catapultv.data.youtube.YouTubeAccount

/**
 * Réglages de CatapulTV (OK sur ⚙) : applis et rangées de l'accueil, comptes Plex et YouTube, ville de la météo,
 * accueil guidé, réglages de la télé. Retour revient à l'accueil.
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
    onCity: () -> Unit,
    onOnboarding: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val entryFocus = remember { List(ENTRY_COUNT) { FocusRequester() } }
    val cityName = remember(cityId) { cityId?.let { id -> loadCities(context).firstOrNull { it.id == id }?.name ?: id } }
    var confirmLogout by remember { mutableStateOf(false) }      // YouTube : deux OK pour déconnecter
    var confirmPlexLogout by remember { mutableStateOf(false) }  // Plex : pareil
    RequestInitialFocus(entryFocus[focusedEntry.coerceIn(0, ENTRY_COUNT - 1)])
    // Chaque entrée : sa cible de focus, et on retient qu'elle est sélectionnée.
    fun entry(i: Int) = Modifier.focusRequester(entryFocus[i]).onFocusChanged { if (it.isFocused) onEntryFocused(i) }
    BackHandler(onBack = onClose)

    Column(
        Modifier.fillMaxSize().background(ScreenBackground)
            .padding(horizontal = Safe.horizontal, vertical = Safe.vertical + 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SettingsIcon(Color.White, size = 28.dp)
            Spacer(Modifier.width(14.dp))
            Text("Réglages", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Spacer(Modifier.height(4.dp))
        Text("Retour pour revenir à l'accueil.", fontSize = 14.sp, color = TextSecondary)
        Spacer(Modifier.height(24.dp))

        // 7 entrées : plus haut que l'écran, la liste défile pour suivre la sélection.
        Column(
            Modifier.width(600.dp).verticalScroll(rememberScrollState()).padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SettingsEntry(
                title = "Applis de l'accueil",
                description = "Choisir les applis de la première rangée et leur ordre.",
                onClick = onApps,
                modifier = entry(0),
            )
            SettingsEntry(
                modifier = entry(1),
                title = "Rangées de l'accueil",
                description = if (canEditRows) "Ajouter, retirer, réordonner les rangées Plex et YouTube."
                else "Disponible une fois connecté à Plex ou à YouTube.",
                enabled = canEditRows,
                onClick = onRows,
            )
            SettingsEntry(
                modifier = entry(2),
                title = "Compte Plex",
                description = when {
                    !plexConnected -> "Non connecté. OK pour se connecter avec un code sur plex.tv/link."
                    confirmPlexLogout -> "OK encore une fois pour déconnecter le compte."
                    else -> "Connecté. OK pour se déconnecter."
                },
                onClick = {
                    when {
                        !plexConnected -> onPlexLogin()
                        confirmPlexLogout -> { confirmPlexLogout = false; onPlexLogout() }
                        else -> confirmPlexLogout = true
                    }
                },
                onFocusLost = { confirmPlexLogout = false },
            )
            SettingsEntry(
                modifier = entry(3),
                title = "Compte YouTube",
                description = when {
                    !youtube.configured -> "Identifiants Google manquants dans la compilation (voir docs/PROGRESS.md, étape 7)."
                    !youtube.connected -> "Non connecté. OK pour se connecter avec un code sur google.com/device."
                    confirmLogout -> "OK encore une fois pour déconnecter le compte."
                    else -> "Connecté${youtube.accountName?.let { " : $it" } ?: ""}. OK pour se déconnecter."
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
            )
            SettingsEntry(
                modifier = entry(4),
                title = "Ville de la météo",
                description = cityName?.let { "$it (Environnement Canada)." } ?: "Aucune : pas de météo dans la barre du haut.",
                onClick = onCity,
            )
            SettingsEntry(
                modifier = entry(5),
                title = "Accueil guidé",
                description = "Revoir les écrans du premier lancement (touche Home, ville, applis, comptes).",
                onClick = onOnboarding,
            )
            SettingsEntry(
                modifier = entry(6),
                title = "Réglages de la télé",
                description = "Réseau, image, son, applis… (réglages Android).",
                onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } },
            )
        }
    }
}

private const val ENTRY_COUNT = 7

/** Une entrée des réglages : barre d'accent à gauche, titre, description. Blanche quand elle a le focus. */
@Composable
private fun SettingsEntry(
    title: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onFocusLost: () -> Unit = {},
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(62.dp).onFocusChanged { if (!it.isFocused) onFocusLost() },
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Panel, contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
            pressedContainerColor = Accent, pressedContentColor = Color.Black,
            disabledContainerColor = Panel, disabledContentColor = TextSecondary,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(if (enabled) Accent else Color.Transparent))
            Column(Modifier.padding(horizontal = 18.dp)) {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(description, fontSize = 13.sp, modifier = Modifier.alpha(0.7f))
            }
        }
    }
}
