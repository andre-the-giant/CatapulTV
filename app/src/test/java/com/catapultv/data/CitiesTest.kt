package com.catapultv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CitiesTest {
    // Le vrai fichier de l'appli (les tests tournent dans le dossier `app`).
    private val cities = File("src/main/assets/cities.tsv").readLines()
        .mapNotNull { l -> l.split('\t').takeIf { it.size == 2 }?.let { City(it[0], it[1]) } }

    @Test fun `le fichier des villes est complet`() {
        assertEquals(844, cities.size)
        assertEquals(cities.size, cities.distinctBy { it.id }.size)
        assertTrue(cities.all { it.province in Provinces })
    }

    @Test fun `nom exact en premier`() {
        assertEquals("on-69", searchCities(cities, "kingston").first().id)
    }

    @Test fun `sans accents, majuscules ni tirets`() {
        assertEquals("Montréal", searchCities(cities, "MONTREAL").first().name)
        assertEquals(searchCities(cities, "Trois-Rivières"), searchCities(cities, " trois rivieres "))
        assertTrue(searchCities(cities, "trois rivieres").isNotEmpty())
    }

    @Test fun `debut du nom avant le milieu`() {
        val list = listOf(City("a-1", "Port Kingston"), City("a-2", "Kingston Nord"), City("a-3", "Kingston"))
        assertEquals(listOf("a-3", "a-2", "a-1"), searchCities(list, "kingston").map { it.id })
    }

    @Test fun `rien de tape, rien de trouve`() {
        assertTrue(searchCities(cities, "  ").isEmpty())
        assertTrue(searchCities(cities, "zzzzzz").isEmpty())
        assertEquals(3, searchCities(cities, "saint", max = 3).size)
    }
}
