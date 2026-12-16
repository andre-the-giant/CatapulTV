package com.catapultv.ui

import android.content.Context
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.catapultv.data.HomeRow
import com.catapultv.data.HomeRows
import com.catapultv.data.ItemOrigin
import com.catapultv.data.MediaItem
import com.catapultv.data.RowKind
import com.catapultv.data.RowState
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import kotlin.random.Random

/**
 * Le vrai accueil, avec des rangées factices, piloté par les touches de la télécommande.
 * Bug visé : remonter vers une rangée restée défilée à droite laissait la sélection sous le bas de l'écran, bloquée.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi")
class HomeNavigationTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var rowTop = 0 // place normale de la rangée sélectionnée

    @Before fun prepare() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        rule.activity.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putBoolean("onboarding_done", true).commit() // accueil guidé déjà fait
        rule.mainClock.autoAdvance = false
    }

    private fun openHome(rows: List<RowState> = listOf(row("Applis", RowKind.APPS), row("A"), row("B"), row("C", wide = true), row("D"))) {
        val homeRows = HomeRows(rule.activity, rows)
        rule.setContent { HomeScreen(homeRows = homeRows) }
        pause(3000)
        if (rows.first().row.kind == RowKind.HIGHLIGHTS) press(DOWN)
        rowTop = focused().second
        assertEquals("Applis0", focused().first)
    }

    @Test fun `haut, appuis lents, vers une rangee defilee a droite`() = backUpFromB(gap = 2500)
    @Test fun `haut, appuis rapides, vers une rangee defilee a droite`() = backUpFromB(gap = 650)
    @Test fun `haut, appuis tres rapides, vers une rangee defilee a droite`() = backUpFromB(gap = 150)

    @Test fun `haut vers les highlights, puis toute la navigation repond encore`() {
        openHome(listOf(row("H", RowKind.HIGHLIGHTS), row("Applis", RowKind.APPS), row("A"), row("B")))
        repeat(3) {
            press(UP)
            assertEquals("Regarder", focused().first)
            press(DOWN)
            assertEquals("Applis0" to rowTop, focused())
        }
        press(DOWN); press(DOWN)
        repeat(3) { press(UP) }
        assertEquals("Regarder", focused().first)
    }

    @Test fun `highlights, affiche a gauche, details et titre alignes, bouton a droite, reperes au centre`() {
        val poster = MediaItem("p", "Affiche", "2006 · 1 h 49", "Un résumé assez long ".repeat(12), "Acteurs")
        val items = listOf(poster, poster.copy(id = "v", title = "Vidéo", origin = ItemOrigin("test", wide = true)))
        val highlights = RowState(HomeRow("H", "H", "test.H", { offset, _ -> items.drop(offset) }, RowKind.HIGHLIGHTS))
        val screen = 960.dp
        openHome(listOf(highlights, row("Applis", RowKind.APPS), row("A")))
        val appsTop = rule.onNode(isFocused()).getUnclippedBoundsInRoot().top // rangée « Applis » sélectionnée
        press(UP)
        listOf("Affiche", "Vidéo").forEach { title -> // l'affiche, puis la miniature
            val image = rule.onNodeWithTag("highlight-poster").getUnclippedBoundsInRoot()
            val details = rule.onNodeWithTag("highlight-details").getUnclippedBoundsInRoot()
            val dots = rule.onNodeWithTag("highlight-dots").getUnclippedBoundsInRoot()
            val button = rule.onNode(isFocused()).getUnclippedBoundsInRoot()
            val app = rule.onNodeWithText("Applis0").getUnclippedBoundsInRoot()
            rule.onNodeWithText(title).assertExists()
            val heroTitle = rule.onNodeWithTag("title").getUnclippedBoundsInRoot()
            assertEquals("affiche tout à gauche", Safe.horizontal.value, image.left.value, 1f)
            assertEquals("titre aligné sur les détails", details.left.value, heroTitle.left.value, 1f)
            assertEquals("repères centrés", 480f, ((dots.left + dots.right) / 2).value, 1f)
            assertEquals("affiche et détails alignés en bas", image.bottom.value, details.bottom.value, 1f)
            assertTrue("détails collés à l'affiche", (details.left - image.right).value in 15f..25f)
            assertTrue("lignes courtes", details.right - details.left <= DetailsWidth + 1.dp)
            assertTrue("bouton à droite des détails", button.left > details.right)
            assertEquals("bouton tout à droite", (screen - Safe.horizontal).value, button.right.value, 1f)
            assertTrue("repères entre l'affiche et les applis", dots.top > image.bottom && dots.bottom < app.top)
            assertTrue("seul le haut des applis est visible", app.top < 520.dp && app.bottom > 540.dp)
            press(RIGHT)
        }
        press(DOWN)
        assertEquals(appsTop, rule.onNode(isFocused()).getUnclippedBoundsInRoot().top)
    }

    @Test fun `autres rangees, titre et details a gauche, titre au milieu de l'espace au-dessus`() {
        val long = MediaItem("a", "Film", "2006 · 1 h 49", "Un résumé assez long ".repeat(12), "Acteurs")
        val films = listOf(long, long.copy(id = "b", summary = "Court.")) // détails plus ou moins hauts
        val row = RowState(HomeRow("A", "A", "test.A", { offset, _ -> films.drop(offset) }))
        openHome(listOf(row("Applis", RowKind.APPS), row))
        press(DOWN); press(LEFT); press(RIGHT)
        films.forEach {
            val title = rule.onNodeWithTag("title").getUnclippedBoundsInRoot()
            val details = rule.onNodeWithTag("details").getUnclippedBoundsInRoot()
            assertEquals(Safe.horizontal.value, details.left.value, 1f)
            assertEquals(Safe.horizontal.value, title.left.value, 1f)
            assertTrue("lignes courtes", details.right - details.left <= DetailsWidth + 1.dp)
            assertEquals("autant au-dessus qu'au-dessous", title.top.value, (details.top - title.bottom).value, 1f)
            press(RIGHT)
        }
    }

    /** Touches au hasard (toujours les mêmes d'une fois à l'autre), avec des rangées lentes, vides ou en erreur. */
    @Test fun `touches au hasard, la selection reste visible et on peut toujours remonter`() {
        val seed = mutableIntStateOf(0)
        val rows = (0 until RANDOM_RUNS).map { randomRows(Random(it)) }
        rule.setContent { key(seed.intValue) { HomeScreen(homeRows = remember { HomeRows(rule.activity, rows[seed.intValue]) }) } }
        repeat(RANDOM_RUNS) { run ->
            val random = Random(run)
            seed.intValue = run
            pause(8000) // l'attente des highlights au lancement (6 s au plus)
            repeat(4) {
                repeat(12) {
                    val key = listOf(UP, DOWN, RIGHT, RIGHT, LEFT).random(random)
                    val gap = listOf(50L, 120L, 300L, 700L).random(random)
                    repeat(if (key == RIGHT) random.nextInt(1, 8) else 1) { press(key, gap) }
                }
                pause(2000)
                assertTrue("partie $run : sélection sous l'écran, ${focused()}", focused().second < SCREEN_LIMIT)
            }
            repeat(12) { press(UP, 600) }
            assertTrue("partie $run : impossible de remonter, ${focused()}", focused().second < TOP_BAR_LIMIT)
        }
    }

    private fun randomRows(random: Random): List<RowState> {
        fun delayMs() = listOf(20L, 300L, 1500L, 4000L, 9000L).random(random)
        return listOf(row("H", RowKind.HIGHLIGHTS, delayMs = delayMs()), row("Applis", RowKind.APPS)) + List(6) { i ->
            row("${'A' + i}", wide = random.nextBoolean(), delayMs = delayMs(),
                count = listOf(0, 3, 30, 30).random(random), fails = random.nextInt(5) == 0)
        }
    }

    @Test fun `haut en rafale depuis la derniere rangee`() {
        openHome()
        repeat(4) { press(DOWN); repeat(9) { press(RIGHT, 400) } }
        repeat(4) { press(UP, 50) }
        pause(2000)
        assertEquals("Applis0" to rowTop, focused())
    }

    private fun backUpFromB(gap: Long) {
        openHome()
        press(DOWN); repeat(9) { press(RIGHT, 400) }
        press(DOWN)
        repeat(2) { press(UP, gap) }
        pause(2000)
        assertEquals("Applis0" to rowTop, focused())
        press(DOWN) // et la navigation répond toujours
        assertEquals(rowTop, focused().second)
    }

    private fun row(
        name: String, kind: RowKind = RowKind.MEDIA, wide: Boolean = false,
        count: Int = 30, delayMs: Long = 0, fails: Boolean = false,
    ) = RowState(HomeRow(name, name, "test.$name", { offset, limit ->
        delay(delayMs)
        if (fails) error("source en panne")
        (offset until minOf(count, offset + limit)).map { MediaItem("$name-$it", "$name$it", "", "", "") }
    }, kind, wide))

    /** Élément sélectionné : son texte et sa hauteur à l'écran. */
    private fun focused(): Pair<String?, Int> {
        val node = rule.onNode(isFocused()).fetchSemanticsNode()
        return node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text to node.positionInRoot.y.toInt()
    }

    private fun press(code: Int, gap: Long = 900) {
        rule.runOnUiThread {
            rule.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            rule.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
        pause(gap)
    }

    private fun pause(ms: Long) = repeat((ms / 16).toInt()) {
        rule.mainClock.advanceTimeByFrame()
        ShadowLooper.idleMainLooper()
    }

    private companion object {
        const val UP = KeyEvent.KEYCODE_DPAD_UP
        const val DOWN = KeyEvent.KEYCODE_DPAD_DOWN
        const val RIGHT = KeyEvent.KEYCODE_DPAD_RIGHT
        const val LEFT = KeyEvent.KEYCODE_DPAD_LEFT
        const val RANDOM_RUNS = 25
        const val SCREEN_LIMIT = 880 // pixels : au-delà, seul le haut de la rangée est visible (écran de 1080)
        const val TOP_BAR_LIMIT = 200
    }
}
