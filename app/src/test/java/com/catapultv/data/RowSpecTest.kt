package com.catapultv.data

import com.catapultv.data.plex.PlexContent
import com.catapultv.data.plex.PlexRowSpec
import com.catapultv.data.youtube.YouTubeContent
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RowSpecTest {
    private fun roundTrip(spec: RowSpec) = RowSpec.fromJson(JSONObject(spec.toJson().toString()))

    @Test fun `une rangee enregistree se relit a l'identique`() {
        val specs = listOf(
            RowSpec.Plex(PlexRowSpec("srv", "Serveur « été »", "3", "Films", "movie", PlexContent.RECENT)),
            RowSpec.YouTube(YouTubeContent.SUBSCRIPTIONS),
            RowSpec.YouTube(YouTubeContent.PLAYLIST, "PL123", "Musique / \"live\""),
            RowSpec.YouTube(YouTubeContent.LIKED, starred = true),
            RowSpec.Plex(PlexRowSpec("srv", "Serveur", "4", "Séries", "show", PlexContent.ALL), starred = true),
        )
        specs.forEach { assertEquals(it, roundTrip(it)) }
        assertEquals(specs.size, specs.distinctBy { it.id }.size)
    }

    @Test fun `une rangee inconnue est ignoree`() {
        assertNull(RowSpec.fromJson(JSONObject("""{"app":"netflix"}""")))
        assertNull(RowSpec.fromJson(JSONObject("""{"app":"youtube","content":"INCONNU"}""")))
    }

    @Test fun `cocher, decocher, deplacer`() {
        val s = OrderedSelection(listOf("a", "b", "c")) { it }
        s.toggle("b"); s.toggle("d")
        assertEquals(listOf("a", "c", "d"), s.selected.toList())
        assertEquals(0, s.move(1, -1))
        assertEquals(listOf("c", "a", "d"), s.selected.toList())
        assertEquals(0, s.move(0, -1)) // déjà en haut
    }
}
