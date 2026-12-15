package com.catapultv.data.sync

import com.catapultv.data.keepMissingApps
import com.catapultv.data.sync.SettingsGroup.APPS
import com.catapultv.data.sync.SettingsGroup.CITY
import com.catapultv.data.sync.SettingsGroup.ROWS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncRulesTest {
    private fun tv(id: String, saved: Long, vararg g: Pair<SettingsGroup, GroupState>, syncAll: Long = 0) =
        DeviceSettings(id, "Télé $id", saved, syncAll, mapOf(*g))
    private fun shared(v: String?, t: Long) = GroupState(v, t, true)
    private fun own(v: String?, t: Long) = GroupState(v, t, false)

    @Test fun `le fichier se relit a l'identique`() {
        val d = tv("a", 5, ROWS to shared("""[{"app":"youtube"}]""", 3), APPS to own(null, 0), CITY to own("", 4), syncAll = 2)
        assertEquals(d, DeviceSettings.parse(d.toJson().toString(2)))
    }

    @Test fun `un fichier abime est ignore`() {
        listOf("", "{}", "pas du json", """{"id":"a","groups":[]}""").forEach { assertNull(DeviceSettings.parse(it)) }
    }

    @Test fun `la version partagee la plus recente gagne`() {
        val mine = mapOf(ROWS to shared("r1", 10), CITY to shared("c9", 90))
        val others = listOf(tv("b", 1, ROWS to shared("r2", 20), CITY to shared("c1", 10)), tv("c", 1, ROWS to shared("r3", 15)))
        assertEquals(mapOf(ROWS to shared("r2", 20)), SyncRules.toAdopt(mine, others))
    }

    @Test fun `un groupe propre ne bouge pas et ne s'impose pas`() {
        assertTrue(SyncRules.toAdopt(mapOf(ROWS to own("r1", 1)), listOf(tv("b", 1, ROWS to shared("r2", 9)))).isEmpty())
        assertTrue(SyncRules.toAdopt(mapOf(ROWS to shared("r1", 1)), listOf(tv("b", 1, ROWS to own("r2", 9)))).isEmpty())
    }

    @Test fun `une valeur jamais reglee ne gagne jamais`() {
        assertTrue(SyncRules.toAdopt(mapOf(APPS to shared("a", 1)), listOf(tv("b", 1, APPS to shared(null, 9)))).isEmpty())
    }

    @Test fun `synchroniser toutes les teles, la decision la plus recente gagne`() {
        val asking = tv("b", 1, ROWS to shared("r", 9), APPS to shared("a", 9), syncAll = 9)
        val mine = mapOf(ROWS to own("r1", 1), APPS to own("a1", 1), CITY to own("c", 1))
        assertEquals(setOf(ROWS, APPS), SyncRules.toJoin(mine, mapOf(APPS to 5L), listOf(asking)))
        assertEquals(setOf(ROWS), SyncRules.toJoin(mine, mapOf(APPS to 10L), listOf(asking)))
        // Sans demande générale, partager un groupe ailleurs n'entraîne personne.
        assertTrue(SyncRules.toJoin(mine, emptyMap(), listOf(asking.copy(syncAll = 0))).isEmpty())
    }

    @Test fun `point de depart d'une reinstallation synchronisee`() {
        val old = tv("a", 100, ROWS to own("vieux", 1), CITY to own("on-69", 1))
        val recent = tv("b", 200, ROWS to own("récent", 2), APPS to own(null, 0))
        assertEquals(mapOf(ROWS to "récent", CITY to "on-69"), SyncRules.startingPoint(listOf(old, recent)))
        val common = tv("c", 50, ROWS to shared("commun", 1))
        assertEquals("commun", SyncRules.startingPoint(listOf(old, recent, common))[ROWS])
    }

    @Test fun `une sauvegarde vide n'est pas proposee`() {
        assertFalse(tv("a", 1, ROWS to own(null, 0), CITY to own("", 0)).isUseful)
        assertTrue(tv("a", 1, CITY to own("on-69", 1)).isUseful)
    }

    @Test fun `les applis absentes de cette tele restent en reserve`() {
        assertEquals(listOf("b", "x"), keepMissingApps(listOf("b"), listOf("a", "x", "b"), listOf("a", "b")))
    }
}
