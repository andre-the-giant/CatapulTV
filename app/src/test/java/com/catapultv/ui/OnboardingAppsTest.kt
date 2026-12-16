package com.catapultv.ui

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.assert
import androidx.test.platform.app.InstrumentationRegistry
import com.catapultv.data.CityStore
import com.catapultv.data.HomeRows
import com.catapultv.data.OnboardingState
import com.catapultv.data.OnboardingStep
import com.catapultv.data.PLEX_PACKAGE
import com.catapultv.data.sync.SettingsSync
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Accueil guidé : on propose d'installer l'appli (Plex, YouTube) avant de jumeler son compte. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-television-xhdpi")
class OnboardingAppsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var state: OnboardingState

    @Before fun prepare() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        rule.mainClock.autoAdvance = false
        state = OnboardingState(rule.activity)
        while (state.step != OnboardingStep.PLEX) state.next()
    }

    @Test fun `appli absente, on propose de l'installer, puis le compte des qu'elle est la`() {
        open()
        assertFocused("Installer Plex")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("market://details?id=$PLEX_PACKAGE", shadowOf(rule.activity).nextStartedActivity.dataString)
        assertFocused("Installer Plex") // rien ne change tant que l'installation n'est pas finie

        install(PLEX_PACKAGE)
        pause(2000)
        assertFocused("Jumeler mon compte Plex")
    }

    @Test fun `appli absente, on peut continuer sans, et Retour ramene a l'installation`() {
        open()
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertFocused("Jumeler mon compte Plex")
        press(KeyEvent.KEYCODE_BACK)
        assertFocused("Installer Plex")
        assertEquals(OnboardingStep.PLEX, state.step)
    }

    @Test fun `appli deja installee, le compte tout de suite`() {
        install(PLEX_PACKAGE)
        open()
        assertFocused("Jumeler mon compte Plex")
    }

    @Test fun `le choix des applis vient apres les comptes, sauf reglages repris d'une sauvegarde`() {
        state.next(); assertEquals(OnboardingStep.YOUTUBE, state.step)
        state.next(); assertEquals(OnboardingStep.APPS, state.step)
        state.next(); assertEquals(OnboardingStep.END, state.step)

        state.afterBackup(restored = true)
        assertEquals(OnboardingStep.PLEX, state.step)
        state.next(); state.next()
        assertEquals(OnboardingStep.END, state.step)
        state.back()
        assertEquals(OnboardingStep.YOUTUBE, state.step)
    }

    private fun open() {
        val homeRows = HomeRows(rule.activity, emptyList())
        val city = CityStore(rule.activity)
        val sync = SettingsSync(rule.activity, homeRows, city)
        rule.setContent { OnboardingScreen(state, homeRows, city, sync, launch = {}, onLeave = {}) }
        pause(1500)
    }

    private fun install(packageName: String) = shadowOf(rule.activity.packageManager).installPackage(PackageInfo().apply {
        this.packageName = packageName
        applicationInfo = ApplicationInfo().apply { this.packageName = packageName; enabled = true }
    })

    private fun assertFocused(button: String) {
        rule.onNode(isFocused()).assert(hasText(button) or hasAnyDescendant(hasText(button)))
    }

    private fun press(code: Int) {
        rule.runOnUiThread {
            rule.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            rule.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
        pause(900)
    }

    private fun pause(ms: Long) = repeat((ms / 16).toInt()) {
        rule.mainClock.advanceTimeByFrame()
        ShadowLooper.idleMainLooper()
    }
}
