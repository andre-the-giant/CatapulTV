package com.catapultv.data

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Les écrans de l'accueil guidé, dans l'ordre. */
enum class OnboardingStep { HOME_KEY, PRIVACY, BACKUP, CITY, APPS, PLEX, YOUTUBE, END }

/**
 * Accueil guidé du premier lancement : un écran par étape. Une fois terminé, CatapulTV ouvre directement
 * l'accueil ; on peut le revoir depuis Réglages > Accueil guidé.
 */
class OnboardingState(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Vrai tant que l'accueil guidé n'a pas été terminé : il s'affiche à la place de l'accueil. */
    var active by mutableStateOf(!prefs.getBoolean(KEY_DONE, false))
        private set

    var step by mutableStateOf(OnboardingStep.entries.first())
        private set

    /** Étape « ville » : ce qui a été tapé, et si l'on est sur l'écran de confirmation. */
    var cityQuery by mutableStateOf("")
    var confirmingCity by mutableStateOf(false)

    val stepNumber: Int get() = step.ordinal + 1
    val stepCount: Int get() = OnboardingStep.entries.size

    fun next() {
        OnboardingStep.entries.getOrNull(step.ordinal + 1)?.let { step = it } ?: finish()
    }

    /** Après l'étape Sauvegarde : réglages repris = ville et applis déjà faites, il ne reste que les comptes. */
    fun afterBackup(restored: Boolean) {
        step = if (restored) OnboardingStep.PLEX else OnboardingStep.CITY
    }

    fun back() {
        if (step == OnboardingStep.CITY && confirmingCity) { confirmingCity = false; return }
        OnboardingStep.entries.getOrNull(step.ordinal - 1)?.let { step = it }
    }

    fun finish() {
        active = false
        prefs.edit().putBoolean(KEY_DONE, true).apply()
    }

    /** Revoir l'accueil guidé depuis le début (Réglages). */
    fun restart() {
        step = OnboardingStep.entries.first()
        confirmingCity = false
        active = true
    }

    private companion object {
        const val KEY_DONE = "onboarding_done"
    }
}

/** Le service d'accessibilité de CatapulTV (touche Home) est-il activé ? */
fun homeServiceEnabled(context: Context): Boolean =
    Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        .orEmpty().split(':').any { it.startsWith("${context.packageName}/") }
