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
