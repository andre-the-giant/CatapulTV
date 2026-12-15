package com.catapultv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.catapultv.data.DeviceLogin

/** Connexion d'un compte : grand code à saisir sur [DeviceLogin.url] ; [hint] sous le code. Retour annule. */
@Composable
fun DeviceLoginScreen(title: String, login: DeviceLogin, hint: String, onCancel: () -> Unit) {
    BackHandler(onBack = onCancel)
    Box(Modifier.fillMaxSize().menuBackground(), contentAlignment = Alignment.Center) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.width(640.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(title, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Spacer(Modifier.height(28.dp))
            if (login.code != null) {
                Text(
                    "Sur un téléphone ou un ordinateur, va sur",
                    fontSize = 18.sp, color = TextSecondary, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(login.url.removePrefix("https://").removePrefix("www."), fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = Accent)
                Spacer(Modifier.height(18.dp))
                Text("et saisis ce code :", fontSize = 18.sp, color = TextSecondary)
                Spacer(Modifier.height(14.dp))
                Text(
                    login.code, fontSize = 56.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    fontFamily = FontFamily.Monospace, letterSpacing = 6.sp,
                    modifier = Modifier.background(Panel).padding(horizontal = 28.dp, vertical = 10.dp),
                )
                Spacer(Modifier.height(24.dp))
                Text(
                    hint,
                    fontSize = 14.sp, color = TextSecondary, textAlign = TextAlign.Center,
                )
            } else {
                Text(login.message, fontSize = 18.sp, color = TextSecondary, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(28.dp))
            Text("Retour pour annuler", fontSize = 13.sp, color = TextSecondary.copy(alpha = 0.6f))
        }
        // Code QR : le téléphone ouvre directement la page (Plex : connexion sans saisir de code).
        if (login.code != null && login.qrUrl != null) {
            Spacer(Modifier.width(56.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                QrCode(login.qrUrl, 220.dp)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Ou scanne ce code\navec ton téléphone",
                    fontSize = 16.sp, color = TextSecondary, textAlign = TextAlign.Center,
                )
            }
        }
      }
    }
}

/** Explications sous le code de connexion YouTube. */
const val YouTubeLoginHint = "Choisis ton compte, puis accepte l'accès en lecture seule. Google prévient que l'appli " +
    "n'est pas validée (« Google hasn't verified this app ») : c'est normal pour une appli perso. " +
    "Advanced (Paramètres avancés) > Go to CatapulTV (Accéder à CatapulTV)."

/** Pareil, quand l'accès à Drive est demandé aussi : Google laisse cocher chaque accès séparément. */
const val DriveLoginHint = "Choisis ton compte, puis coche les deux accès : YouTube en lecture seule, et Google Drive " +
    "(seulement les fichiers créés par CatapulTV). Google prévient que l'appli n'est pas validée : " +
    "Advanced (Paramètres avancés) > Go to CatapulTV (Accéder à CatapulTV)."

/** Explications sous le code de connexion Plex. */
const val PlexLoginHint = "Connecte-toi à ton compte Plex sur le téléphone ou l'ordinateur, puis saisis le code. " +
    "S'il expire, un nouveau s'affiche."
