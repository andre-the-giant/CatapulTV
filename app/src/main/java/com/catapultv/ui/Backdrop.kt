package com.catapultv.ui

import com.catapultv.data.AppArtCache
import android.graphics.BitmapFactory
import com.catapultv.R
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.catapultv.data.MediaItem
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val Base = Color(0xFF070709)

/** Taille du fond préparé : celle de l'écran de la télé (1080p). */
private const val BAKED_W = 1920
private const val BAKED_H = 1080

/** Largeur de l'écran d'une télé, toujours 960 dp. */
private val ScreenWidth = 960.dp

/** Un fond prêt à afficher : dégradé, et image du film. */
private class Baked(val bg: Bitmap, val art: Bitmap?)

/**
 * Le fond affiché, en deux couches préparées d'avance :
 * - le fond plein écran (dégradé aux couleurs de l'image + bas assombri), qui change en fondu ;
 * - l'image du film (fondue à gauche et en bas), qui glisse depuis le côté où l'on va en apparaissant.
 * Les rangées s'en servent aussi pour leurs bords en dégradé.
 */
class BackdropState {
    // Fond plein écran (dégradé) : l'ancien reste dessous, le nouveau apparaît en fondu.
    private var previousBg by mutableStateOf<Bitmap?>(null)
    private var currentBg by mutableStateOf<Bitmap?>(null)
    private val bgIn = Animatable(1f)

    // Image du film qui part (dès qu'on change d'élément) et celle qui arrive (une fois prête).
    private var leavingArt by mutableStateOf<Bitmap?>(null)
    private var leavingFrom = 1f // opacité qu'elle avait au moment de partir
    private var leavingDir = 0
    private val artOut = Animatable(1f)
    private var currentArt by mutableStateOf<Bitmap?>(null)
    private var arrivingDir = 0
    private val artIn = Animatable(1f)

    var size by mutableStateOf(Size.Zero) // taille du fond à l'écran, en pixels
        internal set

    /** On quitte l'élément : son image glisse vers l'arrière et s'efface tout de suite, sans attendre la suivante. */
    internal suspend fun leave(direction: Int) {
        currentArt?.let { art ->
            leavingFrom = artIn.value
            leavingArt = art
            leavingDir = direction
            currentArt = null
            artOut.snapTo(0f)
        }
        // Rien de neuf à faire partir, mais une sortie interrompue (défilement rapide) : on la termine.
        if (leavingArt == null) return
        artOut.animateTo(1f, tween(ParallaxLayer.BACKDROP.exitMs))
        leavingArt = null
    }

    /**
     * Petites copies (÷4) en mémoire classique des fonds et images affichés, pour les bords des rangées :
     * la puce du Chromecast (sabrina) dessine en noir un bitmap HARDWARE lu par un dégradé (ComposeShader).
     */
    private val edgeCopies = java.util.WeakHashMap<Bitmap, Bitmap>()

    internal fun edgeCopy(bitmap: Bitmap): Bitmap = edgeCopies[bitmap] ?: bitmap

    internal suspend fun prepareEdges(vararg bitmaps: Bitmap?) {
        val missing = bitmaps.filterNotNull().filter { it !in edgeCopies }
        if (missing.isEmpty()) return
        val copies = withContext(Dispatchers.Default) {
            missing.map { b ->
                val soft = if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b
                b to Bitmap.createScaledBitmap(soft, b.width / 4, b.height / 4, true)
            }
        }
        copies.forEach { (b, small) -> edgeCopies[b] = small }
    }

    /** Le nouvel élément est prêt : son fond apparaît en fondu, son image glisse depuis le côté où l'on va. */
    internal suspend fun show(bg: Bitmap, art: Bitmap?, direction: Int) = coroutineScope {
        prepareEdges(bg, art)
        previousBg = currentBg
        currentBg = bg
        currentArt = art
        arrivingDir = direction
        bgIn.snapTo(0f)
        artIn.snapTo(0f)
        launch { artIn.animateTo(1f, tween(ParallaxLayer.BACKDROP.enterMs, easing = FastOutSlowInEasing)) }
        bgIn.animateTo(1f, tween(550))
        previousBg = null
    }

