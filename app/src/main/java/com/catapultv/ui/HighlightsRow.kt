package com.catapultv.ui

import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.catapultv.data.MediaItem
import com.catapultv.data.RowKind
import com.catapultv.data.RowState
import kotlinx.coroutines.delay

/** Temps d'affichage d'un élément avant de passer au suivant. */
private const val SLIDE_MS = 8_000L

/**
 * Hauteur des images (affiches 2:3 et miniatures 16:9) : assez basse pour que la rangée « Applis », dessous,
 * soit visible en entier dans la zone des rangées.
 */
internal val HighlightHeight = WideHeight
internal val HighlightPosterWidth = HighlightHeight * 2 / 3

/**
 * Les highlights : un élément à la fois, son affiche et le bouton « Regarder » ; son titre, sa description et son image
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
    var index by rememberSaveable { mutableIntStateOf(0) }
    var direction by remember { mutableIntStateOf(0) }
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier.fillMaxWidth().padding(start = Safe.horizontal, end = Safe.horizontal, top = 10.dp, bottom = 12.dp)
            .height(HighlightHeight),
        verticalAlignment = Alignment.Bottom,
    ) {
        val item = items.getOrNull(index) ?: run { SkeletonCard(RowKind.HIGHLIGHTS, wide = false); return@Row }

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

        HighlightPoster(item, direction)
        Spacer(Modifier.width(24.dp))
        Column {
            Text("Highlights", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextSecondary)
            Spacer(Modifier.height(10.dp))
            WatchButton(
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
            Spacer(Modifier.height(14.dp))
            // Un petit carré par élément, celui affiché en rose.
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(items.size) { i ->
                    Box(Modifier.size(6.dp).background(if (i == index) ActionPink else Color.White.copy(alpha = 0.25f)))
                }
            }
        }
    }
}

/** L'affiche (Plex), ou la miniature en grande taille (YouTube ; la petite si la grande n'existe pas). */
private val MediaItem.highlightImage: String? get() = if (origin?.wide == true) backdropUrl ?: posterUrl else posterUrl

/**
 * L'image de l'élément, avec la même transition que le titre de la vitrine : elle arrive du côté où l'on va.
 * Ne pas lui imposer de largeur : l'affiche serait étirée. Entre une affiche et une miniature, la largeur
 * s'anime et le bouton suit.
 */
@Composable
private fun HighlightPoster(item: MediaItem, direction: Int) {
    val slide = with(LocalDensity.current) { 40.dp.roundToPx() }
    AnimatedContent(
        targetState = item,
        contentKey = { it.id },
        transitionSpec = {
            (slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { direction * slide } + fadeIn(tween(380))) togetherWith
                (slideOutHorizontally(tween(260)) { -direction * slide / 2 } + fadeOut(tween(200))) using
                SizeTransform(clip = false) { _, _ -> tween(380, easing = FastOutSlowInEasing) }
        },
        contentAlignment = Alignment.BottomStart,
        label = "highlight-poster",
    ) { current ->
        val size = if (current.origin?.wide == true) Modifier.size(WideWidth, HighlightHeight) else Modifier.size(HighlightPosterWidth, HighlightHeight)
        Box(size.background(current.color)) {
            AsyncImage(
                model = current.highlightImage, contentDescription = current.title,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Rose plein quand il est sélectionné, sombre et translucide sinon (la sélection est dans la barre du haut). */
@Composable
private fun WatchButton(onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(46.dp),
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = ActionPink.copy(alpha = 0.4f), contentColor = Color.White,
            focusedContainerColor = ActionPink, focusedContentColor = Color.White,
            pressedContainerColor = ActionPink.copy(alpha = 0.8f), pressedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Row(
            Modifier.height(46.dp).padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PlayIcon(Color.White)
            Text("Regarder", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
