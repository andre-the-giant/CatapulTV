package com.catapultv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.catapultv.data.AppArtCache
import com.catapultv.data.AppInfo
import com.catapultv.data.AppsEditorState

private val GridTileWidth = 160.dp
private val GridTileHeight = GridTileWidth * 9 / 16
private val GridSpacing = 12.dp
private const val GridColumns = 3

/**
 * « Applis de l'accueil » : à gauche toutes les applis installées (OK coche ou décoche),
 * à droite celles de la rangée « Applis », dans l'ordre. Retour enregistre et ferme.
 */
@Composable
fun AppsEditorScreen(state: AppsEditorState) {
    val firstFocus = remember { FocusRequester() }
    RequestInitialFocus(firstFocus)
    BackHandler { state.finish() }

    EditorFrame(
        title = "Applis de l'accueil",
        hint = "Coche les applis de la première rangée. À droite, OK sur une appli pour la déplacer avec ▲ ▼, puis OK pour la poser.",
        leftWidth = GridTileWidth * GridColumns + GridSpacing * (GridColumns - 1) + 18.dp,
        left = {
            Text(
                "${state.installed.size} applis installées", fontSize = 13.sp, color = TextSecondary,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))
            LazyVerticalGrid(
                columns = GridCells.Fixed(GridColumns),
                horizontalArrangement = Arrangement.spacedBy(GridSpacing),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                // Place pour l'agrandissement de la tuile qui a le focus.
                contentPadding = PaddingValues(start = 9.dp, end = 9.dp, top = 14.dp, bottom = 14.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(state.installed, key = { _, app -> app.packageName }) { index, app ->
                    AppChoice(
                        app = app,
                        checked = state.isSelected(app),
                        onClick = { state.toggle(app) },
                        modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                    )
                }
            }
        },
        right = {
            OrderColumn(
                state = state,
                countLabel = { n -> "Rangée « Applis »  ·  $n appli${if (n > 1) "s" else ""}" },
                emptyText = "Aucune appli : la rangée « Applis » sera masquée.\nCoche des applis à gauche.",
                title = { it.label },
                subtitle = { it.packageName },
                doneEnabled = true,
                onDone = state::finish,
            )
        },
    )
}

/** Une appli de la grille : sa tuile (atténuée si non cochée), coche en haut à droite, nom dessous. */
@Composable
private fun AppChoice(app: AppInfo, checked: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Column(Modifier.width(GridTileWidth)) {
        Surface(
            onClick = onClick,
            modifier = modifier.size(GridTileWidth, GridTileHeight),
            shape = ClickableSurfaceDefaults.shape(RectangleShape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Panel, focusedContainerColor = Panel, pressedContainerColor = Panel,
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, Hairline), shape = RectangleShape),
                focusedBorder = Border(BorderStroke(2.dp, FocusLine), shape = RectangleShape),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().alpha(if (checked) 1f else 0.45f)) {
                    AppArtwork(app.packageName, app.label)
                }
                if (checked) {
                    Box(
                        Modifier.align(Alignment.TopEnd).size(24.dp).background(ActionPink),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("✓", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0B1220))
                    }
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            app.label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (checked) Color.White else TextSecondary,
        )
    }
}

/**
 * Visuel d'une appli qui remplit sa tuile 16:9 : la bannière TV, sinon l'icône centrée sur la couleur de l'appli,
 * avec son nom dessous.
 */
@Composable
internal fun AppArtwork(packageName: String, label: String) {
    val context = LocalContext.current
    val art = remember(packageName) { AppArtCache.get(context, packageName) }
    if (art != null && art.isBanner) {
        Image(art.image, contentDescription = label, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        return
    }
    val background = art?.color?.let { Color(it.red * 0.45f, it.green * 0.45f, it.blue * 0.45f, 1f) } ?: Panel
    Column(
        Modifier.fillMaxSize().background(background).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (art != null) {
            Image(art.image, contentDescription = label, modifier = Modifier.weight(1f, fill = false).size(44.dp))
            Spacer(Modifier.height(4.dp))
        }
        Text(
            label, fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}