    /** Couches à dessiner, dans l'ordre, avec leur opacité et leur décalage horizontal (en pixels). */
    internal fun layers(): List<Layer> {
        val slide = size.width * (ParallaxLayer.BACKDROP.distance / ScreenWidth)
        val inP = artIn.value
        val outP = artOut.value
        return listOfNotNull(
            previousBg?.let { Layer(it, 1f, 0f, art = false) },
            currentBg?.let { Layer(it, bgIn.value, 0f, art = false) },
            leavingArt?.let { Layer(it, leavingFrom * (1f - outP), -leavingDir * slide * PARALLAX_EXIT * outP, art = true) },
            currentArt?.let { Layer(it, inP, arrivingDir * slide * (1f - inP), art = true) },
        ).filter { it.alpha > 0f }
    }

    internal class Layer(val bitmap: Bitmap, val alpha: Float, val dx: Float, val art: Boolean)

    /** Rectangle de la couche à l'écran : plein écran, ou les 2/3 en haut à droite pour l'image du film. */
    internal fun Layer.rect(): Rect =
        if (art) Rect(size.width / 3f + dx, 0f, size.width + dx, size.height * 2f / 3f)
        else Rect(0f, 0f, size.width, size.height)
}

val LocalBackdrop = staticCompositionLocalOf<BackdropState?> { null }

@Composable
fun rememberBackdropState() = remember { BackdropState() }

/**
 * Le fond de l'accueil : dégradé aux couleurs de l'image de l'élément sélectionné, et l'image elle-même
 * réduite aux 2/3, calée en haut à droite, fondue vers la gauche et vers le bas.
 * Tout est préparé une fois par élément (hors affichage) : à l'écran, il ne reste qu'une ou deux images à dessiner.
 * [next] : l'élément qui suivra sans doute (highlights). Son fond est préparé d'avance, pour entrer en même temps que
 * les autres plans : sans ça il arriverait après eux, et l'effet de parallaxe serait perdu. Un seul, pour la mémoire.
 */
@Composable
fun Backdrop(item: MediaItem?, state: BackdropState, direction: Int, modifier: Modifier = Modifier, next: MediaItem? = null) {
    val context = LocalContext.current
    val ahead = remember { arrayOfNulls<Pair<String, Baked>>(1) } // (id, fond) préparé d'avance

    LaunchedEffect(item?.id) {
        // L'ancienne image part tout de suite (UNDISPATCHED : avant que la nouvelle, peut-être déjà prête, n'arrive).
        launch(start = CoroutineStart.UNDISPATCHED) { state.leave(direction) }
        val ready = ahead[0]?.takeIf { it.first == item?.id }?.second
        ahead[0] = null
        if (item != null && ready == null) delay(150) // défilement rapide : on ne prépare que l'élément où l'on s'arrête
        val baked = ready ?: bake(context, item)
        MenuBackdrop.remember(baked.bg, baked.art)
        state.show(baked.bg, baked.art, direction)
        if (next == null || next.id == item?.id) return@LaunchedEffect
        val nextBaked = bake(context, next) // une fois les animations finies
        state.prepareEdges(nextBaked.bg, nextBaked.art)
        ahead[0] = next.id to nextBaked
    }

    Spacer(
        modifier
            .fillMaxSize()
            .onSizeChanged { state.size = it.toSize() }
            .drawBehind {
                with(state) {
                    layers().forEach { layer ->
                        val r = layer.rect()
                        drawImage(
                            layer.bitmap.asImageBitmap(),
                            dstOffset = IntOffset(r.left.toInt(), r.top.toInt()),
                            dstSize = IntSize(r.width.toInt(), r.height.toInt()),
                            alpha = layer.alpha,
                        )
                    }
                }
            }
    )
}

