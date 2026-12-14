package com.catapultv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.request.crossfade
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
            // Images : fondu à l'apparition.
            setSingletonImageLoaderFactory { context -> ImageLoader.Builder(context).crossfade(true).build() }
            CatapulTheme {
                HomeScreen()
            }
        }
    }
}
