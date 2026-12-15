package com.catapultv.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.IconButton
import androidx.tv.material3.Surface
import androidx.compose.ui.focus.focusProperties
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import com.catapultv.data.NetworkKind
import com.catapultv.data.Weather
import com.catapultv.data.WeatherRepository
import com.catapultv.data.networkKindFlow
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PillShape = RectangleShape
private val PillColor = Color.Black.copy(alpha = 0.45f)
private const val REFRESH_MS = 30 * 60_000L
private const val RETRY_MS = 5 * 60_000L

/**
 * Barre du haut : météo du jour et 5 jours à gauche ; réseau, réglages, heure et date à droite.
 * [cityId] : page ville d'Environnement Canada ; null = aucune ville choisie, pas de météo.
 */
@Composable
fun TopBar(
    modifier: Modifier = Modifier,
    cityId: String?,
    buttonsFocusable: Boolean = true, // faux quand la barre est estompée : « haut » ne doit pas y aller
    onSettings: () -> Unit = {},      // OK sur ⚙ : réglages de CatapulTV
    onWeather: () -> Unit = {},       // OK sur la météo : page Météo
) {
    val context = LocalContext.current
    val weather by produceState<Weather?>(null, cityId) {
        value = null
        if (cityId == null) return@produceState
        while (true) {
            val result = runCatching { WeatherRepository.load(cityId) }
            result.onSuccess { value = it }
            delay(if (result.isSuccess) REFRESH_MS else RETRY_MS)
        }
    }
    val networkFlow = remember(context) { networkKindFlow(context) }
    val network by networkFlow.collectAsState(NetworkKind.WIFI)

    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        if (cityId != null) WeatherPanel(weather, buttonsFocusable, onWeather)
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BarButton(buttonsFocusable, onClick = { context.openSettings(Settings.ACTION_WIFI_SETTINGS) }) {
                val color = LocalContentColor.current
                when (network) {
                    NetworkKind.WIFI -> WifiIcon(color)
                    NetworkKind.ETHERNET -> EthernetIcon(color)
                    NetworkKind.OFFLINE -> WifiIcon(color, crossed = true)
                }
            }
            Spacer(Modifier.width(8.dp))
            BarButton(buttonsFocusable, onClick = onSettings) {
                SettingsIcon(LocalContentColor.current)
            }
            Spacer(Modifier.width(12.dp))
            Clock()
        }
    }
}

/** Météo de la barre du haut : sélectionnable (contour clair), OK ouvre la page Météo. */
@Composable
private fun WeatherPanel(weather: Weather?, focusable: Boolean, onClick: () -> Unit) {
    Column {
        Surface(
            onClick = onClick,
            modifier = Modifier.focusProperties { canFocus = focusable && weather != null },
            shape = ClickableSurfaceDefaults.shape(PillShape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = PillColor, focusedContainerColor = Color.Black.copy(alpha = 0.7f),
                pressedContainerColor = Color.Black.copy(alpha = 0.7f),
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color.White), shape = PillShape),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (weather == null) {
                Text("Météo…", fontSize = 16.sp, color = TextSecondary)
                return@Row
            }
            // Alerte en cours (neige, tempête…) : petit carré rouge avec « ! ».
            if (weather.alerts.isNotEmpty()) {
                AlertMark()
                Spacer(Modifier.width(8.dp))
            }
            // Maintenant : grande icône, température, condition en petit dessous.
            val now = weather.now
            WeatherIcon(now.icon, Color.White, 30.dp)
            Spacer(Modifier.width(8.dp))
            Column {
                Text(now.temperature.degrees(), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                if (now.condition.isNotBlank()) {
                    Text(
                        now.condition, fontSize = 12.sp, color = TextSecondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 130.dp),
                    )
                }
            }
            // 5 jours : une mini-colonne par jour.
            for (day in weather.days) {
                Spacer(Modifier.width(14.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(day.name, fontSize = 12.sp, color = TextSecondary)
                    WeatherIcon(day.icon, Color.White, 20.dp)
                    Row {
                        Text(day.high.degrees(), fontSize = 12.sp, color = Color.White)
                        Text(" ${day.low.degrees()}", fontSize = 12.sp, color = TextSecondary)
                    }
                }
            }
          }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            "Données Environnement Canada - ${weather?.city ?: "…"}",
            fontSize = 10.sp, color = TextSecondary.copy(alpha = 0.6f),
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}

internal fun Int?.degrees() = this?.let { "$it°" } ?: "–"

/** Rouge des alertes météo. */
internal val AlertRed = Color(0xFFE53935)

/** Signe d'alerte météo : carré rouge (pas d'arrondi), point d'exclamation blanc. */
@Composable
internal fun AlertMark(size: androidx.compose.ui.unit.Dp = 18.dp) {
    Box(Modifier.size(size).background(AlertRed), contentAlignment = Alignment.Center) {
        Text("!", fontSize = (size.value * 0.75f).sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

@Composable
private fun BarButton(
    focusable: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.focusProperties { canFocus = focusable },
        shape = IconButtonDefaults.shape(RectangleShape),
        colors = IconButtonDefaults.colors(
            containerColor = PillColor,
            contentColor = Color.White,
            focusedContainerColor = ActionPink,
            focusedContentColor = Color.White,
            pressedContainerColor = ActionPink,
            pressedContentColor = Color.White,
        ),
    ) { content() }
}

@Composable
private fun Clock() {
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(1_000L - (System.currentTimeMillis() % 1_000L))
        }
    }
    val time = now.format(DateTimeFormatter.ofPattern("HH:mm", Locale.CANADA_FRENCH))
    val date = now.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.CANADA_FRENCH))
    Row(
        modifier = Modifier.background(PillColor, PillShape).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(time, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text("  ·  $date", fontSize = 16.sp, color = TextSecondary)
    }
}

/** Ouvre un écran des réglages Android ; repli sur l'écran principal s'il n'existe pas sur cette télé. */
private fun Context.openSettings(action: String) {
    runCatching { startActivity(Intent(action)) }
        .onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
}
