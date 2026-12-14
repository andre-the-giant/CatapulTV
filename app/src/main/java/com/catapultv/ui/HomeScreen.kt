package com.catapultv.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.catapultv.data.FakeData
import com.catapultv.data.MediaItem

/**
 * L'accueil façon Plex : fond plein écran de l'élément sélectionné, vitrine en haut,
 * rangées en bas (une par source), barre du haut qui s'estompe quand on descend.
 */
@Composable
fun HomeScreen() {
    val rows = FakeData.rows
    var focusedItem by remember { mutableStateOf<MediaItem?>(rows.first().items.first()) }
    var focusedRow by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    LaunchedEffect(focusedRow) { listState.animateScrollToItem(focusedRow) }

    val topBarAlpha by animateFloatAsState(if (focusedRow == 0) 1f else 0f, tween(300), label = "topbar")

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // 1. Fond plein écran (factice : un dégradé de la couleur de l'élément).
        Crossfade(targetState = focusedItem, animationSpec = tween(400), label = "backdrop") { item ->
            val c = item?.color ?: Color.DarkGray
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
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().height(270.dp),
                userScrollEnabled = false,
            ) {
                itemsIndexed(rows) { index, row ->
                    MediaRow(
                        row = row,
                        onItemFocused = { focusedItem = it },
                        onRowFocused = { focusedRow = index },
                        firstItemFocusRequester = if (index == 0) firstFocus else null,
                    )
                }
            }
        }
    }
}
