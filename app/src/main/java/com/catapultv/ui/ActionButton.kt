package com.catapultv.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

// --- Boutons de CatapulTV : un seul style partout ---
// Au repos : verre sombre, filet rose au bord gauche. Sélectionné : le rose balaie le bouton de gauche à droite,
// avec un reflet clair en haut. Angles droits. Le balayage n'est qu'un rectangle redessiné (pas de calque).

/** Rose du logo Your Web Squad : filets, cases cochées, étoiles, repères. */
val ActionPink = Color(0xFFFF0060)

/** Remplissage des boutons : le même rose, un peu plus profond pour que le texte blanc ressorte (contraste de 4,5). */
private val PinkFill = Brush.verticalGradient(listOf(Color(0xFFF0005A), Color(0xFFC8004B)))

/**
 * Surface sélectionnable au style des boutons (boutons, entrées de menu, cases). [content] reçoit « est sélectionné ».
 * [mark] : filet rose au repos. [held] : élément pris (on le déplace), contour blanc. [glow] : lueur rose autour.
 * [bare] : rien autour du contenu au repos (cases à cocher). [fillWidth] : faux pour un bouton à la largeur de son texte.
 */
@Composable
fun ActionSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    mark: Boolean = false,
    held: Boolean = false,
    glow: Boolean = false,
    bare: Boolean = false,
    fillWidth: Boolean = true,
    focusedScale: Float = 1.03f,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    // Lu seulement au dessin : le balayage ne recompose rien.
    val sweep = animateFloatAsState(
        if (focused) 1f else 0f, tween(if (focused) 220 else 150, easing = FastOutSlowInEasing), label = "sweep",
    )
    Surface(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        interactionSource = interaction,
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (bare) Color.Transparent else Glass, contentColor = MenuText,
            focusedContainerColor = Glass, focusedContentColor = Color.White,
            pressedContainerColor = Glass, pressedContentColor = Color.White,
            disabledContainerColor = Color.White.copy(alpha = 0.03f), disabledContentColor = MenuTextFaint,
        ),
        border = if (held) ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(2.dp, Color.White), shape = RectangleShape),
            focusedBorder = Border(BorderStroke(2.dp, Color.White), shape = RectangleShape),
        ) else ClickableSurfaceDefaults.border(border = if (bare) Border.None else Border(BorderStroke(1.dp, Hairline), shape = RectangleShape)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = focusedScale, pressedScale = 0.98f),
        glow = if (glow) ClickableSurfaceDefaults.glow(focusedGlow = Glow(ActionPink.copy(alpha = 0.55f), 10.dp))
        else ClickableSurfaceDefaults.glow(),
    ) {
        Box(
            (if (fillWidth) Modifier.fillMaxSize() else Modifier.fillMaxHeight()).drawBehind {
                val bar = if (mark && enabled) 3.dp.toPx() else 0f
                val t = sweep.value
                val width = bar + (size.width - bar) * t
                if (width <= 0f) return@drawBehind
                if (t == 0f) drawRect(ActionPink, size = Size(width, size.height))
                else {
                    drawRect(PinkFill, size = Size(width, size.height))
                    drawRect(Color.White.copy(alpha = 0.35f * t), size = Size(width, 1.dp.toPx())) // reflet
                }
            },
            contentAlignment = Alignment.Center,
        ) { content(focused) }
    }
}

/** Le bouton de CatapulTV : [label], précédé d'une icône éventuelle. Pleine largeur avec [fillWidth]. */
@Composable
fun ActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fillWidth: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
) {
    ActionSurface(
        onClick = onClick,
        modifier = modifier.height(50.dp),
        enabled = enabled, mark = true, glow = true, fillWidth = fillWidth,
        focusedScale = if (fillWidth) 1.03f else 1.06f,
    ) {
        Row(
            Modifier.padding(horizontal = 28.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            icon?.invoke()
            Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}
