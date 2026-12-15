package com.catapultv.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.catapultv.data.AppArtCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import androidx.compose.foundation.Image
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.animation.animateColorAsState
import android.graphics.BlurMaskFilter
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.catapultv.data.MediaItem
import com.catapultv.data.Rating

/** Distance parcourue par le titre en glissant. */
private val TitleSlide = 90.dp

/** Taille maximale du titre (logo ou texte), en haut à gauche. */
private val TitleMaxWidth = 460.dp
private val TitleMaxHeight = 150.dp

/** Espace entre les détails et la rangée, dessous. */
private val DetailsGap = 10.dp

/** Espace entre la barre du haut et la vitrine. */
internal val HeroTopPadding = 20.dp

/** Highlights : le titre est centré entre la météo et l'affiche, dont les marges avec la vitrine diffèrent. */
private val CenteredTitleShift = (HighlightTopPadding - HeroTopPadding) / 2

/** Ombre légère : le texte reste lisible sur l'image. */
private val Readable = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.8f), Offset(0f, 1f), blurRadius = 4f))

/**
 * La vitrine : en haut à gauche le titre en grand (logo du titre comme dans Plex, sinon le titre écrit),
 * en bas à droite, juste au-dessus des affiches, les infos, le résumé et les acteurs.
 * [highlights] : la rangée des highlights est sélectionnée. Le titre est alors centré en hauteur entre la météo et
 * l'affiche, et les détails descendent à droite de l'affiche, alignés en bas avec elle.
 */
@Composable
fun Hero(item: MediaItem?, direction: Int, modifier: Modifier = Modifier, highlights: Boolean = false) {
    val slide = with(LocalDensity.current) { TitleSlide.roundToPx() }
    val context = LocalContext.current
    // Le titre ne change qu'une fois son logo chargé : l'ancien part tout de suite, le nouveau entre
    // (glissé + fondu) avec son logo déjà prêt. Sans logo, ou s'il tarde plus de 2 s : le titre écrit.
    var title by remember { mutableStateOf<TitleContent?>(null) }
    LaunchedEffect(item?.id, highlights) {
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
        title = TitleContent(current.id, current.title, logo, centered = highlights)
    }
    Box(modifier.fillMaxWidth()) {
        // Titre : glisse depuis le côté où l'on va (droite → arrive de la droite) en apparaissant ;
        // l'ancien part un peu de l'autre côté en s'effaçant. Simple fondu quand on change de rangée.
        AnimatedContent(
            targetState = title,
            transitionSpec = {
                if (direction == 0) {
                    fadeIn(tween(300)) togetherWith fadeOut(tween(200))
                } else {
                    (slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { direction * slide } +
                        fadeIn(tween(380))) togetherWith
                        (slideOutHorizontally(tween(260)) { -direction * slide / 2 } + fadeOut(tween(200)))
                } using SizeTransform(clip = false)
            },
            modifier = Modifier.align(Alignment.TopStart),
            label = "title",
        ) { current ->
            if (current != null) Box(
                Modifier.fillMaxHeight().offset(y = if (current.centered) CenteredTitleShift else 0.dp),
                contentAlignment = if (current.centered) Alignment.CenterStart else Alignment.TopStart,
            ) { HeroTitle(current) }
        }

        // Description : apparaît ensuite, une fois le titre et l'image arrivés.
        AnimatedContent(
            // La position va avec l'élément : en changeant de rangée, l'ancien texte s'efface sans bouger.
            targetState = item to if (highlights) HighlightBottom else -DetailsGap,
            transitionSpec = {
                // clip = false : le voile flou déborde du bloc, il ne doit pas être coupé pendant le fondu.
                fadeIn(tween(300, delayMillis = 280)) togetherWith fadeOut(tween(150)) using SizeTransform(clip = false)
            },
            modifier = Modifier.align(Alignment.BottomEnd).fillMaxWidth(0.42f),
            label = "details",
        ) { (current, drop) ->
            // Appli : pas de détails, OK suffit.
            if (current != null && current.appPackage == null) Box(Modifier.offset(y = drop)) { HeroDetails(current) }
        }
    }
}

