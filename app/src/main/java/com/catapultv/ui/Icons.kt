package com.catapultv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.catapultv.data.WeatherKind
import com.catapultv.data.WeatherRepository
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/* Petites icônes dessinées à la main : pas de bibliothèque d'icônes à embarquer. Angles droits, pas d'arrondis. */

@Composable
fun WifiIcon(color: Color, crossed: Boolean = false, size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val stroke = Stroke(width = s * 0.1f, cap = StrokeCap.Butt)
        val base = Offset(s / 2, s * 0.82f)
        val arcColor = if (crossed) color.copy(alpha = 0.45f) else color
        for (r in listOf(0.24f, 0.46f, 0.68f)) {
            val radius = s * r
            drawArc(
                color = arcColor, startAngle = 225f, sweepAngle = 90f, useCenter = false,
                topLeft = Offset(base.x - radius, base.y - radius), size = Size(radius * 2, radius * 2),
                style = stroke,
            )
        }
        drawRect(arcColor, topLeft = Offset(base.x - s * 0.07f, base.y - s * 0.07f), size = Size(s * 0.14f, s * 0.14f))
        if (crossed) {
            drawLine(color, Offset(s * 0.15f, s * 0.1f), Offset(s * 0.85f, s * 0.9f), s * 0.1f, StrokeCap.Square)
        }
    }
}

@Composable
fun EthernetIcon(color: Color, size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val stroke = Stroke(width = s * 0.09f)
        // Prise RJ45 vue de face : un boîtier, un ergot en bas, trois broches.
        drawRect(color, topLeft = Offset(s * 0.12f, s * 0.15f), size = Size(s * 0.76f, s * 0.55f), style = stroke)
        drawRect(color, topLeft = Offset(s * 0.36f, s * 0.7f), size = Size(s * 0.28f, s * 0.15f))
        for (x in listOf(0.32f, 0.5f, 0.68f)) {
            drawLine(color, Offset(s * x, s * 0.28f), Offset(s * x, s * 0.45f), s * 0.07f, StrokeCap.Square)
        }
    }
}

@Composable
fun SettingsIcon(color: Color, size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val c = Offset(s / 2, s / 2)
        // Roue dentée : huit dents autour d'un anneau.
        for (i in 0 until 8) {
            rotate(degrees = i * 45f, pivot = c) {
                drawRect(color, topLeft = Offset(c.x - s * 0.08f, s * 0.04f), size = Size(s * 0.16f, s * 0.2f))
            }
        }
        drawCircle(color, radius = s * 0.27f, center = c, style = Stroke(width = s * 0.16f))
    }
}

// --- Icônes des réglages (trait fin, angles droits) ---

/** Les icônes des entrées des réglages. */
enum class MenuIcon { APPS, ROWS, PLEX, YOUTUBE, CITY, GUIDE, BACKUP, POWER, TV, REMOTE }

