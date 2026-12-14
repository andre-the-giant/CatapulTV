package com.catapultv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.catapultv.data.RowsEditorState
import com.catapultv.data.plex.PlexContent
import com.catapultv.data.plex.PlexRowSpec
import kotlinx.coroutines.launch

private val NameColumn = 210.dp
private val ChoiceColumn = 104.dp
private val Divider = Color(0x1FFFFFFF)
private val Panel = Color(0xFF16161D)

/**
 * « Mes rangées » : à gauche une grille bibliothèques × contenus (cases à cocher),
 * à droite les rangées de l'accueil dans l'ordre (OK prend une rangée, haut/bas la déplace, OK la pose).
 */
@Composable
fun RowsEditorScreen(state: RowsEditorState) {
    val firstFocus = remember { FocusRequester() }
    val rowFocus = remember { mutableMapOf<String, FocusRequester>() }
    var movingId by remember { mutableStateOf<String?>(null) }
    val orderList = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        repeat(60) {
            withFrameNanos { }
            if (runCatching { firstFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF0C0C10))
            .padding(horizontal = Safe.horizontal, vertical = Safe.vertical + 8.dp)
    ) {
        Text("Rangées de l'accueil", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(
            "Coche ce que tu veux voir. À droite, OK sur une rangée pour la déplacer avec ▲ ▼, puis OK pour la poser.",
            fontSize = 14.sp, color = TextSecondary,
        )
        Spacer(Modifier.height(20.dp))

        Row(Modifier.weight(1f).fillMaxWidth()) {
            // --- Grille des bibliothèques disponibles ---
            Column(Modifier.width(NameColumn + ChoiceColumn * 3).fillMaxHeight()) {
                Row(Modifier.padding(bottom = 6.dp)) {
                    Spacer(Modifier.width(NameColumn))
                    PlexContent.entries.forEach {
                        Text(
                            it.label.replaceFirstChar { c -> c.uppercase() }, fontSize = 13.sp, color = TextSecondary,
                            textAlign = TextAlign.Center, modifier = Modifier.width(ChoiceColumn),
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                    var first = true
                    state.catalog.forEach { libs ->
                        item(key = "server-${libs.server.id}") {
                            Row(Modifier.padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
                                Text(libs.server.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Accent)
                                Text(
                                    if (libs.server.owned) "   mon serveur" else "   partagé",
                                    fontSize = 13.sp, color = TextSecondary,
                                )
                            }
                        }
                        val note = when {
                            libs.error != null -> "Injoignable pour l'instant"
                            libs.sections.isEmpty() -> "Aucune bibliothèque de films ou de séries"
                            else -> null
                        }
                        if (note != null) item(key = "note-${libs.server.id}") {
                            Text(note, fontSize = 14.sp, color = TextSecondary, modifier = Modifier.padding(vertical = 6.dp))
                        }
                        libs.sections.forEach { section ->
                            val isFirst = first
                            first = false
                            item(key = "section-${libs.server.id}-${section.key}") {
                                Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        section.title, fontSize = 16.sp, color = Color.White, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis, modifier = Modifier.width(NameColumn).padding(end = 12.dp),
                                    )
                                    PlexContent.entries.forEachIndexed { i, content ->
                                        val spec = PlexRowSpec(libs.server.id, libs.server.name, section.key, section.title, section.type, content)
                                        Box(Modifier.width(ChoiceColumn), contentAlignment = Alignment.Center) {
                                            CheckCell(
                                                checked = state.isSelected(spec),
                                                onClick = { state.toggle(spec) },
                                                modifier = if (isFirst && i == 0) Modifier.focusRequester(firstFocus) else Modifier,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.width(28.dp))
            Box(Modifier.width(1.dp).fillMaxHeight().background(Divider))
            Spacer(Modifier.width(28.dp))

            // --- Rangées de l'accueil, dans l'ordre ---
            Column(
                Modifier.weight(1f).fillMaxHeight()
                    // Déplacement géré ici (au-dessus de la rangée qui a le focus) : plus fiable que sur le bouton.
                    .onPreviewKeyEvent { ev ->
                        val id = movingId ?: return@onPreviewKeyEvent false
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (ev.key) {
                            Key.DirectionUp, Key.DirectionDown -> {
                                val from = state.selected.indexOfFirst { it.id == id }
                                val to = state.move(from, if (ev.key == Key.DirectionUp) -1 else 1)
                                scope.launch {
                                    orderList.animateScrollToItem((to - 3).coerceAtLeast(0))
                                    withFrameNanos { }
                                    runCatching { rowFocus[id]?.requestFocus() }
                                }
                                true
                            }
                            Key.DirectionLeft, Key.DirectionRight -> true
                            Key.Back -> { movingId = null; true }
                            else -> false
                        }
                    }
            ) {
                Text(
                    "Accueil  ·  ${state.selected.size} rangée${if (state.selected.size > 1) "s" else ""}",
                    fontSize = 13.sp, color = TextSecondary, modifier = Modifier.padding(bottom = 6.dp),
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))
                Spacer(Modifier.height(8.dp))
                if (state.selected.isEmpty()) {
                    Text(
                        "Aucune rangée pour l'instant.\nCoche des cases à gauche.",
                        fontSize = 15.sp, color = TextSecondary, modifier = Modifier.padding(top = 12.dp),
                    )
                }
                LazyColumn(state = orderList, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    itemsIndexed(state.selected, key = { _, spec -> spec.id }) { index, spec ->
                        OrderRow(
                            position = index + 1,
                            spec = spec,
                            moving = movingId == spec.id,
                            onClick = { movingId = if (movingId == spec.id) null else spec.id },
                            modifier = Modifier.focusRequester(rowFocus.getOrPut(spec.id) { FocusRequester() }),
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                DoneButton(enabled = state.selected.isNotEmpty(), onClick = { movingId = null; state.finish() })
            }
        }
    }
}

/** Case à cocher carrée ; contour blanc quand elle a le focus. */
@Composable
private fun CheckCell(checked: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(40.dp),
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent, focusedContainerColor = Color(0x33FFFFFF),
            pressedContainerColor = Color(0x33FFFFFF),
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, Color.White), shape = RectangleShape),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(20.dp)
                    .background(if (checked) Accent else Color.Transparent)
                    .border(2.dp, if (checked) Accent else Color(0x80FFFFFF)),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) Text("✓", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.Black)
            }
        }
    }
}

/** Une rangée de la liste ordonnée : numéro, bibliothèque, puis contenu · serveur. Ambre pendant le déplacement. */
@Composable
private fun OrderRow(position: Int, spec: PlexRowSpec, moving: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(54.dp),
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (moving) Accent else Panel,
            contentColor = if (moving) Color.Black else Color.White,
            focusedContainerColor = if (moving) Accent else Color.White,
            focusedContentColor = Color.Black,
            pressedContainerColor = Accent,
            pressedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$position", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp))
            Column(Modifier.weight(1f)) {
                Text(spec.sectionTitle, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${spec.content.label.replaceFirstChar { it.uppercase() }} · ${spec.serverName}",
                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = if (moving) Modifier else Modifier.alpha(0.7f),
                )
            }
            if (moving) Text("▲▼", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DoneButton(enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Accent, contentColor = Color.Black,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
            pressedContainerColor = Color.White, pressedContentColor = Color.Black,
            disabledContainerColor = Panel, disabledContentColor = TextSecondary,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Terminer", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
