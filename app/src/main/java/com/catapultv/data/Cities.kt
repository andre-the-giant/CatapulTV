package com.catapultv.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.Normalizer
import java.util.Locale

/** Une ville d'Environnement Canada : identifiant de sa page (ex. `on-69`), nom, code de province. */
data class City(val id: String, val name: String) {
    val province: String get() = id.substringBefore('-')
}

/** Noms des provinces et territoires, dans l'ordre d'affichage. */
val Provinces = linkedMapOf(
    "on" to "Ontario", "qc" to "Québec", "nb" to "Nouveau-Brunswick", "ns" to "Nouvelle-Écosse",
    "pe" to "Île-du-Prince-Édouard", "nl" to "Terre-Neuve-et-Labrador", "mb" to "Manitoba", "sk" to "Saskatchewan",
    "ab" to "Alberta", "bc" to "Colombie-Britannique", "yt" to "Yukon", "nt" to "Territoires du Nord-Ouest",
    "nu" to "Nunavut",
)

/**
 * Les 844 villes d'Environnement Canada (fichier `assets/cities.tsv`, tiré une fois de l'API GeoMet :
 * la liste complète en ligne pèse 29 Mo). Triées par province puis par nom.
 */
fun loadCities(context: Context): List<City> =
    context.assets.open("cities.tsv").bufferedReader().useLines { lines ->
        lines.mapNotNull { line -> line.split('\t').takeIf { it.size == 2 }?.let { City(it[0], it[1]) } }.toList()
    }

/** « Saint-Jean-sur-Richelieu » → « saint jean sur richelieu » : pour chercher une ville tapée sans accents. */
private fun String.searchKey(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
        .lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()

/** Villes qui correspondent à ce qui a été tapé : nom exact d'abord, puis début du nom, puis contenu. */
fun searchCities(cities: List<City>, query: String, max: Int = 8): List<City> {
    val q = query.searchKey()
    if (q.isEmpty()) return emptyList()
    val keyed = cities.map { it to it.name.searchKey() }
    val exact = keyed.filter { it.second == q }
    val starts = keyed.filter { it.second.startsWith(q) && it.second != q }
    val contains = keyed.filter { q in it.second && !it.second.startsWith(q) }
    return (exact + starts + contains).map { it.first }.take(max)
}

/** Ville de la météo, gardée sur la télé. Aucune ville = pas de météo dans la barre du haut. */
class CityStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var cityId by mutableStateOf(prefs.getString(KEY_CITY, null))
        private set

    fun set(city: City?) = setId(city?.id)

    fun setId(id: String?) {
        cityId = id
        prefs.edit().putString(KEY_CITY, id).apply()
    }

    private companion object {
        const val KEY_CITY = "city"
    }
}
