package com.catapultv.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.catapultv.data.MediaItem
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage

/** Hauteur réservée au titre : le logo (s'il existe) y tient, le titre écrit aussi. */
private val TitleHeight = 64.dp

/**
 * Le titre : logo du titre (comme dans Plex) s'il existe, sinon le titre écrit.
 * Le texte reste affiché pendant le chargement du logo et si le logo ne se charge pas.
 */
@Composable
private fun HeroTitle(item: MediaItem) {
    var logoShown by remember(item.logoUrl) { mutableStateOf(false) }
    Box(Modifier.height(TitleHeight).fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
        if (!logoShown) {
            Text(
                item.title, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (item.logoUrl != null) {
            AsyncImage(
                model = item.logoUrl, contentDescription = item.title,
                contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                onSuccess = { logoShown = true },
                modifier = Modifier.height(TitleHeight).widthIn(max = 300.dp),
            )
        }
    }
}

/** La vitrine : titre (ou son logo), infos, résumé et acteurs de l'élément sélectionné. */
@Composable
fun Hero(item: MediaItem?, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = item,
        transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(200)) },
        modifier = modifier,
        label = "hero",
    ) { current ->
        if (current == null) return@AnimatedContent
        Column(Modifier.fillMaxWidth(0.42f)) {
            HeroTitle(current)
            Spacer(Modifier.height(16.dp))
            Text(current.meta, fontSize = 12.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(
                current.summary, fontSize = 13.sp, color = Color.White, lineHeight = 18.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(current.credits, fontSize = 11.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
