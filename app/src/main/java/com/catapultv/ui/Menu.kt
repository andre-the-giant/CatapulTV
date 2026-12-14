package com.catapultv.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import com.catapultv.R

// --- Style « Ciné ambiant » des menus ---
// Fond : l'image de l'accueil floutée et assombrie. Panneaux en verre (blanc translucide, filet fin).
// Sélection : verre plus clair, contour blanc fin, léger agrandissement. Un seul accent, discret : [Accent].
// Angles droits partout.

/** Verre : panneau au repos, sélectionné, appuyé. */
val Glass = Color.White.copy(alpha = 0.07f)
val GlassFocused = Color.White.copy(alpha = 0.18f)
val GlassPressed = Color.White.copy(alpha = 0.26f)

/** Filet du verre au repos, et contour de la sélection. */
val Hairline = Color.White.copy(alpha = 0.10f)
val FocusLine = Color.White.copy(alpha = 0.85f)

/** Textes des menus : principal, secondaire, discret. */
val MenuText = Color(0xFFF4F4F6)
val MenuTextDim = Color.White.copy(alpha = 0.62f)
val MenuTextFaint = Color.White.copy(alpha = 0.40f)

/** Agrandissement de l'élément sélectionné dans les menus. */
const val MenuFocusScale = 1.03f

/** Couleurs d'un élément de menu en verre. [content] : couleur du texte au repos (accent si c'est le choix actuel). */
@Composable
fun glassColors(content: Color = MenuText) = ClickableSurfaceDefaults.colors(
    containerColor = Glass, contentColor = content,
    focusedContainerColor = GlassFocused, focusedContentColor = MenuText,
    pressedContainerColor = GlassPressed, pressedContentColor = MenuText,
    disabledContainerColor = Color.White.copy(alpha = 0.03f), disabledContentColor = MenuTextFaint,
)

/** Filet fin au repos, contour blanc à la sélection. */
@Composable
fun glassBorder() = ClickableSurfaceDefaults.border(
    border = Border(BorderStroke(1.dp, Hairline), shape = RectangleShape),
    focusedBorder = Border(BorderStroke(1.5.dp, FocusLine), shape = RectangleShape),
    pressedBorder = Border(BorderStroke(1.5.dp, FocusLine), shape = RectangleShape),
)

@Composable
fun glassScale() = ClickableSurfaceDefaults.scale(focusedScale = MenuFocusScale)

/**
 * Fond des menus : la dernière image de l'accueil (fond + image de l'élément), réduite, floutée et assombrie.
 * Préparé une seule fois à l'ouverture du menu : à l'écran, ce n'est qu'une image étirée (aucun flou en direct).
 */
object MenuBackdrop {
    @Volatile private var background: Bitmap? = null
    @Volatile private var art: Bitmap? = null

    /** Appelé par le fond de l'accueil à chaque nouvel élément préparé (simple garde des images). */
    internal fun remember(bg: Bitmap, artwork: Bitmap?) {
        background = bg
        art = artwork
    }

    /** Petite image floutée (192×108) : étirée à l'écran, le filtrage la lisse encore. */
    fun blurred(context: Context): Bitmap {
        val w = 192
        val h = 108
        val small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(small)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        // Les images de l'accueil sont en mémoire graphique (HARDWARE) : copie lisible pour ce dessin logiciel.
        fun Bitmap.soft() = if (config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this
        val bg = background?.soft()
        if (bg != null) canvas.drawBitmap(bg, null, Rect(0, 0, w, h), paint) else canvas.drawColor(0xFF15151C.toInt())
        // L'image de l'élément, en haut à droite (comme sur l'accueil) ; la mire s'il n'y en a pas.
        val artwork = art?.soft() ?: BitmapFactory.decodeResource(context.resources, R.drawable.mire)
        canvas.drawBitmap(artwork, null, Rect(w / 3, 0, w, h * 2 / 3), paint)
        boxBlur(small, radius = 6, passes = 3)
        return small
    }

    /** Flou rapide (boîte, plusieurs passes ≈ flou gaussien) sur une petite image. */
    private fun boxBlur(bitmap: Bitmap, radius: Int, passes: Int) {
        val w = bitmap.width
        val h = bitmap.height
        var src = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        var dst = IntArray(w * h)
        repeat(passes) {
            blurLine(src, dst, w, h, radius, horizontal = true)
            blurLine(dst, src, w, h, radius, horizontal = false)
        }
        bitmap.setPixels(src, 0, w, 0, 0, w, h)
    }

    private fun blurLine(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val length = if (horizontal) w else h
        for (line in 0 until lines) {
            for (i in 0 until length) {
                var red = 0; var green = 0; var blue = 0; var n = 0
                for (k in -r..r) {
                    val j = (i + k).coerceIn(0, length - 1)
                    val p = if (horizontal) src[line * w + j] else src[j * w + line]
                    red += (p shr 16) and 0xFF; green += (p shr 8) and 0xFF; blue += p and 0xFF; n++
                }
                val idx = if (horizontal) line * w + i else i * w + line
                dst[idx] = (0xFF shl 24) or ((red / n) shl 16) or ((green / n) shl 8) or (blue / n)
            }
        }
    }
}

/** Fond flouté des menus, avec un voile sombre (plus dense en bas à gauche, où sont les listes). */
fun Modifier.menuBackground(): Modifier = composed {
    val context = LocalContext.current
    val image = remember { MenuBackdrop.blurred(context).asImageBitmap() }
    drawBehind {
        drawImage(
            image, dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.High,
        )
        drawRect(Color.Black.copy(alpha = 0.55f))
        drawRect(
            Brush.linearGradient(
                listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent),
                start = androidx.compose.ui.geometry.Offset(0f, size.height),
                end = androidx.compose.ui.geometry.Offset(size.width, 0f),
            )
        )
    }
}
