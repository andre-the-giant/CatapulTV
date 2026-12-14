package com.catapultv.data

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay

/** Données factices, générées à l'infini. Remplacées par Plex et YouTube aux étapes 4 et 7. */
object FakeData {
    private val palette = listOf(
        Color(0xFF8E2A1E), Color(0xFF1E4D8E), Color(0xFF2E6B3A), Color(0xFF6B2E6B),
        Color(0xFF8E6A1E), Color(0xFF1E6B6B), Color(0xFF4A4A6B), Color(0xFF6B3A1E),
    )

    private fun source(prefix: String, kind: String, credits: String) = RowSource { offset, limit ->
        delay(300) // simule un appel réseau
        List(limit) { k ->
            val i = offset + k
            MediaItem(
                id = "$prefix-$i",
                title = "$kind ${i + 1}",
                meta = "${2026 - i % 30} · 1 h ${30 + i % 30} · Comédie, Drame",
                summary = "Résumé factice de « $kind ${i + 1} ». Ici s'affichera la description " +
                    "récupérée depuis la source, sur deux lignes au maximum, avec une coupure propre si c'est trop long.",
                credits = credits,
                color = palette[(i + prefix.length) % palette.size],
            )
        }
    }

    val rows = listOf(
        HomeRow("Films ajoutés", "Plex", "com.plexapp.android", source("films", "Film", "Acteur A, Actrice B, Acteur C")),
        HomeRow("Séries ajoutées", "Plex", "com.plexapp.android", source("series", "Série", "Actrice D, Acteur E")),
        HomeRow("Vidéos YouTube", "YouTube", "com.google.android.youtube.tv", source("youtube", "Vidéo", "Nom de la chaîne")),
    )
}
