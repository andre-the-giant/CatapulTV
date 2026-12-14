package com.catapultv.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import androidx.compose.foundation.BorderStroke
import com.catapultv.data.HomeRow
import com.catapultv.data.MediaItem

private val PosterWidth = 110.dp
private val PosterHeight = 165.dp
private val CardShape = RoundedCornerShape(8.dp)

/** Une rangée : titre, puis tuile logo de l'appli, puis les affiches. */
@Composable
fun MediaRow(
    row: HomeRow,
    onItemFocused: (MediaItem) -> Unit,
    onRowFocused: () -> Unit,
    modifier: Modifier = Modifier,
    firstItemFocusRequester: FocusRequester? = null,
) {
    val context = LocalContext.current
    Column(modifier) {
        Text(
            buildString { append(row.title); append("  ·  "); append(row.appName) },
            fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
            modifier = Modifier.padding(start = Safe.horizontal),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = Safe.horizontal, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "logo") {
                AppLogoTile(
                    packageName = row.appPackage,
                    appName = row.appName,
                    onClick = { launchApp(context, row.appPackage) },
                    onFocused = onRowFocused,
                )
            }
            items(row.items, key = { it.id }) { item ->
                val requester = if (item == row.items.first()) firstItemFocusRequester else null
                PosterCard(
                    item = item,
                    onClick = { launchApp(context, row.appPackage) },
                    onFocused = { onRowFocused(); onItemFocused(item) },
                    modifier = if (requester != null) Modifier.focusRequester(requester) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun PosterCard(item: MediaItem, onClick: () -> Unit, onFocused: () -> Unit, modifier: Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier
            .size(PosterWidth, PosterHeight)
            .onFocusChanged { if (it.isFocused) onFocused() },
        shape = CardDefaults.shape(CardShape),
        scale = CardDefaults.scale(focusedScale = 1.1f),
        border = CardDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = CardShape),
        ),
    ) {
        // Affiche factice : un dégradé et le titre, en attendant les vraies images.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(item.color, item.color.copy(alpha = 0.55f).compositeOverBlack()))
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(item.title, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun AppLogoTile(packageName: String, appName: String, onClick: () -> Unit, onFocused: () -> Unit) {
    val context = LocalContext.current
    val banner = remember(packageName) { loadBanner(context, packageName) }
    Card(
        onClick = onClick,
        modifier = Modifier
            .size(PosterHeight * 16 / 9 * 0.75f, PosterHeight)
            .onFocusChanged { if (it.isFocused) onFocused() },
        shape = CardDefaults.shape(CardShape),
        scale = CardDefaults.scale(focusedScale = 1.08f),
        border = CardDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = CardShape),
        ),
        colors = CardDefaults.colors(containerColor = Color(0xFF1C1C24)),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (banner != null) {
                Image(banner, contentDescription = appName, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            } else {
                Text(appName, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun Color.compositeOverBlack(): Color = Color(red * alpha, green * alpha, blue * alpha, 1f)

private fun loadBanner(context: Context, packageName: String): ImageBitmap? = runCatching {
    val pm = context.packageManager
    val drawable = pm.getApplicationBanner(packageName) ?: pm.getApplicationIcon(packageName)
    drawable.toBitmap(320, 180).asImageBitmap()
}.getOrNull()

fun launchApp(context: Context, packageName: String) {
    val pm = context.packageManager
    val intent = pm.getLeanbackLaunchIntentForPackage(packageName) ?: pm.getLaunchIntentForPackage(packageName)
    intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(context::startActivity)
}
