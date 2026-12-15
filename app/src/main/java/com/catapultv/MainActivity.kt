package com.catapultv

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.request.crossfade
import com.catapultv.ui.CatapulTheme
import com.catapultv.ui.HomeScreen

class MainActivity : ComponentActivity() {
    /** Appuis sur Home depuis le lancement : le service relance alors l'activité, qui existe déjà. */
    private var homePresses by mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        homePresses++
    }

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
                // Un service d'accessibilité est actif (touche Home) : Compose recalcule alors tout l'arbre
                // d'accessibilité à chaque mouvement (≈ 40 % du temps). Personne n'utilise de lecteur d'écran
                // ici : la version optimisée n'expose rien. La version de test le garde, pour lire l'écran par adb.
                val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
                Box(if (debuggable) Modifier else Modifier.clearAndSetSemantics { }) {
                    HomeScreen(homePresses)
                }
            }
        }
    }
}
