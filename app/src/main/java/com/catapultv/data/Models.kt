package com.catapultv.data

import androidx.compose.ui.graphics.Color

/** Un élément affichable dans une rangée (film, série, vidéo…). */
data class MediaItem(
    val id: String,
    val title: String,
    val meta: String,        // ex. « 2006 · 1 h 49 · Comédie, Drame »
    val summary: String,
    val credits: String,     // acteurs, ou nom de la chaîne
    val color: Color = Color(0xFF1C1C24), // fond affiché sans image ou pendant son chargement
    val posterUrl: String? = null,        // affiche (portrait)
    val backdropUrl: String? = null,      // image de fond plein écran
    val logoUrl: String? = null,          // logo du titre (PNG transparent), affiché à la place du titre écrit
    val watch: WatchState? = null,        // état de visionnage, quand la source le connaît (Plex)
    val openUri: String? = null,          // lien qui ouvre la fiche dans l'appli de la rangée
    val ratings: List<Rating> = emptyList(), // notes (IMDb, Rotten Tomatoes, TMDB)
    val appPackage: String? = null,       // élément qui est une appli (rangée « Applis ») : OK la lance
    val badge: String? = null,            // petite étiquette en bas à droite de la carte (durée d'une vidéo)
    val origin: ItemOrigin? = null,       // rangée « Highlights » : d'où vient l'élément (rangées mélangées)
)

/** Origine d'un élément des highlights : l'appli qui l'ouvre, et le format de son image ([wide] : 16:9). */
data class ItemOrigin(val appPackage: String, val wide: Boolean)

/** Une note : sa source (« IMDb », « 🍅 » critiques Rotten Tomatoes, « 🍿 » public, « TMDB ») et sa valeur affichée. */
data class Rating(val source: String, val value: String)

/** État de visionnage, affiché comme dans l'appli Plex : coche si vu, barre de progression si commencé. */
data class WatchState(
    val watched: Boolean,
    val progress: Float = 0f,  // 0..1, film ou épisode commencé
)

/** Fournit les éléments d'une rangée page par page (Plex, YouTube… ou factice). */
fun interface RowSource {
    /** Renvoie jusqu'à [limit] éléments à partir de [offset]. Liste vide = fin de la source. */
    suspend fun loadPage(offset: Int, limit: Int): List<MediaItem>
}

/** Genre de rangée : affiches d'une source (précédées du logo de l'appli), tuiles d'applis, ou highlights (un élément à la fois). */
enum class RowKind { MEDIA, APPS, HIGHLIGHTS }

/** Une rangée de l'accueil : une source (Plex films, YouTube abonnements…), ou la rangée « Applis ». */
data class HomeRow(
    val title: String,
    val appName: String,
    val appPackage: String,
    val source: RowSource,
    val kind: RowKind = RowKind.MEDIA,
    val wide: Boolean = false, // cartes 16:9 (miniatures de vidéos) au lieu d'affiches
)
