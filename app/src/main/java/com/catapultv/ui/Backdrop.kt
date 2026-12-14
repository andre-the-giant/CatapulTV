package com.catapultv.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.catapultv.data.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val Base = Color(0xFF070709)

/** Image de fond (avec ses couleurs) de l'élément affiché. */
private data class BackdropLook(val image: ImageBitmap?, val top: Color, val bottom: Color)

/**
 * Le fond de l'accueil : un dégradé aux couleurs de l'image de l'élément sélectionné, et l'image
 * elle-même réduite aux 2/3, calée en haut à droite, fondue vers la gauche et vers le bas.
 * Couleurs et image changent en fondu enchaîné à chaque nouvel élément.
 */
@Composable
fun Backdrop(item: MediaItem?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var look by remember { mutableStateOf(BackdropLook(null, Color(0xFF15151C), Base)) }

    LaunchedEffect(item?.id) {
        if (item == null) return@LaunchedEffect
        delay(150) // défilement rapide : on ne charge que l'élément où l'on s'arrête
        val url = item.backdropUrl
        if (url == null) {
            look = BackdropLook(null, item.color.dim(0.7f), item.color.dim(0.3f))
            return@LaunchedEffect
        }
        // Image en mémoire logicielle (allowHardware false) pour pouvoir en lire les pixels.
        val request = ImageRequest.Builder(context).data(url).allowHardware(false).build()
        val bitmap = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
        if (bitmap == null) {
            look = look.copy(image = null)
            return@LaunchedEffect
        }
        val palette = withContext(Dispatchers.Default) { Palette.from(bitmap).maximumColorCount(16).generate() }
        val dominant = palette.getDominantColor(0xFF15151C.toInt())
        val vivid = Color(palette.getDarkVibrantColor(palette.getVibrantColor(dominant)))
        val muted = Color(palette.getDarkMutedColor(palette.getMutedColor(dominant)))
        // Assombries pour que le texte blanc reste lisible.
        look = BackdropLook(bitmap.asImageBitmap(), vivid.dim(0.8f), muted.dim(0.45f))
    }

    val top by animateColorAsState(look.top, tween(700), label = "top")
    val bottom by animateColorAsState(look.bottom, tween(700), label = "bottom")

    Box(
        modifier.fillMaxSize().background(
            // Du haut à droite (couleur vive de l'image) vers le bas à gauche (presque noir).
            Brush.linearGradient(
                listOf(top, bottom, Base),
                start = Offset(Float.POSITIVE_INFINITY, 0f),
                end = Offset(0f, Float.POSITIVE_INFINITY),
            )
        )
    ) {
        Crossfade(
            targetState = look.image,
            animationSpec = tween(600),
            modifier = Modifier.align(Alignment.TopEnd).fillMaxWidth(2f / 3f).aspectRatio(16f / 9f),
            label = "backdrop",
        ) { image ->
            if (image != null) {
                Image(
                    image, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            // Gauche : transparent au bord de l'image, opaque avant le milieu de l'écran.
                            drawRect(
                                Brush.horizontalGradient(
                                    0f to Color.Transparent, 0.1f to Color.Black.copy(alpha = 0.5f), 0.22f to Color.Black,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                            // Bas : fondu vers les rangées.
                            drawRect(
                                Brush.verticalGradient(
                                    0.62f to Color.Black, 0.85f to Color.Black.copy(alpha = 0.45f), 1f to Color.Transparent,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                )
            }
        }
    }
}

/** Assombrit une couleur (même teinte) : 1 = inchangée, 0 = noir. */
private fun Color.dim(factor: Float) = Color(red * factor, green * factor, blue * factor, 1f)
