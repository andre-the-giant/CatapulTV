package com.catapultv.data

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Les écrans de l'accueil guidé, dans l'ordre. Le choix des applis vient après Plex et YouTube : celles qu'on
 * vient d'y installer sont alors dans la liste.
 */
enum class OnboardingStep { HOME_KEY, PRIVACY, BACKUP, CITY, PLEX, YOUTUBE, APPS, END }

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

    /** Rouvert depuis les réglages (pas le premier lancement) : on peut alors en sortir avec Retour ou Home. */
    var reopened by mutableStateOf(false)
        private set

    /** Étape « ville » : ce qui a été tapé, et si l'on est sur l'écran de confirmation. */
    var cityQuery by mutableStateOf("")
    var confirmingCity by mutableStateOf(false)

    /** Étapes Plex et YouTube : l'appli manque, mais l'utilisateur a choisi de continuer sans l'installer. */
    var withoutApp by mutableStateOf(false)

    private var restored = false // réglages repris d'une sauvegarde : les applis sont déjà choisies

    val stepNumber: Int get() = step.ordinal + 1
    val stepCount: Int get() = OnboardingStep.entries.size

    fun next() {
        withoutApp = false
        if (step == OnboardingStep.YOUTUBE && restored) { step = OnboardingStep.END; return }
        OnboardingStep.entries.getOrNull(step.ordinal + 1)?.let { step = it } ?: finish()
    }

    /** Après l'étape Sauvegarde : réglages repris = ville et applis déjà faites, il ne reste que les comptes. */
    fun afterBackup(restored: Boolean) {
        this.restored = restored
        step = if (restored) OnboardingStep.PLEX else OnboardingStep.CITY
    }

    /** Retour. Vrai si l'on vient de sortir de l'accueil guidé (première étape, rouvert depuis les réglages). */
    fun back(): Boolean {
        if (step == OnboardingStep.CITY && confirmingCity) { confirmingCity = false; return false }
        if (withoutApp) { withoutApp = false; return false }
        if (step == OnboardingStep.END && restored) { step = OnboardingStep.YOUTUBE; return false }
        val previous = OnboardingStep.entries.getOrNull(step.ordinal - 1) ?: return leave()
        step = previous
        return false
    }

    /** Quitte l'accueil guidé s'il a été rouvert depuis les réglages ; au premier lancement, ne fait rien (faux). */
    fun leave(): Boolean {
        if (!active || !reopened) return false
        active = false
        reopened = false
        return true
    }

    fun finish() {
        active = false
        reopened = false
        prefs.edit().putBoolean(KEY_DONE, true).apply()
    }

    /** Revoir l'accueil guidé depuis le début (Réglages). */
    fun restart() {
        step = OnboardingStep.entries.first()
        confirmingCity = false
        withoutApp = false
        restored = false
        reopened = true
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