/** Prépare le fond de [item], hors affichage. */
private suspend fun bake(context: android.content.Context, item: MediaItem?): Baked {
    val source = item?.backdropUrl?.let {
        // Image en mémoire logicielle (allowHardware false) pour pouvoir en lire les pixels.
        val request = ImageRequest.Builder(context).data(it).allowHardware(false).build()
        (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
    }
    return withContext(Dispatchers.Default) {
        // Rien de sélectionné (démarrage) ou pas d'image (applis, messages, image introuvable) : la mire.
        if (source == null) {
            val color = item?.color ?: DefaultTint
            // Appli : son logo en grand, en blanc, à la place de la mire, sur le fond aux couleurs de sa marque.
            val app = item?.appPackage
            val art = if (app != null) AppArtCache.bigLogo(context, app)?.let { it.copy(Bitmap.Config.HARDWARE, false) ?: it }
            else fadeEdges(defaultArt(context))
            return@withContext Baked(bakeBackground(color.dim(0.7f), color.dim(0.3f)), art)
        }
        val palette = Palette.from(source).maximumColorCount(16).generate()
        val dominant = palette.getDominantColor(0xFF15151C.toInt())
        val vivid = Color(palette.getDarkVibrantColor(palette.getVibrantColor(dominant)))
        val muted = Color(palette.getDarkMutedColor(palette.getMutedColor(dominant)))
        // Assombries pour que le texte blanc reste lisible.
        Baked(bakeBackground(vivid.dim(0.8f), muted.dim(0.45f)), fadeEdges(source))
    }
}

/** Teinte du fond quand rien n'est sélectionné (démarrage). */
private val DefaultTint = Color(0xFF2A2A33)

/**
 * Image par défaut : la mire (PM5544), recadrée en 16:9 et déjà assombrie dans le fichier
 * (`drawable-nodpi/mire.webp`). Décodée une seule fois, en mémoire logicielle (fondu des bords).
 */
@Volatile private var mireBitmap: Bitmap? = null
private val mireLock = Any()

private fun defaultArt(context: android.content.Context): Bitmap = mireBitmap ?: synchronized(mireLock) {
    mireBitmap ?: BitmapFactory.decodeResource(
        context.resources, R.drawable.mire, BitmapFactory.Options().apply { inMutable = false },
    ).also { mireBitmap = it }
}

private val edgePaint = Paint(Paint.FILTER_BITMAP_FLAG)
private val edgeMatrix = Matrix()

/**
 * Bords en dégradé d'une rangée, sans calque : on redessine par-dessus ses bords le morceau de fond qui est
 * derrière (opaque tout au bord, transparent vers l'intérieur). [origin] : position de la rangée à l'écran.
 */
fun DrawScope.drawBackdropEdges(state: BackdropState, origin: Offset, fade: Float) {
    if (state.size == Size.Zero || fade <= 0f) return
    val w = size.width
    val h = size.height
    val opaque = 0xFF000000.toInt()
    drawIntoCanvas { canvas ->
        with(state) {
            layers().forEach { layer ->
                val r = layer.rect()
                val bitmap = state.edgeCopy(layer.bitmap) // petite copie, jamais HARDWARE (voir edgeCopies)
                edgeMatrix.setScale(r.width / bitmap.width, r.height / bitmap.height)
                edgeMatrix.postTranslate(r.left - origin.x, r.top - origin.y)
                // Hors de l'image du film : transparent (TileMode.DECAL), pour ne pas étirer ses bords.
                val mode = if (layer.art) Shader.TileMode.DECAL else Shader.TileMode.CLAMP
                val background = BitmapShader(bitmap, mode, mode).apply { setLocalMatrix(edgeMatrix) }
                edgePaint.alpha = (layer.alpha * 255).toInt()
                edgePaint.shader = ComposeShader(
                    background, LinearGradient(0f, 0f, fade, 0f, opaque, 0, Shader.TileMode.CLAMP), PorterDuff.Mode.DST_IN,
                )
                canvas.nativeCanvas.drawRect(0f, 0f, fade, h, edgePaint)
                edgePaint.shader = ComposeShader(
                    background, LinearGradient(w - fade, 0f, w, 0f, 0, opaque, Shader.TileMode.CLAMP), PorterDuff.Mode.DST_IN,
                )
                canvas.nativeCanvas.drawRect(w - fade, 0f, w, h, edgePaint)
            }
        }
    }
}

/**
 * Bas de l'écran en dégradé, sans calque : comme [drawBackdropEdges], on redessine le fond par-dessus les [fade] derniers
 * pixels, de transparent à opaque tout en bas. La zone où l'on dessine touche le bas de l'écran. L'image du film, en
 * haut, n'y descend pas : seul le dégradé de fond compte. [strength] : 0 = rien, 1 = fondu complet.
 */
fun DrawScope.drawBackdropBottom(state: BackdropState, fade: Float, strength: Float) {
    if (state.size == Size.Zero || fade <= 0f) return
    val w = size.width
    val h = size.height
    drawIntoCanvas { canvas ->
        with(state) {
            layers().filterNot { it.art }.forEach { layer ->
                val r = layer.rect()
                val bitmap = state.edgeCopy(layer.bitmap)
                edgeMatrix.setScale(r.width / bitmap.width, r.height / bitmap.height)
                edgeMatrix.postTranslate(0f, h - r.height)
                val background = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(edgeMatrix) }
                edgePaint.alpha = (layer.alpha * strength * 255).toInt()
                edgePaint.shader = ComposeShader(
                    background, LinearGradient(0f, h - fade, 0f, h, 0, 0xFF000000.toInt(), Shader.TileMode.CLAMP), PorterDuff.Mode.DST_IN,
                )
                canvas.nativeCanvas.drawRect(0f, h - fade, w, h, edgePaint)
            }
        }
    }
}

