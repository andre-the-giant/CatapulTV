package com.catapultv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.catapultv.data.DayDetail
import com.catapultv.data.ForecastPeriod
import com.catapultv.data.Weather
import com.catapultv.data.WeatherAlert
import com.catapultv.data.WeatherRepository
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Résultat du chargement de la page Météo. */
private sealed interface WeatherLoad {
    data object Loading : WeatherLoad
    data class Ready(val weather: Weather) : WeatherLoad
    data class Failed(val message: String) : WeatherLoad
}

/**
 * Page Météo (OK sur la météo de la barre du haut) : conditions actuelles, alertes en détail,
 * puis les 5 jours, jour par jour (journée et nuit). Haut/bas fait défiler, Retour revient à l'accueil.
 */
@Composable
fun WeatherScreen(cityId: String, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val load by produceState<WeatherLoad>(WeatherLoad.Loading, cityId) {
        value = runCatching { WeatherRepository.load(cityId) }
            .fold({ WeatherLoad.Ready(it) }, { WeatherLoad.Failed(it.message ?: "erreur inconnue") })
    }
    val firstFocus = remember { FocusRequester() }

    Column(
        Modifier.fillMaxSize().background(ScreenBackground)
            .padding(horizontal = Safe.horizontal, vertical = Safe.vertical + 8.dp)
    ) {
        val weather = (load as? WeatherLoad.Ready)?.weather
        Text(
            "Météo${weather?.city?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""}",
            fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Données Environnement Canada. Haut et bas pour faire défiler, Retour pour revenir à l'accueil.",
            fontSize = 14.sp, color = TextSecondary,
        )
        Spacer(Modifier.height(16.dp))
        when (val state = load) {
            WeatherLoad.Loading -> Text("Chargement…", fontSize = 18.sp, color = TextSecondary)
            is WeatherLoad.Failed -> Text(
                "Météo indisponible pour l'instant (${state.message}).", fontSize = 18.sp, color = TextSecondary,
            )
            is WeatherLoad.Ready -> {
                RequestInitialFocus(firstFocus)
                WeatherDetails(state.weather, firstFocus)
            }
        }
    }
}

@Composable
private fun WeatherDetails(weather: Weather, firstFocus: FocusRequester) {
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(vertical = 6.dp, horizontal = 4.dp),
    ) {
        item(key = "now") { NowCard(weather, Modifier.focusRequester(firstFocus)) }
        // Alertes : titre, puis chaque paragraphe (sélectionnable, pour pouvoir lire un long texte en descendant).
        weather.alerts.forEachIndexed { a, alert ->
            item(key = "alert-$a") { AlertTitle(alert) }
            alert.text.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }
                .forEachIndexed { p, paragraph ->
                    item(key = "alert-$a-$p") { AlertParagraph(paragraph) }
                }
        }
        item(key = "days") {
            Text(
                "Prévisions", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
            )
        }
        weather.details.forEachIndexed { i, day ->
            item(key = "day-$i") { DayRow(day) }
        }
    }
}

/** Une carte sélectionnable de la page : contour clair quand elle a le focus, rien ne se passe sur OK. */
@Composable
private fun FocusCard(
    modifier: Modifier = Modifier,
    color: Color = Panel,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = {},
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = color, contentColor = Color.White,
            focusedContainerColor = color, focusedContentColor = Color.White,
            pressedContainerColor = color, pressedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, Color.White), shape = RectangleShape),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) { content() }
}

@Composable
private fun NowCard(weather: Weather, modifier: Modifier) {
    FocusCard(modifier) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(WeatherRepository.emoji(weather.now.icon), fontSize = 44.sp)
            Spacer(Modifier.width(16.dp))
            Text(weather.now.temperature.degrees(), fontSize = 44.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Spacer(Modifier.width(24.dp))
            Column {
                Text(weather.now.condition.ifBlank { "Conditions actuelles" }, fontSize = 20.sp, color = Color.White)
                val facts = listOfNotNull(
                    weather.humidity?.let { "Humidité $it %" },
                    weather.wind.takeIf { it.isNotBlank() },
                    weather.observedAt?.let { "Relevé à ${it.localTime()}" },
                )
                if (facts.isNotEmpty()) Text(facts.joinToString("  ·  "), fontSize = 15.sp, color = TextSecondary)
            }
            if (weather.alerts.isNotEmpty()) {
                Spacer(Modifier.weight(1f))
                AlertMark()
                Spacer(Modifier.width(8.dp))
                val n = weather.alerts.size
                Text("$n alerte${if (n > 1) "s" else ""} en cours", fontSize = 16.sp, color = AlertRed)
            }
        }
    }
}

@Composable
private fun AlertTitle(alert: WeatherAlert) {
    FocusCard(Modifier.padding(top = 10.dp), color = AlertRed.copy(alpha = 0.22f)) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            AlertMark(22.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(alert.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                val facts = listOfNotNull(
                    alert.area.takeIf { it.isNotBlank() },
                    alert.expires?.let { "jusqu'à ${it.localDateTime()}" },
                )
                if (facts.isNotEmpty()) Text(facts.joinToString("  ·  "), fontSize = 15.sp, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun AlertParagraph(text: String) {
    FocusCard(color = Color.Transparent) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(AlertRed.copy(alpha = 0.6f)))
            Text(text, fontSize = 17.sp, color = Color.White, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }
    }
}

/** Un jour : nom, puis la journée et la nuit côte à côte (icône, température, texte complet). */
@Composable
private fun DayRow(day: DayDetail) {
    FocusCard {
        Row(Modifier.height(IntrinsicSize.Min).padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(
                day.title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.width(150.dp),
            )
            PeriodCell(day.day, "Journée", Modifier.weight(1f))
            Spacer(Modifier.width(20.dp))
            Box(Modifier.width(1.dp).fillMaxHeight().background(Divider))
            Spacer(Modifier.width(20.dp))
            PeriodCell(day.night, "Nuit", Modifier.weight(1f))
        }
    }
}

@Composable
private fun PeriodCell(period: ForecastPeriod?, label: String, modifier: Modifier) {
    Row(modifier) {
        if (period == null) {
            Text("$label : déjà passée", fontSize = 15.sp, color = TextSecondary)
            return@Row
        }
        Column(Modifier.width(70.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(WeatherRepository.emoji(period.icon), fontSize = 28.sp)
            Text(period.temperature.degrees(), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, fontSize = 13.sp, color = TextSecondary)
            Text(period.summary, fontSize = 15.sp, color = Color.White)
        }
    }
}

private val Zone = ZoneId.systemDefault()
private fun Instant.localTime() = atZone(Zone).format(DateTimeFormatter.ofPattern("HH:mm", Locale.CANADA_FRENCH))
private fun Instant.localDateTime() = atZone(Zone).format(DateTimeFormatter.ofPattern("EEE d MMM 'à' HH:mm", Locale.CANADA_FRENCH))