@Composable
fun MenuIconView(icon: MenuIcon, color: Color, size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val w = s * 0.07f
        val stroke = Stroke(width = w)
        fun box(x: Float, y: Float, bw: Float, bh: Float) =
            drawRect(color, topLeft = Offset(s * x, s * y), size = Size(s * bw, s * bh), style = stroke)
        when (icon) {
            // Quatre tuiles.
            MenuIcon.APPS -> {
                box(0.12f, 0.12f, 0.32f, 0.32f); box(0.56f, 0.12f, 0.32f, 0.32f)
                box(0.12f, 0.56f, 0.32f, 0.32f); box(0.56f, 0.56f, 0.32f, 0.32f)
            }
            // Trois rangées de cartes.
            MenuIcon.ROWS -> for (y in listOf(0.14f, 0.42f, 0.70f)) {
                box(0.10f, y, 0.22f, 0.16f); box(0.39f, y, 0.22f, 0.16f)
                drawRect(color, topLeft = Offset(s * 0.68f, s * y), size = Size(s * 0.22f, s * 0.16f))
            }
            // Chevron (lecture).
            MenuIcon.PLEX -> {
                drawLine(color, Offset(s * 0.32f, s * 0.15f), Offset(s * 0.68f, s * 0.5f), w * 1.6f, StrokeCap.Square)
                drawLine(color, Offset(s * 0.68f, s * 0.5f), Offset(s * 0.32f, s * 0.85f), w * 1.6f, StrokeCap.Square)
            }
            // Écran avec triangle de lecture.
            MenuIcon.YOUTUBE -> {
                box(0.08f, 0.2f, 0.84f, 0.6f)
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(s * 0.42f, s * 0.36f); lineTo(s * 0.62f, s * 0.5f); lineTo(s * 0.42f, s * 0.64f); close()
                }
                drawPath(p, color)
            }
            // Repère de lieu : losange pointé vers le bas, point au centre.
            MenuIcon.CITY -> {
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(s * 0.5f, s * 0.08f); lineTo(s * 0.8f, s * 0.38f); lineTo(s * 0.5f, s * 0.92f)
                    lineTo(s * 0.2f, s * 0.38f); close()
                }
                drawPath(p, color, style = stroke)
                drawRect(color, topLeft = Offset(s * 0.44f, s * 0.32f), size = Size(s * 0.12f, s * 0.12f))
            }
            // Drapeau d'arrivée (parcours guidé).
            MenuIcon.GUIDE -> {
                drawLine(color, Offset(s * 0.22f, s * 0.1f), Offset(s * 0.22f, s * 0.92f), w, StrokeCap.Square)
                box(0.22f, 0.12f, 0.6f, 0.4f)
                drawRect(color, topLeft = Offset(s * 0.22f, s * 0.12f), size = Size(s * 0.2f, s * 0.2f))
                drawRect(color, topLeft = Offset(s * 0.42f, s * 0.32f), size = Size(s * 0.2f, s * 0.2f))
                drawRect(color, topLeft = Offset(s * 0.62f, s * 0.12f), size = Size(s * 0.2f, s * 0.2f))
            }
            // Sauvegarde : flèche qui monte, posée dans un bac.
            MenuIcon.BACKUP -> {
                drawLine(color, Offset(s * 0.5f, s * 0.14f), Offset(s * 0.5f, s * 0.62f), w, StrokeCap.Square)
                drawLine(color, Offset(s * 0.5f, s * 0.12f), Offset(s * 0.3f, s * 0.32f), w, StrokeCap.Square)
                drawLine(color, Offset(s * 0.5f, s * 0.12f), Offset(s * 0.7f, s * 0.32f), w, StrokeCap.Square)
                drawLine(color, Offset(s * 0.12f, s * 0.6f), Offset(s * 0.12f, s * 0.86f), w, StrokeCap.Square)
                drawLine(color, Offset(s * 0.12f, s * 0.86f), Offset(s * 0.88f, s * 0.86f), w, StrokeCap.Square)
                drawLine(color, Offset(s * 0.88f, s * 0.86f), Offset(s * 0.88f, s * 0.6f), w, StrokeCap.Square)
            }
            // Marche/arrêt : cercle ouvert en haut et trait.
            MenuIcon.POWER -> {
                drawArc(
                    color, startAngle = -55f, sweepAngle = 290f, useCenter = false,
                    topLeft = Offset(s * 0.16f, s * 0.2f), size = Size(s * 0.68f, s * 0.68f), style = stroke,
                )
                drawLine(color, Offset(s * 0.5f, s * 0.1f), Offset(s * 0.5f, s * 0.48f), w, StrokeCap.Square)
            }
            // Téléviseur sur pied.
            MenuIcon.TV -> {
                box(0.08f, 0.14f, 0.84f, 0.54f)
                drawLine(color, Offset(s * 0.5f, s * 0.68f), Offset(s * 0.5f, s * 0.82f), w, StrokeCap.Square)
                drawLine(color, Offset(s * 0.3f, s * 0.84f), Offset(s * 0.7f, s * 0.84f), w, StrokeCap.Square)
            }
            // Télécommande : boîtier, pavé directionnel en losange, touche Home (maison) et deux touches.
            MenuIcon.REMOTE -> {
                box(0.3f, 0.04f, 0.4f, 0.92f)
                val pad = androidx.compose.ui.graphics.Path().apply {
                    moveTo(s * 0.5f, s * 0.13f); lineTo(s * 0.62f, s * 0.27f); lineTo(s * 0.5f, s * 0.41f)
                    lineTo(s * 0.38f, s * 0.27f); close()
                }
                drawPath(pad, color, style = stroke)
                drawRect(color, topLeft = Offset(s * 0.47f, s * 0.24f), size = Size(s * 0.06f, s * 0.06f))
                val home = androidx.compose.ui.graphics.Path().apply {
                    moveTo(s * 0.5f, s * 0.5f); lineTo(s * 0.6f, s * 0.58f); lineTo(s * 0.6f, s * 0.68f)
                    lineTo(s * 0.4f, s * 0.68f); lineTo(s * 0.4f, s * 0.58f); close()
                }
                drawPath(home, color)
                drawRect(color, topLeft = Offset(s * 0.4f, s * 0.76f), size = Size(s * 0.07f, s * 0.07f))
                drawRect(color, topLeft = Offset(s * 0.53f, s * 0.76f), size = Size(s * 0.07f, s * 0.07f))
            }
        }
    }
}

