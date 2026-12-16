package com.catapultv.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Les plans de l'accueil, du fond vers l'avant. En changeant d'élément, tout arrive du côté où l'on va, en fondu ;
 * plus un plan est proche, plus il va loin et vite (parallaxe). Ils entrent l'un après l'autre, le fond d'abord,
 * et sortent dans l'ordre inverse, deux fois moins loin.
 */
internal enum class ParallaxLayer(
    val distance: Dp, val enterMs: Int, val enterDelayMs: Int, val exitMs: Int, val exitDelayMs: Int,
) {
    /** La photo de la vitrine (dessinée par [BackdropState]). */
    BACKDROP(40.dp, enterMs = 1_000, enterDelayMs = 0, exitMs = 450, exitDelayMs = 0),
    TITLE(90.dp, enterMs = 650, enterDelayMs = 80, exitMs = 280, exitDelayMs = 60),
    POSTER(140.dp, enterMs = 560, enterDelayMs = 140, exitMs = 260, exitDelayMs = 30),
    DETAILS(200.dp, enterMs = 500, enterDelayMs = 200, exitMs = 240, exitDelayMs = 0),
}

/** Part de la distance d'entrée parcourue en sortant. */
internal const val PARALLAX_EXIT = 0.5f

/** Entrée et sortie d'un plan. [direction] : +1 vers la droite, -1 vers la gauche, 0 (autre rangée) : simple fondu. */
internal fun ParallaxLayer.transition(direction: Int, density: Density): ContentTransform {
    // clip = false : ce qui glisse déborde du bloc.
    val size = SizeTransform(clip = false) { _, _ -> tween(enterMs, easing = FastOutSlowInEasing) }
    if (direction == 0) return ContentTransform(fadeIn(tween(300, enterDelayMs)), fadeOut(tween(200)), sizeTransform = size)
    val slide = with(density) { distance.roundToPx() }
    return ContentTransform(
        slideInHorizontally(tween(enterMs, enterDelayMs, FastOutSlowInEasing)) { direction * slide } +
            fadeIn(tween(enterMs, enterDelayMs)),
        slideOutHorizontally(tween(exitMs, exitDelayMs)) { (-direction * slide * PARALLAX_EXIT).toInt() } +
            fadeOut(tween(exitMs, exitDelayMs)),
        sizeTransform = size,
    )
}