/** Le titre en grand : le logo s'il existe ; le texte reste affiché pendant son chargement ou s'il échoue. */
/** Ce que montre le titre : le logo (déjà chargé) ou, à défaut, le titre écrit ; [centered] : centré en hauteur. */
private class TitleContent(val id: String, val text: String, val logo: ImageBitmap?, val centered: Boolean)

@Composable
private fun HeroTitle(title: TitleContent) {
    if (title.logo != null) {
        Image(
            title.logo, contentDescription = title.text, contentScale = ContentScale.Fit,
            alignment = if (title.centered) Alignment.CenterStart else Alignment.TopStart,
            modifier = Modifier.width(TitleMaxWidth).height(TitleMaxHeight),
        )
    } else {
        Text(
            // Titres longs (vidéos YouTube) : plus petits, pour tenir sur deux lignes.
            title.text, fontSize = if (title.text.length > 32) 32.sp else 48.sp,
            lineHeight = if (title.text.length > 32) 38.sp else 52.sp, fontWeight = FontWeight.Bold, color = Color.White,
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

/** Infos (année, durée, genres), notes, résumé sur deux lignes, acteurs ; chaque ligne sur un voile flou très léger. */
@Composable
private fun HeroDetails(item: MediaItem) {
    val tint by animateColorAsState(LocalBackdrop.current?.tint ?: Color.Black, tween(400), label = "veil")
    // Couleur du fond assombrie, pour que le texte blanc ressorte mieux.
    val veil = { Color(tint.red * VeilDim, tint.green * VeilDim, tint.blue * VeilDim, VeilAlpha) }
    Column {
        VeiledText(AnnotatedString(item.meta), veil, fontSize = 12.sp, color = TextSecondary)
        if (item.ratings.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            VeiledText(ratingsText(item.ratings), veil, fontSize = 12.sp, color = Color.White)
        }
        Spacer(Modifier.height(6.dp))
        VeiledText(AnnotatedString(item.summary), veil, fontSize = 13.sp, color = Color.White, lineHeight = 18.sp, maxLines = 2)
        Spacer(Modifier.height(4.dp))
        VeiledText(AnnotatedString(item.credits), veil, fontSize = 11.sp, color = TextSecondary)
    }
}

private const val VeilAlpha = 0.6f
private const val VeilDim = 0.6f

@Composable
private fun VeiledText(
    text: AnnotatedString, veil: () -> Color, fontSize: TextUnit, color: Color,
    lineHeight: TextUnit = TextUnit.Unspecified, maxLines: Int = 1,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text, fontSize = fontSize, color = color, lineHeight = lineHeight, maxLines = maxLines,
        overflow = TextOverflow.Ellipsis, style = Readable, onTextLayout = { layout = it },
        modifier = Modifier.textVeil({ layout }, veil),
    )
}

/**
 * Voile derrière le texte seulement : la forme des lignes écrites (largeur réelle de chaque ligne),
 * floutée pour qu'il n'y ait aucun bord net. Un seul tracé par texte (les lignes sont réunies,
 * pas de superposition plus sombre), sans calque hors écran.
 */
private fun Modifier.textVeil(layout: () -> TextLayoutResult?, veil: () -> Color) = drawWithCache {
    val shape = android.graphics.Path()
    val padX = 6.dp.toPx()
    val padY = 1.dp.toPx()
    layout()?.let { l ->
        for (i in 0 until l.lineCount) {
            val left = l.getLineLeft(i)
            val right = l.getLineRight(i)
            if (right - left < 1f) continue
            val line = android.graphics.Path()
            line.addRect(left - padX, l.getLineTop(i) - padY, right + padX, l.getLineBottom(i) + padY, android.graphics.Path.Direction.CW)
            shape.op(line, android.graphics.Path.Op.UNION)
        }
    }
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = BlurMaskFilter(12.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
    }
    onDrawBehind {
        paint.color = veil().toArgb()
        drawIntoCanvas { it.nativeCanvas.drawPath(shape, paint) }
    }
}
