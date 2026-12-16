package com.catapultv.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.ExperimentalFoundationApi
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.catapultv.data.WatchState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.graphics.RectangleShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import coil3.compose.AsyncImage
import com.catapultv.data.AppArt
import com.catapultv.data.AppArtCache
import com.catapultv.data.MediaItem
import androidx.compose.foundation.layout.wrapContentWidth
import com.catapultv.data.RowKind
import com.catapultv.data.RowState
import kotlinx.coroutines.launch

private val PosterWidth = 110.dp
private val PosterHeight = 165.dp
private val LogoHeight = PosterHeight / 2
internal val WideHeight = 118.dp // miniatures de vidéos (16:9)
internal val WideWidth = WideHeight * 16 / 9
private val AppIconSize = 64.dp // rangée « Applis » : petites icônes carrées, bien distinctes des affiches
private val CardShape = RectangleShape

/** Une rangée : tuile logo de l'appli (avec les infos de la rangée dessous), puis les affiches (chargées par pages). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaRow(
    state: RowState,
    horizontalSpec: BringIntoViewSpec,
    onItemFocused: (item: MediaItem, index: Int) -> Unit,
    onRowFocused: () -> Unit,
    modifier: Modifier = Modifier,
    firstItemFocusRequester: FocusRequester? = null,
    rowList: LazyListState = rememberLazyListState(), // défilement horizontal, commandé par l'accueil quand on remonte
    logoFocusRequester: FocusRequester? = null, // le logo de l'appli : seul élément sélectionnable pendant le chargement
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backdrop = LocalBackdrop.current
    var rowOrigin by remember { mutableStateOf(Offset.Zero) }
    var focusedIndex by remember { mutableIntStateOf(-1) } // -1 : le logo
    val row = state.row
    val fade = with(LocalDensity.current) { Safe.horizontal.toPx() }

    LaunchedEffect(state) { if (state.items.isEmpty()) state.loadMore() }

    Column(modifier) {
        // Défilement horizontal : comportement TV par défaut (la rangée verticale, elle, ne bouge pas seule).
        CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalSpec) {
            LazyRow(
                state = rowList,
                contentPadding = PaddingValues(start = Safe.horizontal, end = Safe.horizontal, top = 10.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top, // logo aligné sur le haut des affiches, infos de la rangée dessous
                modifier = Modifier
                    .fillMaxWidth() // bords fondus aux bords de l'écran, même avec peu d'éléments
                    // Retour : revient à la première affiche de la rangée (si on n'y est pas déjà).
                    .onPreviewKeyEvent { ev ->
                        if (ev.key != Key.Back || focusedIndex <= 0 || firstItemFocusRequester == null)
                            return@onPreviewKeyEvent false
                        if (ev.type == KeyEventType.KeyUp) scope.launch {
                            rowList.scrollToItem(0)
                            repeat(30) {
                                withFrameNanos { }
                                if (runCatching { firstItemFocusRequester.requestFocus() }.getOrDefault(false)) return@launch
                            }
                        }
                        true
                    }
                    // Bords gauche et droit en dégradé, sans calque : on y redessine le fond qui est derrière.
                    .onGloballyPositioned { rowOrigin = it.positionInRoot() }
                    .drawWithContent {
                        drawContent()
                        backdrop?.let { drawBackdropEdges(it, rowOrigin, fade) }
                    },
            ) {
                if (row.kind == RowKind.MEDIA) item(key = "logo") {
                    AppLogoTile(
                        packageName = row.appPackage,
                        appName = row.appName,
                        caption = row.title.split(" · "),
                        onClick = { launchApp(context, row.appPackage) },
                        onFocused = { focusedIndex = -1; onRowFocused() },
                        focusRequester = logoFocusRequester,
                    )
                }
                // Squelette pendant le chargement : cartes de la taille exacte des vraies, pour que la rangée
                // ne change pas de hauteur quand les éléments arrivent (sinon la rangée sélectionnée se décale).
                // (Pas pour la rangée « Applis » : elle se charge instantanément.)
                if (state.isLoading && row.kind != RowKind.APPS) items(SKELETON_COUNT, key = { "skeleton-$it" }) {
                    SkeletonCard(row.kind, row.wide)
                }
                itemsIndexed(state.items, key = { _, it -> it.id }) { index, item ->
                    val onFocused = {
                        focusedIndex = index
                        onRowFocused()
                        onItemFocused(item, index)
                        if (state.needsMore(index)) scope.launch { state.loadMore() }
                    }
                    val focusModifier = if (index == 0 && firstItemFocusRequester != null)
                        Modifier.focusRequester(firstItemFocusRequester) else Modifier
                    val appPackage = item.appPackage
                    if (appPackage != null) {
                        AppTile(item, onClick = { launchApp(context, appPackage) }, onFocused = onFocused, modifier = focusModifier)
                    } else {
                        PosterCard(item, row.wide, onClick = { openItem(context, item, row.appPackage) }, onFocused = onFocused, modifier = focusModifier)
                    }
                }
                // Page suivante en route : deux cartes squelette au bout de la rangée.
                if (state.loading && state.items.isNotEmpty()) items(2, key = { "skeleton-more-$it" }) {
                    SkeletonCard(row.kind, row.wide)
                }
            }
        }
    }
}

private const val SKELETON_COUNT = 7

/**
 * Carte « squelette » (chargement) : rectangle gris à la taille d'une vraie carte, qui pulse doucement.
 * Non sélectionnable. Pulsation par l'opacité seule (ModulateAlpha : sans calque, presque gratuit).
 */
