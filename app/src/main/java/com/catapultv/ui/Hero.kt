package com.catapultv.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.catapultv.data.AppArtCache
import com.catapultv.data.MediaItem
import com.catapultv.data.Rating
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Taille maximale du titre (logo ou texte). */
private val TitleMaxWidth = 460.dp
private val TitleMaxHeight = 150.dp

/** Au moins ça au-dessus et au-dessous du titre ; s'il manque de place, il rapetisse. */
private val TitleMargin = 10.dp

/** Détails en colonne étroite : des lignes courtes (une soixantaine de lettres) se lisent mieux. */
internal val DetailsWidth = 340.dp
private const val SUMMARY_LINES = 3

/** Espace entre les détails et la rangée, dessous. */
private val DetailsGap = 10.dp

/** Espace entre la barre du haut et la vitrine. */
internal val HeroTopPadding = 20.dp

/** Highlights : le haut de l'affiche dépasse d'autant sur la vitrine ; le titre s'arrête là. */
private val HighlightsOverlap = 18.dp

/** Ombre légère : le texte reste lisible sur l'image. */
private val Readable = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.8f), Offset(0f, 1f), blurRadius = 4f))

/**
 * La vitrine, à gauche : les détails (infos, résumé, acteurs) juste au-dessus de la rangée, et le titre en grand (logo
 * du titre comme dans Plex, sinon le titre écrit), aligné dessus et centré en hauteur dans l'espace qui reste : jusqu'à
 * la barre du haut ([barVisible]), ou jusqu'au haut de l'écran quand elle est effacée.
 * [highlights] : la rangée des highlights est sélectionnée. Les détails sont alors dans la rangée ([HighlightsRow]), à
 * droite de l'affiche ; le titre s'aligne sur eux, et se centre entre la barre du haut et l'affiche.
 */
@Composable
fun Hero(item: MediaItem?, direction: Int, modifier: Modifier = Modifier, highlights: Boolean = false, barVisible: Boolean = true) {
    val density = LocalDensity.current
    val context = LocalContext.current
    // Le titre ne change qu'une fois son logo chargé : l'ancien part tout de suite, le nouveau entre
    // (glissé + fondu) avec son logo déjà prêt. Sans logo, ou s'il tarde plus de 2 s : le titre écrit.
    var title by remember { mutableStateOf<TitleContent?>(null) }
    var top by remember { mutableIntStateOf(0) } // haut de la vitrine à l'écran, en pixels
    LaunchedEffect(item?.id, highlights, barVisible) {
        title = null
        val current = item ?: return@LaunchedEffect
        // Appli avec un logo : rien ici (son logo est en grand à la place de l'image) ; sans logo, son nom.
        current.appPackage?.let { pkg ->
            if (withContext(Dispatchers.Default) { AppArtCache.hasLogo(context, pkg) }) return@LaunchedEffect
        }
        val logo = current.logoUrl?.let { url ->
            withTimeoutOrNull(2_000) {
                val result = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url).build())
                (result as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()
            }
        }
        title = TitleContent(current, logo, highlights, barVisible)
    }
    Box(modifier.fillMaxWidth().onGloballyPositioned { top = it.positionInRoot().y.roundToInt() }) {
        // Titre : glisse depuis le côté où l'on va (droite → arrive de la droite) en apparaissant ;
        // l'ancien part un peu de l'autre côté en s'effaçant. Simple fondu quand on change de rangée.
        AnimatedContent(
            targetState = title,
            transitionSpec = { ParallaxLayer.TITLE.transition(direction, density) },
            modifier = Modifier.align(Alignment.TopStart),
            label = "title",
        ) { current ->
            if (current != null) TitlePlace(current, heroTop = { top })
        }

        // Description : même mouvement, au premier plan (elle part un peu après et va plus vite).
        AnimatedContent(
            targetState = item.takeUnless { highlights },
            transitionSpec = { ParallaxLayer.DETAILS.transition(direction, density) },
            contentAlignment = Alignment.BottomStart,
            modifier = Modifier.align(Alignment.BottomStart),
            label = "details",
        ) { current ->
            if (current != null && current.hasDetails) Box(Modifier.padding(bottom = DetailsGap).testTag("details")) {
                HeroDetails(current, SUMMARY_LINES)
            }
        }
    }
}

/** Appli : pas de détails, OK suffit. */
private val MediaItem.hasDetails: Boolean get() = appPackage == null

