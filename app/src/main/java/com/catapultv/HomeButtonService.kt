package com.catapultv

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.catapultv.data.BootSetting

/**
 * Touche Home, sans jamais modifier ni désactiver le paquet Google TV. Deux moyens, du meilleur au secours :
 * 1. la vraie touche est interceptée ([onKeyEvent]) : appui court = CatapulTV, appui long = panneau rapide de Google TV ;
 * 2. si l'accueil Google TV passe quand même au premier plan, on relance CatapulTV par-dessus.
 * Au démarrage de la télé, Android relance ce service : c'est lui qui ouvre CatapulTV ([BootSetting]).
 */
class HomeButtonService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastLaunch = 0L
    private var lastPanel = -PANEL_MS
    private var longPressDone = false

    private val longPress = Runnable {
        longPressDone = true
        openGoogleTvPanel()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // Connecté peu après l'allumage = démarrage de la télé ; plus tard = on vient d'activer le service.
        if (justBooted() && BootSetting(this).enabled) {
            Log.i(TAG, "Démarrage de la télé : ouverture de CatapulTV")
            openCatapulTV()
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                longPressDone = false
                handler.removeCallbacks(longPress)
                handler.postDelayed(longPress, LONG_PRESS_MS)
            }
            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(longPress)
                if (!longPressDone && !event.isCanceled) {
                    Log.i(TAG, "Touche Home interceptée")
                    openCatapulTV()
                }
            }
        }
        return true // Google TV ne voit pas la touche : son accueil ne s'affiche plus un instant
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (event.packageName?.toString() != GOOGLE_TV_HOME) return
        // Le panneau rapide appartient au même paquet que l'accueil : on ne le referme pas.
        if (event.className?.contains("dashboard", ignoreCase = true) == true) return
        if (SystemClock.elapsedRealtime() - lastPanel < PANEL_MS) return
        if (justBooted() && !BootSetting(this).enabled) return

        // L'accueil Google TV envoie souvent plusieurs événements d'affilée.
        if (SystemClock.elapsedRealtime() - lastLaunch < DEBOUNCE_MS) return
        openCatapulTV()
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacks(longPress)
        super.onDestroy()
    }

    private fun openCatapulTV() {
        lastLaunch = SystemClock.elapsedRealtime()
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
    }

    /**
     * Panneau rapide de Google TV (ce que fait l'appui long sur Home d'origine). Google TV interdit aux applis de
     * l'ouvrir elles-mêmes ; l'action « notifications » d'Android demande au système de le faire.
     */
    private fun openGoogleTvPanel() {
        lastPanel = SystemClock.elapsedRealtime()
        Log.i(TAG, "Appui long sur Home : panneau rapide, accepté = ${performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)}")
    }

    private fun justBooted() = SystemClock.elapsedRealtime() < BOOT_MS

    private companion object {
        const val TAG = "CatapulTV"
        const val GOOGLE_TV_HOME = "com.google.android.apps.tv.launcherx"
        const val DEBOUNCE_MS = 1_000L
        const val LONG_PRESS_MS = 500L
        const val PANEL_MS = 2_000L
        const val BOOT_MS = 180_000L
    }
}