/** Icône météo dessinée, traits fins d'une seule couleur. [code] : code d'icône d'Environnement Canada. */
@Composable
fun WeatherIcon(code: Int?, color: Color, size: Dp = 24.dp) {
    val kind = WeatherRepository.kind(code)
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val w = s * 0.07f
        val stroke = Stroke(width = w)
        fun pt(x: Float, y: Float) = Offset(s * x, s * y)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, pt(x1, y1), pt(x2, y2), w, StrokeCap.Butt)

        fun sun(cx: Float, cy: Float, r: Float) {
            drawCircle(color, radius = s * r, center = pt(cx, cy), style = stroke)
            for (i in 0 until 8) {
                val a = i * PI.toFloat() / 4f
                val dx = cos(a)
                val dy = sin(a)
                line(cx + dx * r * 1.45f, cy + dy * r * 1.45f, cx + dx * r * 1.95f, cy + dy * r * 1.95f)
            }
        }
        // Croissant : un disque moins un disque décalé vers le haut à droite.
        fun moon(cx: Float, cy: Float, r: Float) {
            val disc = Path().apply { addOval(Rect(pt(cx, cy), s * r)) }
            val bite = Path().apply { addOval(Rect(pt(cx + r * 0.55f, cy - r * 0.35f), s * r * 0.85f)) }
            drawPath(Path.combine(PathOperation.Difference, disc, bite), color, style = stroke)
        }
        // Nuage dans une boîte unité placée en (ox, oy) et réduite par k ; occupe x 0,12-0,94, y 0,21-0,82.
        fun cloud(ox: Float, oy: Float, k: Float): Path {
            fun oval(x: Float, y: Float, r: Float) = Path().apply { addOval(Rect(pt(ox + x * k, oy + y * k), s * r * k)) }
            val base = Path().apply { addRect(Rect(pt(ox + 0.32f * k, oy + 0.55f * k), pt(ox + 0.76f * k, oy + 0.82f * k))) }
            var p = Path.combine(PathOperation.Union, oval(0.32f, 0.62f, 0.2f), oval(0.55f, 0.48f, 0.27f))
            p = Path.combine(PathOperation.Union, p, oval(0.76f, 0.64f, 0.18f))
            return Path.combine(PathOperation.Union, p, base)
        }
        // Soleil ou lune caché en partie derrière le nuage.
        fun behind(c: Path, draw: () -> Unit) {
            clipPath(c, ClipOp.Difference) { draw() }
            drawPath(c, color, style = stroke)
        }
        // Nuage haut, pour laisser la place à la pluie ou la neige dessous.
        val highCloud = { cloud(0.05f, -0.1f, 0.85f) }
        fun rain(vararg xs: Float) = xs.forEach { line(it, 0.70f, it - 0.06f, 0.90f) }
        fun snow(vararg p: Float) = p.toList().chunked(2).forEach { (x, y) ->
            drawCircle(color, radius = w * 0.9f, center = pt(x, y))
        }

        when (kind) {
            WeatherKind.CLEAR -> sun(0.5f, 0.5f, 0.2f)
            WeatherKind.CLEAR_NIGHT -> moon(0.46f, 0.52f, 0.32f)
            WeatherKind.PARTLY -> behind(cloud(0.2f, 0.22f, 0.78f)) { sun(0.36f, 0.36f, 0.14f) }
            WeatherKind.PARTLY_NIGHT -> behind(cloud(0.2f, 0.22f, 0.78f)) { moon(0.36f, 0.36f, 0.2f) }
            WeatherKind.MOSTLY_CLOUDY -> behind(cloud(0.08f, 0.12f, 0.88f)) { sun(0.28f, 0.3f, 0.1f) }
            WeatherKind.CLOUDY -> drawPath(cloud(-0.03f, -0.01f, 1f), color, style = stroke)
            WeatherKind.SHOWERS -> {
                behind(cloud(0.12f, -0.02f, 0.8f)) { sun(0.27f, 0.25f, 0.1f) }
                rain(0.4f, 0.58f, 0.76f)
            }
            WeatherKind.SHOWERS_NIGHT -> {
                behind(cloud(0.12f, -0.02f, 0.8f)) { moon(0.27f, 0.25f, 0.14f) }
                rain(0.4f, 0.58f, 0.76f)
            }
            WeatherKind.RAIN -> { drawPath(highCloud(), color, style = stroke); rain(0.34f, 0.52f, 0.7f) }
            WeatherKind.SNOW -> {
                drawPath(highCloud(), color, style = stroke)
                snow(0.32f, 0.72f, 0.52f, 0.72f, 0.72f, 0.72f, 0.42f, 0.88f, 0.62f, 0.88f)
            }
            WeatherKind.MIXED -> {
                drawPath(highCloud(), color, style = stroke)
                rain(0.36f, 0.68f)
                snow(0.48f, 0.76f, 0.80f, 0.76f)
            }
            WeatherKind.THUNDER -> {
                drawPath(highCloud(), color, style = stroke)
                val bolt = Path().apply {
                    moveTo(s * 0.52f, s * 0.6f); lineTo(s * 0.38f, s * 0.8f); lineTo(s * 0.5f, s * 0.8f)
                    lineTo(s * 0.42f, s * 0.97f); lineTo(s * 0.66f, s * 0.73f); lineTo(s * 0.54f, s * 0.73f)
                    lineTo(s * 0.62f, s * 0.6f); close()
                }
                drawPath(bolt, color)
            }
            WeatherKind.FOG -> {
                line(0.2f, 0.3f, 0.7f, 0.3f); line(0.3f, 0.45f, 0.85f, 0.45f)
                line(0.15f, 0.6f, 0.75f, 0.6f); line(0.3f, 0.75f, 0.8f, 0.75f)
            }
            WeatherKind.WIND -> {
                line(0.1f, 0.38f, 0.62f, 0.38f)
                drawArc(color, 90f, -270f, false, topLeft = pt(0.52f, 0.18f), size = Size(s * 0.2f, s * 0.2f), style = stroke)
                line(0.1f, 0.56f, 0.82f, 0.56f)
                line(0.1f, 0.74f, 0.5f, 0.74f)
                drawArc(color, -90f, 270f, false, topLeft = pt(0.4f, 0.74f), size = Size(s * 0.2f, s * 0.2f), style = stroke)
            }
            WeatherKind.TORNADO -> {
                line(0.12f, 0.2f, 0.88f, 0.2f); line(0.2f, 0.35f, 0.8f, 0.35f); line(0.3f, 0.5f, 0.72f, 0.5f)
                line(0.38f, 0.65f, 0.64f, 0.65f); line(0.45f, 0.8f, 0.57f, 0.8f)
            }
            // Thermomètre.
            WeatherKind.UNKNOWN -> {
                drawRect(color, topLeft = pt(0.43f, 0.1f), size = Size(s * 0.14f, s * 0.55f), style = stroke)
                drawCircle(color, radius = s * 0.14f, center = pt(0.5f, 0.76f))
            }
        }
    }
}

/** Triangle de lecture (bouton « Regarder »). */
@Composable
fun PlayIcon(color: Color, size: Dp = 14.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawPath(Path().apply { moveTo(w * 0.1f, 0f); lineTo(w * 0.95f, h / 2); lineTo(w * 0.1f, h); close() }, color)
    }
}

/** Étoile à cinq branches : pleine si [filled], sinon en contour. */
@Composable
fun StarIcon(color: Color, filled: Boolean, size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val c = this.size.minDimension / 2
        val star = Path().apply {
            for (i in 0 until 10) {
                val r = c * if (i % 2 == 0) 0.92f else 0.38f
                val a = Math.PI * (i / 5.0 - 0.5)
                val x = c + r * kotlin.math.cos(a).toFloat()
                val y = c + r * kotlin.math.sin(a).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        if (filled) drawPath(star, color) else drawPath(star, color, style = Stroke(width = c * 0.14f))
    }
}
