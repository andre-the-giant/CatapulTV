package com.catapultv

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

/**
 * Touche Home : sur cette télé, Home ouvre toujours l'accueil Google TV.
 * Dès que celui-ci passe au premier plan, on relance CatapulTV.
 * Le paquet Google TV n'est jamais modifié ni désactivé.
 */
class HomeButtonService : AccessibilityService() {

    private var lastLaunch = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (event.packageName?.toString() != GOOGLE_TV_HOME) return

        // L'accueil Google TV envoie souvent plusieurs événements d'affilée.
        val now = SystemClock.elapsedRealtime()
        if (now - lastLaunch < DEBOUNCE_MS) return
        lastLaunch = now

        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
    }

    override fun onInterrupt() = Unit

    private companion object {
        const val GOOGLE_TV_HOME = "com.google.android.apps.tv.launcherx"
        const val DEBOUNCE_MS = 1000L
    }
}
