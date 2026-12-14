package com.catapultv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.catapultv.data.FakeData
import com.catapultv.data.MediaItem
import com.catapultv.data.RowState
import kotlinx.coroutines.flow.first

/** Hauteur de la zone des rangées : une rangée complète + le haut de la suivante. */
private val RowsAreaHeight = 270.dp

/** La colonne des rangées ne défile jamais toute seule vers l'élément sélectionné : c'est nous qui la calons. */
private val NoAutoScroll = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f
}

/**
 * L'accueil façon Plex : fond plein écran de l'élément sélectionné, vitrine en haut,
 * rangées en bas (une par source), barre du haut qui s'estompe quand on descend.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen() {
    val rowStates = remember { FakeData.rows.map(::RowState) }
    var focusedItem by remember { mutableStateOf<MediaItem?>(null) }
    var focusedRow by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val firstFocus = remember { FocusRequester() }
    val horizontalSpec = LocalBringIntoViewSpec.current

    // Focus initial sur la première affiche, dès que la première page est arrivée.
    LaunchedEffect(Unit) {
        snapshotFlow { rowStates.first().items.isNotEmpty() }.first { it }
        focusedItem = rowStates.first().items.first()
        runCatching { firstFocus.requestFocus() }
    }
    // La rangée sélectionnée reste toujours calée en haut de la zone.
    LaunchedEffect(focusedRow) { listState.animateScrollToItem(focusedRow) }

    val topBarAlpha by animateFloatAsState(if (focusedRow == 0) 1f else 0f, tween(300), label = "topbar")

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // 1. Fond plein écran (factice : un dégradé de la couleur de l'élément).
        Crossfade(targetState = focusedItem, animationSpec = tween(400), label = "backdrop") { item ->
            val c = item?.color ?: Color(0xFF15151C)
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(c, c.copy(alpha = 0.35f)))))
        }
        // 2. Assombrissement à gauche et en bas pour que le texte reste lisible.
        Box(Modifier.fillMaxSize().background(
            Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.85f), 0.65f to Color.Transparent)
        ))
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f))
        ))

        // 3. Contenu.
        Column(Modifier.fillMaxSize().padding(top = Safe.vertical)) {
            TopBar(Modifier.padding(horizontal = Safe.horizontal).alpha(topBarAlpha))
            Hero(
                item = focusedItem,
                modifier = Modifier.padding(horizontal = Safe.horizontal).padding(top = 12.dp).weight(1f),
            )
            CompositionLocalProvider(LocalBringIntoViewSpec provides NoAutoScroll) {
                LazyColumn(
                    state = listState,
                    userScrollEnabled = false,
                    // Marge en bas pour que même la dernière rangée puisse se caler en haut.
                    contentPadding = PaddingValues(bottom = RowsAreaHeight - 200.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(RowsAreaHeight)
                        // Les rangées coupées en bas s'effacent en dégradé.
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                Brush.verticalGradient(0.72f to Color.Black, 1f to Color.Transparent),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                ) {
                    itemsIndexed(rowStates) { index, state ->
                        MediaRow(
                            state = state,
                            horizontalSpec = horizontalSpec,
                            onItemFocused = { focusedItem = it },
                            onRowFocused = { focusedRow = index },
                            firstItemFocusRequester = if (index == 0) firstFocus else null,
                        )
                    }
                }
            }
        }
    }
}
