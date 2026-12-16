package com.catapultv.ui

import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.catapultv.data.MediaItem
import com.catapultv.data.RowKind
import com.catapultv.data.RowState
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay

/** Temps d'affichage d'un élément avant de passer au suivant. */
private const val SLIDE_MS = 8_000L

/** Hauteur des images (affiches 2:3 et miniatures 16:9) : la moitié de plus que les miniatures des autres rangées. */
internal val HighlightHeight = 176.dp
internal val HighlightPosterWidth = HighlightHeight * 2 / 3
private val HighlightWideWidth = HighlightHeight * 16 / 9

internal val HighlightTopPadding = 10.dp

/** Sous l'affiche : les repères, seuls au centre, juste au-dessus de la rangée suivante. */
private val DotsTopGap = 14.dp
private val DotSize = 6.dp
private val DotsBottomGap = 6.dp

internal val HighlightsRowHeight = HighlightTopPadding + HighlightHeight + DotsTopGap + DotSize + DotsBottomGap

/** Espace entre l'affiche et les détails. */
private val DetailsStartGap = 20.dp

/** Plus de place que dans les autres rangées : le résumé est plus long. */
private const val SUMMARY_LINES = 4

/**
 * Les highlights : un élément à la fois, son affiche, ses détails et le bouton « Regarder » ; son titre et son image
 * sont dans la vitrine et le fond, comme pour les autres rangées. La sélection reste sur le bouton : ◀ ▶ changent
 * d'élément, et sans rien toucher on passe au suivant toutes les [SLIDE_MS] (en boucle).
 * [onItemShown] : élément affiché, sa place, et le sens du déplacement (+1, -1, ou 0 en arrivant sur la rangée).
 */
@Composable
fun HighlightsRow(
    state: RowState,
    onItemShown: (item: MediaItem, index: Int, direction: Int) -> Unit,
    onRowFocused: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val items = state.items
    val density = LocalDensity.current
    var index by rememberSaveable { mutableIntStateOf(0) }
    var direction by remember { mutableIntStateOf(0) }
    var focused by remember { mutableStateOf(false) }

    Column(
        modifier.fillMaxWidth().height(HighlightsRowHeight).padding(horizontal = Safe.horizontal).padding(top = HighlightTopPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val item = items.getOrNull(index)
        if (item == null) {
            Box(Modifier.fillMaxWidth()) { SkeletonCard(RowKind.HIGHLIGHTS, wide = false) }
            return@Column
        }

        fun show(step: Int) {
            if (items.size < 2) return
            index = (index + step).mod(items.size)
            direction = step
            onItemShown(items[index], index, step)
        }

        // Diaporama : seulement quand la rangée est sélectionnée et CatapulTV à l'écran. ◀ ▶ relancent le décompte.
        LaunchedEffect(focused, index, items.size) {
            val activity = context as? ComponentActivity
            if (!focused || activity == null) return@LaunchedEffect
            activity.repeatOnLifecycle(Lifecycle.State.RESUMED) { delay(SLIDE_MS); show(1) }
        }
        // Affiches des voisins prêtes d'avance (logos et fonds : voir prefetchAround).
        LaunchedEffect(index) {
            listOf(index + 1, index - 1).mapNotNull { items[it.mod(items.size)].highlightImage }.forEach {
                SingletonImageLoader.get(context).enqueue(ImageRequest.Builder(context).data(it).build())
            }
        }

        // L'affiche à gauche, les détails contre elle (le titre, dans la vitrine, s'aligne dessus), le bouton à droite.
        Box(Modifier.fillMaxWidth().height(HighlightHeight)) {
            Box(Modifier.align(Alignment.BottomStart)) { HighlightPoster(item, direction) }
            AnimatedContent(
                targetState = item,
                contentKey = { it.id },
                transitionSpec = { ParallaxLayer.DETAILS.transition(direction, density) },
                contentAlignment = Alignment.BottomStart,
                modifier = Modifier.align(Alignment.BottomStart),
                label = "highlight-details",
            ) { current ->
                Box(Modifier.padding(start = current.highlightDetailsStart).testTag("highlight-details")) {
                    HeroDetails(current, SUMMARY_LINES)
                }
            }
            Box(Modifier.align(Alignment.BottomEnd)) {
                ActionButton(
                    "Regarder",
                    icon = { PlayIcon(Color.White) },
                    onClick = { openItem(context, item, item.origin?.appPackage.orEmpty()) },
                    modifier = Modifier
                        .focusRequester(focusRequester)
                        .onFocusChanged {
                            if (it.isFocused && !focused) { onRowFocused(); onItemShown(item, index, 0) }
                            focused = it.isFocused
                        }
                        .onPreviewKeyEvent { ev ->
                            val step = when (ev.key) {
                                Key.DirectionLeft -> -1
                                Key.DirectionRight -> 1
                                else -> return@onPreviewKeyEvent false
                            }
                            if (ev.type == KeyEventType.KeyDown) show(step)
                            true
                        },
                )
            }
        }
        Spacer(Modifier.height(DotsTopGap))
        // Un petit carré par élément, celui affiché en rose.
        Row(Modifier.testTag("highlight-dots"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(items.size) { i ->
                Box(Modifier.size(DotSize).background(if (i == index) ActionPink else Color.White.copy(alpha = 0.25f)))
            }
        }
    }
}

private val MediaItem.isWide: Boolean get() = origin?.wide == true
private val MediaItem.highlightWidth: Dp get() = if (isWide) HighlightWideWidth else HighlightPosterWidth

/** Où commencent les détails (et le titre, aligné dessus), depuis le bord gauche de la rangée. */
internal val MediaItem.highlightDetailsStart: Dp get() = highlightWidth + DetailsStartGap

/** L'affiche (Plex), ou la miniature en grande taille (YouTube ; la petite si la grande n'existe pas). */
private val MediaItem.highlightImage: String? get() = if (isWide) backdropUrl ?: posterUrl else posterUrl

/**
 * L'image de l'élément, un des plans de la parallaxe ([ParallaxLayer]) : elle arrive du côté où l'on va.
 * Ne pas lui imposer de largeur : l'affiche serait étirée. Entre une affiche et une miniature, la largeur
 * s'anime.
 */
@Composable
private fun HighlightPoster(item: MediaItem, direction: Int) {
    val density = LocalDensity.current
    AnimatedContent(
        targetState = item,
        contentKey = { it.id },
        transitionSpec = { ParallaxLayer.POSTER.transition(direction, density) },
        contentAlignment = Alignment.BottomStart,
        label = "highlight-poster",
    ) { current ->
        Box(Modifier.size(current.highlightWidth, HighlightHeight).testTag("highlight-poster").background(current.color)) {
            AsyncImage(
                model = current.highlightImage, contentDescription = current.title,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
