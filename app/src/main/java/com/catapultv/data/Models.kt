package com.catapultv.data

import androidx.compose.ui.graphics.Color

/** Un élément affichable dans une rangée (film, série, vidéo…). */
data class MediaItem(
    val id: String,
    val title: String,
    val meta: String,        // ex. « 2006 · 1 h 49 · Comédie, Drame »
    val summary: String,
    val credits: String,     // acteurs, ou nom de la chaîne
    val color: Color,        // fond factice en attendant les vraies images
)

/** Fournit les éléments d'une rangée page par page (Plex, YouTube… ou factice). */
fun interface RowSource {
    /** Renvoie jusqu'à [limit] éléments à partir de [offset]. Liste vide = fin de la source. */
    suspend fun loadPage(offset: Int, limit: Int): List<MediaItem>
}

/** Une rangée de l'accueil : une source (Plex films, YouTube abonnements…). */
data class HomeRow(
    val title: String,
    val appName: String,
    val appPackage: String,
    val source: RowSource,
)