/** Prépare le fond plein écran : dégradé (haut droite → bas gauche) et léger assombrissement du bas. */
private fun bakeBackground(top: Color, bottom: Color): Bitmap {
    val w = BAKED_W.toFloat()
    val h = BAKED_H.toFloat()
    val out = Bitmap.createBitmap(BAKED_W, BAKED_H, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint()
    paint.shader = LinearGradient(w, 0f, 0f, h, intArrayOf(top.toArgb(), bottom.toArgb(), Base.toArgb()), null, Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w, h, paint)
    paint.shader = LinearGradient(
        0f, 0f, 0f, h, intArrayOf(0, 0, 0x80000000.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
    )
    canvas.drawRect(0f, 0f, w, h, paint)
    return out.copy(Bitmap.Config.HARDWARE, false) ?: out
}

/**
 * Fondu de l'image vers le fond, appliqué dans ses pixels : large et doux (environ le tiers gauche et le tiers bas),
 * avec un coin bas gauche arrondi (vignettage centré sur le coin haut droit) plutôt qu'une bande verticale.
 */
private fun fadeEdges(src: Bitmap): Bitmap {
    val w = src.width.toFloat()
    val h = src.height.toFloat()
    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawBitmap(src, 0f, 0f, null)
    val mask = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    // Gauche : de transparent au bord à opaque vers 40 % de la largeur, courbe douce.
    mask.shader = LinearGradient(0f, 0f, w, 0f, EASE_ALPHAS, EASE_STOPS.map { it * 0.4f }.toFloatArray(), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w, h, mask)
    // Bas : d'opaque à 60 % de la hauteur à transparent tout en bas.
    mask.shader = LinearGradient(0f, h, 0f, 0f, EASE_ALPHAS, EASE_STOPS.map { it * 0.4f }.toFloatArray(), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w, h, mask)
    // Vignettage elliptique depuis le coin haut droit : arrondit le coin bas gauche.
    mask.shader = RadialGradient(0f, 0f, 1f, intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt(), 0x00000000), floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP)
        .apply { setLocalMatrix(Matrix().apply { setScale(w * 1.1f, h * 1.2f); postTranslate(w, 0f) }) }
    canvas.drawRect(0f, 0f, w, h, mask)
    return out.copy(Bitmap.Config.HARDWARE, false) ?: out
}

/** Courbe douce (début et fin lents) pour les fondus : opacités et positions relatives. */
private val EASE_ALPHAS = intArrayOf(0x00000000, 0x14000000, 0x4D000000, 0x99000000.toInt(), 0xD9000000.toInt(), 0xFF000000.toInt())
private val EASE_STOPS = floatArrayOf(0f, 0.15f, 0.35f, 0.6f, 0.82f, 1f)

/** Assombrit une couleur (même teinte) : 1 = inchangée, 0 = noir. */
private fun Color.dim(factor: Float) = Color(red * factor, green * factor, blue * factor, 1f)
