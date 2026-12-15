package com.catapultv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import java.time.Instant
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Les sortes d'icônes météo (dessinées dans ui/Icons.kt). */
enum class WeatherKind {
    CLEAR, CLEAR_NIGHT, PARTLY, PARTLY_NIGHT, MOSTLY_CLOUDY, CLOUDY,
    SHOWERS, SHOWERS_NIGHT, RAIN, SNOW, MIXED, THUNDER, FOG, WIND, TORNADO, UNKNOWN,
}

/** Conditions actuelles. [icon] : code d'icône d'Environnement Canada (0 à 48). */
data class WeatherNow(val temperature: Int?, val condition: String, val icon: Int?)

/** Un jour de prévision : maximum de la journée, minimum de la nuit qui suit. */
data class DayForecast(val name: String, val icon: Int?, val high: Int?, val low: Int?)

/** Une période de prévision (le jour ou la nuit) : nom (« Aujourd'hui », « Mardi soir et nuit »), texte complet. */
data class ForecastPeriod(val name: String, val icon: Int?, val temperature: Int?, val summary: String)

/** Un jour, pour la page Météo : la journée et la nuit qui suit. Le soir, le premier n'a que la nuit. */
data class DayDetail(val title: String, val day: ForecastPeriod?, val night: ForecastPeriod?)

/** Une alerte en cours (avertissement, veille, avis, bulletin spécial). [text] : texte complet, en paragraphes. */
data class WeatherAlert(val name: String, val type: String, val area: String, val text: String, val expires: Instant?)

/**
 * [city] : nom de la ville, tel que donné par Environnement Canada. [days] : résumé pour la barre du haut ;
 * [details] : jour par jour pour la page Météo ; [alerts] : alertes en cours sur la ville.
 */
data class Weather(
    val city: String,
    val now: WeatherNow,
    val days: List<DayForecast>,
    val details: List<DayDetail> = emptyList(),
    val alerts: List<WeatherAlert> = emptyList(),
    val humidity: Int? = null,
    val wind: String = "",
    val observedAt: Instant? = null,
)

/**
 * Météo d'Environnement et Changement climatique Canada (API GeoMet, gratuite, sans clé).
 * Une ville = un identifiant de « page ville » (Kingston : `on-69`), voir `Cities.kt`.
 */
object WeatherRepository {
    private const val BASE = "https://api.weather.gc.ca/collections/"

    /** Météo de la ville [cityId], avec ses alertes (une seconde requête, sur la position de la ville). */
    suspend fun load(cityId: String, dayCount: Int = 5): Weather = withContext(Dispatchers.IO) {
        val page = JSONObject(get("${BASE}citypageweather-realtime/items/$cityId?f=json"))
        val weather = parse(page.getJSONObject("properties"), dayCount)
        // Position de la ville [longitude, latitude] : les alertes sont des zones qui la contiennent.
        val point = page.optJSONObject("geometry")?.optJSONArray("coordinates")
        val alerts = if (point == null) emptyList() else runCatching {
            loadAlerts(point.getDouble(0), point.getDouble(1))
        }.onFailure { Log.w("CatapulTV", "Alertes météo : ${it.message}") }.getOrDefault(emptyList())
        weather.copy(alerts = alerts)
    }

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            check(connection.responseCode == 200) { "Météo : HTTP ${connection.responseCode}" }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Alertes en cours sur ce point (collection `weather-alerts`, avec le texte complet). On écarte celles
     * qui sont terminées ou expirées ; une même alerte peut couvrir plusieurs zones : une seule fois.
     */
    private fun loadAlerts(lon: Double, lat: Double): List<WeatherAlert> {
        val d = 0.001
        val body = get("${BASE}weather-alerts/items?f=json&limit=50&bbox=${lon - d},${lat - d},${lon + d},${lat + d}")
        val features = JSONObject(body).optJSONArray("features") ?: return emptyList()
        val now = Instant.now()
        val alerts = mutableListOf<WeatherAlert>()
        for (i in 0 until features.length()) {
            val p = features.getJSONObject(i).optJSONObject("properties") ?: continue
            if (p.optString("status_en") == "ended") continue
            val expires = p.optString("expiration_datetime").let { runCatching { Instant.parse(it) }.getOrNull() }
            if (expires != null && expires.isBefore(now)) continue
            alerts += WeatherAlert(
                name = p.optString("alert_name_fr").replaceFirstChar { it.titlecase(Locale.CANADA_FRENCH) },
                type = p.optString("alert_type"),
                area = p.optString("feature_name_fr"),
                text = p.optString("alert_text_fr").trim(),
                expires = expires,
            )
        }
        // Les avertissements d'abord, puis veilles, avis, bulletins.
        val order = listOf("warning", "watch", "advisory", "statement")
        return alerts.distinctBy { it.name to it.text }
            .sortedBy { order.indexOf(it.type).let { i -> if (i < 0) order.size else i } }
    }

