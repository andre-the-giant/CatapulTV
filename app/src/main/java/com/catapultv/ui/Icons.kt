package com.catapultv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
enum class MenuIcon { APPS, ROWS, PLEX, YOUTUBE, CITY, GUIDE, TV }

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
            // Téléviseur sur pied.
            MenuIcon.TV -> {
                box(0.08f, 0.14f, 0.84f, 0.54f)
                drawLine(color, Offset(s * 0.5f, s * 0.68f), Offset(s * 0.5f, s * 0.82f), w, StrokeCap.Square)
                drawLine(color, Offset(s * 0.3f, s * 0.84f), Offset(s * 0.7f, s * 0.84f), w, StrokeCap.Square)
            }
        }
    }
}
