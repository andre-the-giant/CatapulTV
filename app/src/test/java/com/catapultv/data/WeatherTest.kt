package com.catapultv.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherTest {
    /** Vraie réponse d'Environnement Canada pour Kingston (2026-12-14, en soirée : la liste commence par la nuit). */
    private val real = JSONObject(javaClass.getResource("/kingston.json")!!.readText()).getJSONObject("properties")

    @Test fun `vraie reponse de Kingston`() {
        val w = WeatherRepository.parse(real, 5)
        assertEquals("Kingston", w.city)
        assertNotNull(w.now.temperature)
        assertTrue(w.days.isNotEmpty() && w.days.size <= 5)
        assertTrue(w.days.all { it.name.length in 3..4 && it.name[0].isUpperCase() })
        assertTrue(w.details.all { it.day != null || it.night != null })
    }

    private fun period(name: String, fr: String, cls: String, t: Int) = """
        {"period":{"textForecastName":{"en":"$name","fr":"$fr"}},
         "abbreviatedForecast":{"icon":{"value":6}},"textSummary":{"fr":"Résumé $fr"},
         "temperatures":{"temperature":[{"class":{"en":"$cls"},"value":{"en":$t,"fr":$t}}]}}"""

    private fun props(vararg periods: String) =
        JSONObject("""{"name":{"fr":"Test"},"forecastGroup":{"forecasts":[${periods.joinToString(",")}]}}""")

    @Test fun `le soir, la nuit seule passe en detail mais pas dans les jours`() {
        val w = WeatherRepository.parse(
            props(
                period("Tonight", "ce soir et cette nuit", "low", -8),
                period("Tuesday", "mardi", "high", -2), period("Tuesday night", "mardi soir et nuit", "low", -11),
                period("Wednesday", "mercredi", "high", 1),
            ), 5,
        )
        assertEquals(listOf("Mar", "Mer"), w.days.map { it.name })
        assertEquals(-2 to -11, w.days[0].high to w.days[0].low)
        assertNull(w.days[1].low) // dernière période sans nuit
        assertEquals(3, w.details.size)
        assertNull(w.details[0].day)
        assertEquals(-8, w.details[0].night?.temperature)
    }

    @Test fun `donnees manquantes sans plantage`() {
        val w = WeatherRepository.parse(JSONObject("{}"), 5)
        assertEquals("", w.city)
        assertNull(w.now.temperature)
        assertTrue(w.days.isEmpty() && w.details.isEmpty())
    }
}