    internal fun parse(p: JSONObject, dayCount: Int): Weather {
        val current = p.optJSONObject("currentConditions")
        val now = WeatherNow(
            temperature = current?.optJSONObject("temperature")?.fr()?.toDoubleOrNull()?.roundToInt(),
            condition = current?.optJSONObject("condition")?.fr().orEmpty(),
            icon = current?.optJSONObject("iconCode")?.opt("value")?.toString()?.toIntOrNull(),
        )

        // Les prévisions alternent jour (classe « high ») et nuit (classe « low »).
        val periods = p.optJSONObject("forecastGroup")?.optJSONArray("forecasts")
        val days = mutableListOf<DayForecast>()
        if (periods != null) {
            for (i in 0 until periods.length()) {
                val day = periods.getJSONObject(i)
                val high = day.temperature("high") ?: continue
                val night = if (i + 1 < periods.length()) periods.getJSONObject(i + 1) else null
                days += DayForecast(
                    name = day.shortDayName(),
                    icon = day.optJSONObject("abbreviatedForecast")?.optJSONObject("icon")
                        ?.opt("value")?.toString()?.toIntOrNull(),
                    high = high,
                    low = night?.temperature("low"),
                )
                if (days.size == dayCount) break
            }
        }
        val city = p.optJSONObject("name")?.optString("fr").orEmpty()
        val wind = current?.optJSONObject("wind")?.let { w ->
            val speed = w.optJSONObject("speed")?.fr()
            val direction = w.optJSONObject("direction")?.fr().orEmpty()
            if (speed.isNullOrBlank()) "" else "Vent $direction $speed km/h".replace("  ", " ")
        }.orEmpty()
        return Weather(
            city = city,
            now = now,
            days = days,
            details = details(periods, dayCount),
            humidity = current?.optJSONObject("relativeHumidity")?.fr()?.toDoubleOrNull()?.roundToInt(),
            wind = wind,
            observedAt = current?.optJSONObject("timestamp")?.opt("fr")?.toString()
                ?.let { runCatching { Instant.parse(it) }.getOrNull() },
        )
    }

    /** Jour par jour : chaque journée (classe « high ») et la nuit qui suit. Le soir, la liste commence par la nuit. */
    private fun details(periods: JSONArray?, dayCount: Int): List<DayDetail> {
        if (periods == null) return emptyList()
        val result = mutableListOf<DayDetail>()
        var i = 0
        while (i < periods.length() && result.count { it.day != null } < dayCount) {
            val first = periods.getJSONObject(i)
            if (first.temperature("high") == null) { // nuit seule (ce soir)
                val night = first.period("low")
                result += DayDetail(night.name, null, night)
                i++
                continue
            }
            val day = first.period("high")
            val next = if (i + 1 < periods.length()) periods.getJSONObject(i + 1) else null
            val night = next?.takeIf { it.temperature("high") == null }?.period("low")
            result += DayDetail(day.name, day, night)
            i += if (night != null) 2 else 1
        }
        return result
    }

    private fun JSONObject.period(temperatureClass: String) = ForecastPeriod(
        name = optJSONObject("period")?.optJSONObject("textForecastName")?.optString("fr").orEmpty()
            .replaceFirstChar { it.titlecase(Locale.CANADA_FRENCH) },
        icon = optJSONObject("abbreviatedForecast")?.optJSONObject("icon")?.opt("value")?.toString()?.toIntOrNull(),
        temperature = temperature(temperatureClass),
        summary = optJSONObject("textSummary")?.optString("fr").orEmpty(),
    )

    /** Les valeurs de l'API sont doublées : `{"en": …, "fr": …}`. */
    private fun JSONObject.fr(): String? =
        optJSONObject("value")?.opt("fr")?.toString() ?: opt("fr")?.toString()

    private fun JSONObject.temperature(wantedClass: String): Int? {
        val list = optJSONObject("temperatures")?.optJSONArray("temperature") ?: return null
        for (i in 0 until list.length()) {
            val t = list.getJSONObject(i)
            if (t.optJSONObject("class")?.optString("en") == wantedClass) {
                return t.optJSONObject("value")?.opt("fr")?.toString()?.toDoubleOrNull()?.roundToInt()
            }
        }
        return null
    }

    /** « Monday » → « Lun ». */
    private fun JSONObject.shortDayName(): String {
        val period = optJSONObject("period")
        val english = period?.optJSONObject("textForecastName")?.optString("en").orEmpty()
        val dayOfWeek = runCatching { DayOfWeek.valueOf(english.uppercase(Locale.ROOT)) }.getOrNull()
            ?: return period?.optJSONObject("textForecastName")?.optString("fr").orEmpty()
        return dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.CANADA_FRENCH)
            .trimEnd('.')
            .replaceFirstChar { it.titlecase(Locale.CANADA_FRENCH) }
    }

    /** Code d'icône d'Environnement Canada → icône dessinée. */
    fun kind(code: Int?): WeatherKind = when (code) {
        0, 1, 5 -> WeatherKind.CLEAR
        2, 22 -> WeatherKind.PARTLY
        3, 4 -> WeatherKind.MOSTLY_CLOUDY
        6 -> WeatherKind.SHOWERS
        7, 8, 16, 17, 18, 25, 26, 27, 37, 38, 40 -> WeatherKind.SNOW
        9, 19, 39, 46, 47 -> WeatherKind.THUNDER
        10, 33, 34 -> WeatherKind.CLOUDY
        11, 12, 13, 14, 28 -> WeatherKind.RAIN
        15 -> WeatherKind.MIXED
        23, 24, 44, 45 -> WeatherKind.FOG
        43 -> WeatherKind.WIND
        30, 31, 35 -> WeatherKind.CLEAR_NIGHT
        32 -> WeatherKind.PARTLY_NIGHT
        36 -> WeatherKind.SHOWERS_NIGHT
        41, 42, 48 -> WeatherKind.TORNADO
        else -> WeatherKind.UNKNOWN
    }
}
