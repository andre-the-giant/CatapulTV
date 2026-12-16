package com.catapultv.ui

import android.content.Context
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.catapultv.data.HomeRow
import com.catapultv.data.HomeRows
import com.catapultv.data.MediaItem
import com.catapultv.data.RowKind
import com.catapultv.data.RowState
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * Le vrai accueil, avec des rangées factices, piloté par les touches de la télécommande.
 * Bug visé : remonter vers une rangée restée défilée à droite laissait la sélection sous le bas de l'écran, bloquée.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi")
class HomeNavigationTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var rowTop = 0 // place normale de la rangée sélectionnée

    @Before fun openHome() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        rule.activity.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putBoolean("onboarding_done", true).commit() // accueil guidé déjà fait
        val rows = HomeRows(rule.activity, listOf(row("Applis", RowKind.APPS), row("A"), row("B"), row("C", wide = true), row("D")))
        rule.mainClock.autoAdvance = false
        rule.setContent { HomeScreen(homeRows = rows) }
        pause(3000)
        rowTop = focused().second
        assertEquals("Applis0", focused().first)
    }

    @Test fun `haut, appuis lents, vers une rangee defilee a droite`() = backUpFromB(gap = 2500)
    @Test fun `haut, appuis rapides, vers une rangee defilee a droite`() = backUpFromB(gap = 650)
    @Test fun `haut, appuis tres rapides, vers une rangee defilee a droite`() = backUpFromB(gap = 150)

    @Test fun `haut en rafale depuis la derniere rangee`() {
        repeat(4) { press(DOWN); repeat(9) { press(RIGHT, 400) } }
        repeat(4) { press(UP, 50) }
        pause(2000)
        assertEquals("Applis0" to rowTop, focused())
    }

    private fun backUpFromB(gap: Long) {
        press(DOWN); repeat(9) { press(RIGHT, 400) }
        press(DOWN)
        repeat(2) { press(UP, gap) }
        pause(2000)
        assertEquals("Applis0" to rowTop, focused())
        press(DOWN) // et la navigation répond toujours
        assertEquals(rowTop, focused().second)
    }

    private fun row(name: String, kind: RowKind = RowKind.MEDIA, wide: Boolean = false) = RowState(HomeRow(name, name, "test.$name", { offset, limit ->
        if (offset >= 30) emptyList() else (offset until offset + limit).map { MediaItem("$name-$it", "$name$it", "", "", "") }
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
    }
}
