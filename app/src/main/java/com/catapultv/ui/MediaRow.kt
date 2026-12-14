package com.catapultv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.catapultv.data.MediaItem
import com.catapultv.data.RowState
import kotlinx.coroutines.launch

private val PosterWidth = 110.dp
private val PosterHeight = 165.dp
private val CardShape = RoundedCornerShape(8.dp)

/** Une rangée : titre, puis tuile logo de l'appli, puis les affiches (chargées par pages). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaRow(
    state: RowState,
    horizontalSpec: BringIntoViewSpec,
    onItemFocused: (MediaItem) -> Unit,
    onRowFocused: () -> Unit,
    modifier: Modifier = Modifier,
    firstItemFocusRequester: FocusRequester? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val row = state.row
    val fade = with(LocalDensity.current) { Safe.horizontal.toPx() }

    LaunchedEffect(state) { if (state.items.isEmpty()) state.loadMore() }

    Column(modifier) {
        Text(
            row.title + "  ·  " + row.appName,
            fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
            modifier = Modifier.padding(start = Safe.horizontal),
        )
        // Défilement horizontal : comportement TV par défaut (la rangée verticale, elle, ne bouge pas seule).
        CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalSpec) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Safe.horizontal, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    // Bords gauche et droit en dégradé au lieu d'une coupure nette.
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val edge = (fade / size.width).coerceIn(0f, 0.5f)
                        drawRect(
                            Brush.horizontalGradient(
                                0f to Color.Transparent, edge to Color.Black,
                                1f - edge to Color.Black, 1f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                item(key = "logo") {
                    AppLogoTile(
                        packageName = row.appPackage,
                        appName = row.appName,
                        onClick = { launchApp(context, row.appPackage) },
                        onFocused = onRowFocused,
                    )
                }
                itemsIndexed(state.items, key = { _, it -> it.id }) { index, item ->
                    PosterCard(
                        item = item,
                        onClick = { launchApp(context, row.appPackage) },
                        onFocused = {
                            onRowFocused()
                            onItemFocused(item)
                            if (state.needsMore(index)) scope.launch { state.loadMore() }
                        },
                        modifier = if (index == 0 && firstItemFocusRequester != null)
                            Modifier.focusRequester(firstItemFocusRequester) else Modifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun PosterCard(item: MediaItem, onClick: () -> Unit, onFocused: () -> Unit, modifier: Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier
            .size(PosterWidth, PosterHeight)
            .onFocusChanged { if (it.isFocused) onFocused() },
        shape = CardDefaults.shape(CardShape),
        scale = CardDefaults.scale(focusedScale = 1.1f),
        border = CardDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = CardShape),
        ),
    ) {
        // Affiche factice : un dégradé et le titre, en attendant les vraies images.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(item.color, item.color.copy(alpha = 0.55f).compositeOverBlack()))
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(item.title, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun AppLogoTile(packageName: String, appName: String, onClick: () -> Unit, onFocused: () -> Unit) {
    val context = LocalContext.current
    val banner = remember(packageName) { loadBanner(context, packageName) }
    Card(
        onClick = onClick,
        modifier = Modifier
            .size(PosterHeight * 16 / 9 * 0.75f, PosterHeight)
            .onFocusChanged { if (it.isFocused) onFocused() },
        shape = CardDefaults.shape(CardShape),
        scale = CardDefaults.scale(focusedScale = 1.08f),
        border = CardDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = CardShape),
        ),
        colors = CardDefaults.colors(containerColor = Color(0xFF1C1C24)),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (banner != null) {
                Image(banner, contentDescription = appName, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            } else {
                Text(appName, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun Color.compositeOverBlack(): Color = Color(red * alpha, green * alpha, blue * alpha, 1f)

private fun loadBanner(context: Context, packageName: String): ImageBitmap? = runCatching {
    val pm = context.packageManager
    val drawable = pm.getApplicationBanner(packageName) ?: pm.getApplicationIcon(packageName)
    drawable.toBitmap(320, 180).asImageBitmap()
}.getOrNull()

fun launchApp(context: Context, packageName: String) {
    val pm = context.packageManager
    val intent = pm.getLeanbackLaunchIntentForPackage(packageName) ?: pm.getLaunchIntentForPackage(packageName)
    intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(context::startActivity)
}
