package com.catapultv.data

import android.content.Context

/** Réglage « Ouvrir au démarrage » : CatapulTV s'affiche quand la télé démarre (oui par défaut). Propre à cette télé. */
class BootSetting(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY, true)
        set(value) = prefs.edit().putBoolean(KEY, value).apply()

    private companion object {
        const val KEY = "open_on_boot"
    }
}
