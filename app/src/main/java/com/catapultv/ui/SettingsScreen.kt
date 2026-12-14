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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

/**
 * Réglages de CatapulTV (OK sur ⚙) : applis de l'accueil, rangées Plex, réglages de la télé.
 * Retour revient à l'accueil.
 */
@Composable
fun SettingsScreen(
    plexConnected: Boolean,
    onApps: () -> Unit,
    onPlexRows: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val firstFocus = remember { FocusRequester() }
    RequestInitialFocus(firstFocus)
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
        Spacer(Modifier.height(28.dp))

        Column(Modifier.width(560.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingsEntry(
                title = "Applis de l'accueil",
                description = "Choisir les applis de la première rangée et leur ordre.",
                onClick = onApps,
                modifier = Modifier.focusRequester(firstFocus),
            )
            SettingsEntry(
                title = "Rangées Plex",
                description = if (plexConnected) "Bibliothèques et contenus affichés, et leur ordre."
                else "Disponible une fois connecté à Plex.",
                enabled = plexConnected,
                onClick = onPlexRows,
            )
            SettingsEntry(
                title = "Réglages de la télé",
                description = "Réseau, image, son, applis… (réglages Android).",
                onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } },
            )
        }
    }
}

/** Une entrée des réglages : barre d'accent à gauche, titre, description. Blanche quand elle a le focus. */
@Composable
private fun SettingsEntry(
    title: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(72.dp),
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
