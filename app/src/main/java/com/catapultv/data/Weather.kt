package com.catapultv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Conditions actuelles. [icon] : code d'icône d'Environnement Canada (0 à 48). */
data class WeatherNow(val temperature: Int?, val condition: String, val icon: Int?)

/** Un jour de prévision : maximum de la journée, minimum de la nuit qui suit. */
data class DayForecast(val name: String, val icon: Int?, val high: Int?, val low: Int?)

/** [city] : nom de la ville, tel que donné par Environnement Canada. */
data class Weather(val city: String, val now: WeatherNow, val days: List<DayForecast>)

/**
 * Météo d'Environnement et Changement climatique Canada (API GeoMet, gratuite, sans clé).
 * Une ville = un identifiant de « page ville » : Kingston est `on-69`.
 * Pour en trouver un autre : https://api.weather.gc.ca/collections/citypageweather-realtime/items?f=json
 */
object WeatherRepository {
    const val KINGSTON = "on-69"
    private const val BASE = "https://api.weather.gc.ca/collections/citypageweather-realtime/items/"

    suspend fun load(cityId: String = KINGSTON, dayCount: Int = 5): Weather = withContext(Dispatchers.IO) {
        val connection = URL("$BASE$cityId?f=json").openConnection() as HttpURLConnection
        val body = try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            check(connection.responseCode == 200) { "Météo : HTTP ${connection.responseCode}" }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
        parse(JSONObject(body).getJSONObject("properties"), dayCount)
    }

    private fun parse(p: JSONObject, dayCount: Int): Weather {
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
        return Weather(city, now, days)
    }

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

    /** Code d'icône d'Environnement Canada → emoji. */
    fun emoji(code: Int?): String = when (code) {
        0, 1, 5, 22 -> "☀️"
        2 -> "⛅"
        3, 4 -> "🌥️"
        6, 36 -> "🌦️"
        7, 8, 15, 16, 37, 38 -> "🌨️"
        9, 19, 39, 46, 47 -> "⛈️"
        10, 32, 33, 34 -> "☁️"
        11, 12, 13, 14, 28 -> "🌧️"
        17, 18, 26, 27 -> "❄️"
        23, 24, 44, 45 -> "🌫️"
        25, 40 -> "🌬️"
        30, 31, 35 -> "🌙"
        41, 42, 48 -> "🌪️"
        43 -> "💨"
        else -> "🌡️"
    }
}