/** Ce que montre le titre : le logo (déjà chargé) ou, à défaut, le titre écrit ; et où il se place (voir [Hero]). */
private class TitleContent(val item: MediaItem, val logo: ImageBitmap?, val highlights: Boolean, val barVisible: Boolean)

/**
 * Place le titre au milieu de l'espace libre au-dessus des détails. Leur hauteur change d'un élément à l'autre : on
 * mesure ici une copie des détails de cet élément, jamais affichée, pour que le titre soit bien placé dès son entrée.
 * [heroTop] : haut de la vitrine à l'écran, en pixels.
 */
@Composable
private fun TitlePlace(title: TitleContent, heroTop: () -> Int) {
    val ownDetails = !title.highlights && title.item.hasDetails
    Layout(
        content = {
            Box(Modifier.testTag("title")) { HeroTitle(title) }
            if (ownDetails) HeroDetails(title.item, SUMMARY_LINES)
        },
        modifier = Modifier.padding(start = if (title.highlights) title.item.highlightDetailsStart else 0.dp),
    ) { measurables, constraints ->
        val height = constraints.maxHeight
        val from = if (title.barVisible) -HeroTopPadding.roundToPx() else -heroTop()
        val to = when {
            title.highlights -> height - HighlightsOverlap.roundToPx()
            ownDetails -> height - DetailsGap.roundToPx() - measurables[1].measure(Constraints()).height
            else -> height
        }
        val room = (to - from - 2 * TitleMargin.roundToPx()).coerceAtLeast(0)
        val placeable = measurables[0].measure(
            Constraints(maxWidth = TitleMaxWidth.roundToPx(), maxHeight = minOf(TitleMaxHeight.roundToPx(), room)),
        )
        layout(placeable.width, height) { placeable.place(0, (from + to - placeable.height) / 2) }
    }
}

@Composable
private fun HeroTitle(title: TitleContent) {
    val text = title.item.title
    if (title.logo != null) {
        Image(
            title.logo, contentDescription = text, contentScale = ContentScale.Fit,
            alignment = Alignment.CenterStart, modifier = Modifier.width(TitleMaxWidth).height(TitleMaxHeight),
        )
    } else {
        Text(
            // Titres longs (vidéos YouTube) : plus petits, pour tenir sur deux lignes.
            text, fontSize = if (text.length > 32) 32.sp else 48.sp,
            lineHeight = if (text.length > 32) 38.sp else 52.sp, fontWeight = FontWeight.Bold, color = Color.White,
            maxLines = 2, overflow = TextOverflow.Ellipsis, style = Readable, modifier = Modifier.width(TitleMaxWidth),
        )
    }
}

private val RatingColors = mapOf("IMDb" to Color(0xFFF5C518), "TMDB" to Color(0xFF01B4E4))

/** « IMDb 7,0   🍅 75 %   🍿 76 % » : source en gras (couleur de la marque pour IMDb et TMDB), puis la note. */
private fun ratingsText(ratings: List<Rating>) = buildAnnotatedString {
    ratings.forEachIndexed { i, r ->
        if (i > 0) append("    ")
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = RatingColors[r.source] ?: Color.Unspecified)) { append(r.source) }
        append(" "); append(r.value)
    }
}

/** Infos (année, durée, genres), notes, résumé sur [summaryLines] lignes, acteurs. Une ligne vide ne prend pas de place. */
@Composable
internal fun HeroDetails(item: MediaItem, summaryLines: Int) {
    Column(Modifier.widthIn(max = DetailsWidth), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (item.meta.isNotBlank()) DetailText(AnnotatedString(item.meta), 12.sp, TextSecondary)
        if (item.ratings.isNotEmpty()) DetailText(ratingsText(item.ratings), 12.sp, Color.White)
        if (item.summary.isNotBlank()) DetailText(AnnotatedString(item.summary), 13.sp, Color.White, lineHeight = 18.sp, maxLines = summaryLines)
        if (item.credits.isNotBlank()) DetailText(AnnotatedString(item.credits), 11.sp, TextSecondary)
    }
}

@Composable
private fun DetailText(
    text: AnnotatedString, fontSize: TextUnit, color: Color, lineHeight: TextUnit = TextUnit.Unspecified, maxLines: Int = 1,
) = Text(
    text, fontSize = fontSize, color = color, lineHeight = lineHeight, maxLines = maxLines,
    overflow = TextOverflow.Ellipsis, style = Readable,
)