@Composable
internal fun SkeletonCard(kind: RowKind, wide: Boolean) {
    val pulse = rememberInfiniteTransition(label = "skeleton")
    val alpha by pulse.animateFloat(
        initialValue = 0.05f, targetValue = 0.13f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "skeleton-alpha",
    )
    val size = when {
        kind == RowKind.APPS -> Modifier.size(AppIconSize)
        kind == RowKind.HIGHLIGHTS -> Modifier.size(HighlightPosterWidth, HighlightHeight)
        wide -> Modifier.size(WideWidth, WideHeight)
        else -> Modifier.size(PosterWidth, PosterHeight)
    }
    Box(
        size.graphicsLayer {
            this.alpha = alpha / 0.13f
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }.background(Color.White.copy(alpha = 0.13f))
    )
}

@Composable
private fun PosterCard(item: MediaItem, wide: Boolean, onClick: () -> Unit, onFocused: () -> Unit, modifier: Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier
            .then(if (wide) Modifier.size(WideWidth, WideHeight) else Modifier.size(PosterWidth, PosterHeight))
            .onFocusChanged { if (it.isFocused) onFocused() },
        shape = CardDefaults.shape(CardShape),
        scale = CardDefaults.scale(focusedScale = 1.08f),
        border = CardDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = CardShape),
        ),
    ) {
        // Dégradé et titre en dessous ; l'affiche les recouvre une fois chargée.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(item.color, item.color.copy(alpha = 0.55f).compositeOverBlack()))
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                item.title, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(8.dp),
            )
            if (item.posterUrl != null) {
                AsyncImage(
                    model = item.posterUrl, contentDescription = item.title,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                )
            }
            item.watch?.let { WatchBadge(it) }
            item.badge?.let {
                Text(
                    it, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                        .background(Color(0xCC000000)).padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
    }
}

/**
 * Appli de la rangée « Applis » : petite icône carrée (un « dock »), sans nom (son logo est en grand dans la
 * vitrine). OK lance l'appli.
 */
