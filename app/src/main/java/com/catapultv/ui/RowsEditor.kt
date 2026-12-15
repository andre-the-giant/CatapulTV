package com.catapultv.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.catapultv.data.OrderedSelection
import com.catapultv.data.RowSpec
import com.catapultv.data.RowsEditorState
import com.catapultv.data.youtube.YouTubeContent
import com.catapultv.data.plex.PlexContent
import com.catapultv.data.plex.PlexRowSpec
import kotlinx.coroutines.launch

private val NameColumn = 210.dp
private val ChoiceColumn = 104.dp
internal val Divider = Hairline
internal val Panel = Glass

/**
 * « Rangées de l'accueil » : à gauche une grille bibliothèques Plex × contenus (cases à cocher), puis les rangées
 * YouTube, à droite les rangées de l'accueil dans l'ordre (OK prend une rangée, haut/bas la déplace, OK la pose).
 * ▶ sur une rangée de droite : son étoile, pour que ses nouveautés passent dans les highlights.
 * Retour enregistre et ferme (s'il y a au moins une rangée).
 */
@Composable
fun RowsEditorScreen(state: RowsEditorState) {
    val firstFocus = remember { FocusRequester() }
    RequestInitialFocus(firstFocus)
    BackHandler { state.finish() }

    EditorFrame(
        title = "Rangées de l'accueil",
        hint = "Coche ce que tu veux voir. À droite, OK pour déplacer une rangée (▲ ▼, puis OK), étoile pour voir ses nouveautés dans les highlights.",
        leftWidth = NameColumn + ChoiceColumn * 3,
        left = {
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
                state.plexNote?.let { note ->
                    item(key = "plex-note") {
                        Row(Modifier.padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
                            Text("Plex", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MenuText)
                            Text("   $note", fontSize = 13.sp, color = TextSecondary)
                        }
                    }
                }
                state.plexCatalog.forEach { libs ->
                    item(key = "server-${libs.server.id}") {
                        Row(Modifier.padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
                            Text(libs.server.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MenuText)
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
                                    val spec = RowSpec.Plex(
                                        PlexRowSpec(libs.server.id, libs.server.name, section.key, section.title, section.type, content)
                                    )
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
                // --- YouTube : une case par rangée possible (abonnements, tendances, aimées, playlists) ---
                item(key = "youtube") {
                    Row(Modifier.padding(top = 22.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
                        Text("YouTube", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MenuText)
                        Text(
                            state.youtube.note?.let { "   $it" } ?: "", fontSize = 13.sp, color = TextSecondary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                state.youtube.options.forEach { spec ->
                    val isFirst = first
                    first = false
                    item(key = "yt-${spec.id}") {
                        Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                spec.name, fontSize = 16.sp, color = Color.White, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.width(NameColumn).padding(end = 12.dp),
                            )
                            Box(Modifier.width(ChoiceColumn), contentAlignment = Alignment.Center) {
                                CheckCell(
                                    checked = state.isSelected(spec),
                                    onClick = { state.toggle(spec) },
                                    modifier = if (isFirst) Modifier.focusRequester(firstFocus) else Modifier,
                                )
                            }
                            if (spec.content == YouTubeContent.PLAYLIST) {
                                Text("playlist", fontSize = 13.sp, color = TextSecondary)
                            }
                        }
                    }
                }
            }
        },
        right = {
            OrderColumn(
                state = state,
                countLabel = { n -> "Accueil (après les applis)  ·  $n rangée${if (n > 1) "s" else ""}" },
                emptyText = "Aucune rangée pour l'instant.\nCoche des cases à gauche.",
                title = { it.name },
                subtitle = { it.subtitle },
                doneEnabled = true,
                onDone = state::finish,
                trailing = { StarCell(it.starred, onClick = { state.toggleStar(it) }) },
            )
        },
    )
}

/** Donne le focus à [target] dès qu'il existe (composé et mesuré) : on réessaie à chaque image. */
@Composable
internal fun RequestInitialFocus(target: FocusRequester) {
    LaunchedEffect(target) {
        repeat(60) {
            withFrameNanos { }
            if (runCatching { target.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        }
    }
}

/**
 * Écran de réglage pendant le chargement de ses données (bibliothèques Plex, applis installées) : même cadre,
 * lignes grisées qui pulsent à gauche, carrés d'attente et [message] à droite. Affiché tout de suite après OK.
 */
@Composable
fun EditorLoadingScreen(title: String, message: String) {
    BackHandler {} // Quelques secondes : rien à annuler, et Retour ne doit pas quitter l'accueil guidé.
    val pulse = rememberInfiniteTransition(label = "editor-loading")
    val phase by pulse.animateFloat(
        initialValue = 0f, targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Restart), label = "editor-loading-phase",
    )
    EditorFrame(
        title = title,
        hint = message,
        leftWidth = NameColumn + ChoiceColumn * 3,
        left = {
            Spacer(Modifier.height(14.dp))
            listOf(0.45f, 0.8f, 0.7f, 0.85f, 0.45f, 0.75f, 0.6f, 0.8f).forEach { widthFraction ->
                Box(
                    Modifier.padding(vertical = 9.dp).fillMaxWidth(widthFraction).height(24.dp)
                        .graphicsLayer { alpha = 0.6f + 0.4f * kotlin.math.abs(1.5f - phase) / 1.5f }
                        .background(Glass)
                )
            }
        },
        right = {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Trois carrés qui s'allument tour à tour (angles droits, couleur d'accent).
                repeat(3) { i ->
                    Box(
                        Modifier.size(12.dp)
                            .graphicsLayer { alpha = if (phase.toInt() == i) 1f else 0.25f }
                            .background(Accent)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text("Chargement…", fontSize = 18.sp, color = MenuText)
            }
        },
    )
}

/** Cadre commun des écrans de réglage : titre, aide, colonne de choix à gauche, liste ordonnée à droite. */
@Composable
internal fun EditorFrame(
    title: String,
    hint: String,
    leftWidth: Dp,
    left: @Composable ColumnScope.() -> Unit,
    right: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().menuBackground()
            .padding(horizontal = Safe.horizontal, vertical = Safe.vertical + 8.dp)
    ) {
        Text(title, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(hint, fontSize = 14.sp, color = TextSecondary)
        Spacer(Modifier.height(20.dp))
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.width(leftWidth).fillMaxHeight(), content = left)
            Spacer(Modifier.width(28.dp))
            Box(Modifier.width(1.dp).fillMaxHeight().background(Divider))
            Spacer(Modifier.width(28.dp))
            Column(Modifier.weight(1f).fillMaxHeight(), content = right)
        }
    }
}

/**
 * Liste ordonnée d'une sélection : OK sur un élément le prend (contour d'accent), ▲ ▼ le déplacent, OK ou Retour le posent.
 * Bouton « Terminer » en bas. [trailing] : bouton à droite de chaque élément (étoile des rangées).
 */
@Composable
internal fun <T> ColumnScope.OrderColumn(
    state: OrderedSelection<T>,
    countLabel: (Int) -> String,
    emptyText: String,
    title: (T) -> String,
    subtitle: (T) -> String,
    doneEnabled: Boolean,
    onDone: () -> Unit,
    trailing: (@Composable (T) -> Unit)? = null,
) {
    val rowFocus = remember { mutableMapOf<String, FocusRequester>() }
    var movingId by remember { mutableStateOf<String?>(null) }
    val orderList = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column(
        Modifier.weight(1f).fillMaxWidth()
            // Déplacement géré ici (au-dessus de l'élément qui a le focus) : plus fiable que sur le bouton.
            .onPreviewKeyEvent { ev ->
                val id = movingId ?: return@onPreviewKeyEvent false
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.DirectionUp, Key.DirectionDown -> {
                        val from = state.selected.indexOfFirst { state.key(it) == id }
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
        Text(countLabel(state.selected.size), fontSize = 13.sp, color = TextSecondary, modifier = Modifier.padding(bottom = 6.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))
        Spacer(Modifier.height(8.dp))
        if (state.selected.isEmpty()) {
            Text(emptyText, fontSize = 15.sp, color = TextSecondary, modifier = Modifier.padding(top = 12.dp))
        }
        LazyColumn(state = orderList, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
            itemsIndexed(state.selected, key = { _, item -> state.key(item) }) { index, item ->
                val id = state.key(item)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OrderRow(
                        position = index + 1,
                        title = title(item),
                        subtitle = subtitle(item),
                        moving = movingId == id,
                        onClick = { movingId = if (movingId == id) null else id },
                        modifier = Modifier.weight(1f).focusRequester(rowFocus.getOrPut(id) { FocusRequester() }),
                    )
                    trailing?.invoke(item)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        DoneButton(enabled = doneEnabled, onClick = { movingId = null; onDone() })
    }
}

/** Case à cocher carrée ; contour blanc quand elle a le focus. */
@Composable
internal fun CheckCell(checked: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(40.dp),
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent, focusedContainerColor = GlassFocused, pressedContainerColor = GlassPressed,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(1.5.dp, FocusLine), shape = RectangleShape),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(20.dp)
                    .background(if (checked) Accent else Color.Transparent)
                    .border(1.5.dp, if (checked) Accent else MenuTextFaint),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) Text("✓", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0B1220))
            }
        }
    }
}

/** Étoile d'une rangée (même hauteur qu'elle) : pleine si ses nouveautés passent dans les highlights. */
@Composable
private fun StarCell(starred: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(54.dp),
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        colors = glassColors(),
        border = glassBorder(),
        scale = glassScale(),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            StarIcon(if (starred) Accent else MenuTextFaint, filled = starred)
        }
    }
}

/** Un élément de la liste ordonnée : numéro, titre, puis sous-titre. Contour d'accent pendant le déplacement. */
@Composable
private fun OrderRow(position: Int, title: String, subtitle: String, moving: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(54.dp),
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        colors = glassColors(),
        border = if (moving) ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.5.dp, Accent), shape = RectangleShape),
            focusedBorder = Border(BorderStroke(2.dp, Accent), shape = RectangleShape),
        ) else glassBorder(),
        scale = glassScale(),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$position", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = MenuTextFaint,
                modifier = Modifier.width(30.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = if (moving) Modifier else Modifier.alpha(0.7f),
                )
            }
            if (moving) Text("▲▼", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Accent)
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
        colors = glassColors(),
        border = glassBorder(),
        scale = glassScale(),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Terminer", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
