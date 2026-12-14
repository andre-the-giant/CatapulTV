package com.catapultv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

/** Couleur d'accent de la sélection. L'interface reste neutre : ce sont les images qui colorent. */
val Accent = Color(0xFFE5A00D)
val TextSecondary = Color(0xFFB8B8C0)

/** Marges de sécurité TV (~5 % : certaines télés rognent les bords). */
object Safe {
    val horizontal = androidx.compose.ui.unit.Dp(48f)
    val vertical = androidx.compose.ui.unit.Dp(24f)
}

@Composable
fun CatapulTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(primary = Accent, background = Color.Black, surface = Color(0xFF15151C)),
        content = content,
    )
}
