package com.catapultv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import com.catapultv.ui.CatapulTheme
import com.catapultv.ui.HomeScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // On est l'écran d'accueil : « Retour » ne doit pas fermer l'appli.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })
        setContent {
            CatapulTheme {
                HomeScreen()
            }
        }
    }
}
