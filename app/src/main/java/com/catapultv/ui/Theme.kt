package com.catapultv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

/**
 * Seul accent des menus (« Ciné ambiant ») : un bleu glacier discret, pour la valeur actuelle et les coches.
 * L'interface reste neutre (blanc à plusieurs opacités) : ce sont les images qui colorent.
 */
val Accent = Color(0xFFA9C8FF)
/** Bouton d'action principal (« Regarder ») : le rose du logo Your Web Squad. */
val ActionPink = Color(0xFFFF0060)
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