@Composable
private fun AppTile(item: MediaItem, onClick: () -> Unit, onFocused: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val art = remember(item.appPackage) { item.appPackage?.let { AppArtCache.get(context, it) } }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Card(
            onClick = onClick,
            modifier = modifier
                .size(AppIconSize)
                .onFocusChanged { if (it.isFocused) onFocused() },
            shape = CardDefaults.shape(CardShape),
            scale = CardDefaults.scale(focusedScale = 1.12f),
            border = CardDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color.White), shape = CardShape),
            ),
            colors = CardDefaults.colors(containerColor = Color.Transparent),
        ) {
            if (art != null) {
                Image(art.icon, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                AppArtwork(item.appPackage ?: "", item.title)
            }
        }
    }
}

private val PlexYellow = Color(0xFFE5A00D)

/**
 * Indicateurs de visionnage aux proportions de l'appli Plex (affiche de 240 px) :
 * carré « vu » de 40 px collé au coin haut droit ; barre de progression de 8 px, à 7 px des bords.
 */
@Composable
private fun BoxScope.WatchBadge(watch: WatchState) {
    when {
        watch.progress > 0f -> Box(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 3.dp, vertical = 3.dp)
                .fillMaxWidth().height(4.dp).background(Color(0xB3000000)).padding(1.dp)
        ) {
            Box(Modifier.fillMaxWidth(watch.progress).fillMaxHeight().background(PlexYellow))
        }
        watch.watched -> Canvas(Modifier.align(Alignment.TopEnd).size(18.dp).background(Color(0xCC000000))) {
            val w = size.width
            drawPath(
                Path().apply { moveTo(w * 0.26f, w * 0.52f); lineTo(w * 0.43f, w * 0.69f); lineTo(w * 0.75f, w * 0.33f) },
                Color.White, style = Stroke(width = w * 0.11f),
            )
        }
    }
}

@Composable
private fun AppLogoTile(
    packageName: String,
    appName: String,
    caption: List<String>,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    focusRequester: FocusRequester? = null,
) {
    val context = LocalContext.current
    val banner = remember(packageName) { AppArtCache.get(context, packageName) }
    val width = LogoHeight * (banner?.ratio ?: (16f / 9f))
    Column(Modifier.width(width)) {
        LogoCard(banner, appName, width, onClick, onFocused, focusRequester)
        // Infos de la rangée sous le logo : bibliothèque, puis le reste (contenu, serveur) en plus petit.
        Spacer(Modifier.height(10.dp))
        caption.forEachIndexed { i, line ->
            Text(
                line,
                fontSize = if (i == 0) 12.sp else 10.sp,
                fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal,
                color = if (i == 0) TextSecondary else TextSecondary.copy(alpha = 0.6f),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LogoCard(
    banner: AppArt?,
    appName: String,
    width: Dp,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    focusRequester: FocusRequester?,
) {
    // Moitié de la hauteur des affiches, largeur selon les proportions du logo : pas de bandes autour.
    Card(
        onClick = onClick,
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .size(width, LogoHeight)
            .onFocusChanged { if (it.isFocused) onFocused() },
        shape = CardDefaults.shape(CardShape),
        scale = CardDefaults.scale(focusedScale = 1.1f),
        border = CardDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = CardShape),
        ),
        colors = CardDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (banner != null) {
                Image(banner.image, contentDescription = appName, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
            } else {
                Text(appName, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun Color.compositeOverBlack(): Color = Color(red * alpha, green * alpha, blue * alpha, 1f)

/** Ouvre la fiche de l'élément dans l'appli de la rangée ; à défaut, lance simplement l'appli. */
fun openItem(context: Context, item: MediaItem, packageName: String) {
    val uri = item.openUri ?: return launchApp(context, packageName)
    Log.i("CatapulTV", "Ouverture : $uri")
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
        .setPackage(packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Log.w("CatapulTV", "Lien refusé, lancement simple de $packageName", e)
        launchApp(context, packageName)
    }
}

fun launchApp(context: Context, packageName: String) {
    val pm = context.packageManager
    val intent = pm.getLeanbackLaunchIntentForPackage(packageName) ?: pm.getLaunchIntentForPackage(packageName)
    intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(context::startActivity)
}
