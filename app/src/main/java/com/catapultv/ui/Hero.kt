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

/** La vitrine : titre, infos, résumé et acteurs de l'élément sélectionné. */
@Composable
fun Hero(item: MediaItem?, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = item,
        transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(200)) },
        modifier = modifier,
        label = "hero",
    ) { current ->
        if (current == null) return@AnimatedContent
        Column(Modifier.fillMaxWidth(0.55f)) {
            Text(
                current.title, fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Color.White,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(current.meta, fontSize = 15.sp, color = TextSecondary)
            Spacer(Modifier.height(10.dp))
            Text(
                current.summary, fontSize = 16.sp, color = Color.White, lineHeight = 22.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(current.credits, fontSize = 14.sp, color = TextSecondary, maxLines = 1)
        }
    }
}
