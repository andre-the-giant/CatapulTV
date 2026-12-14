package com.catapultv.data

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** Une appli installée qu'on peut lancer. */
data class AppInfo(val packageName: String, val label: String)

/** Les applis installées et lançables (télé d'abord, puis les autres), triées par nom, sans CatapulTV. */
fun installedApps(context: Context): List<AppInfo> {
    val pm = context.packageManager
    val found = LinkedHashMap<String, AppInfo>()
    for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0).forEach { info ->
            val pkg = info.activityInfo.packageName
            if (pkg != context.packageName && pkg !in found) {
                found[pkg] = AppInfo(pkg, info.loadLabel(pm).toString())
            }
        }
    }
    return found.values.sortedBy { it.label.lowercase() }
}

/** Choix des applis de la rangée « Applis », gardé sur la télé. */
class AppsStore(context: Context) {
    private val prefs = context.getSharedPreferences("apps", Context.MODE_PRIVATE)

    /** Paquets choisis, dans l'ordre. null = jamais choisis (on propose [DEFAULTS] installées). */
    var packages: List<String>?
        get() = prefs.getString(KEY_PACKAGES, null)?.let { raw ->
            runCatching { JSONArray(raw).let { arr -> List(arr.length()) { arr.getString(it) } } }.getOrNull()
        }
        set(value) = prefs.edit().putString(KEY_PACKAGES, value?.let { JSONArray(it).toString() }).apply()

    /** Les applis à afficher : le choix enregistré, sinon les applis connues installées. */
    fun packagesOrDefault(installed: Collection<String>): List<String> =
        packages ?: DEFAULTS.filter { it in installed }

    companion object {
        private const val KEY_PACKAGES = "packages"

        /** Proposées tant que rien n'a été choisi, si elles sont installées. */
        val DEFAULTS = listOf(
            "com.netflix.ninja",                       // Netflix
            "com.amazon.amazonvideo.livingroom",       // Prime Video
            "com.disney.disneyplus",                   // Disney+
            "ca.bellmedia.cravetv",                    // Crave
            "com.apple.atve.androidtv.appletv",        // Apple TV
            "com.google.android.youtube.tv",           // YouTube
            "com.plexapp.android",                     // Plex
            "com.spotify.tv.android",                  // Spotify
        )
    }
}

/**
 * Image d'une appli : sa bannière TV (16:9) si elle en a une, sinon son icône.
 * [color] : couleur dominante, pour le fond de l'accueil (calculée à la première demande).
 */
class AppArt(val image: ImageBitmap, val ratio: Float, val isBanner: Boolean, private val bitmap: android.graphics.Bitmap) {
    val color: Color by lazy {
        val palette = Palette.from(bitmap).maximumColorCount(16).generate()
        val swatch = palette.vibrantSwatch ?: palette.darkVibrantSwatch ?: palette.dominantSwatch
        swatch?.let { Color(it.rgb) } ?: Color(0xFF1C1C24)
    }
}

/** Bannières et icônes déjà dessinées, par paquet (lues une seule fois : la télé est lente). */
object AppArtCache {
    private val cache = HashMap<String, AppArt?>()

    fun get(context: Context, packageName: String): AppArt? {
        synchronized(cache) { if (packageName in cache) return cache[packageName] }
        val art = load(context, packageName)
        synchronized(cache) { cache[packageName] = art }
        return art
    }

    private fun load(context: Context, packageName: String): AppArt? = runCatching {
        val pm = context.packageManager
        // Bannière de l'activité télé, puis celle de l'appli, sinon l'icône.
        val banner: Drawable? = pm.getLeanbackLaunchIntentForPackage(packageName)?.let { pm.getActivityBanner(it) }
            ?: pm.getApplicationBanner(packageName)
        val drawable = banner ?: pm.getApplicationIcon(packageName)
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: 320
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: 180
        val height = 240 // assez de pixels pour les tuiles
        val bitmap = drawable.toBitmap((height * w.toFloat() / h).toInt(), height)
        AppArt(bitmap.asImageBitmap(), w.toFloat() / h, banner != null, bitmap)
    }.getOrNull()
}

/** La rangée « Applis » : une tuile par appli choisie (toutes d'un coup, pas de pages). */
class AppsSource(private val context: Context, private val packages: List<String>) : RowSource {
    override suspend fun loadPage(offset: Int, limit: Int): List<MediaItem> {
        if (offset > 0) return emptyList()
        return withContext(Dispatchers.Default) {
            val labels = installedApps(context).associate { it.packageName to it.label }
            packages.mapNotNull { pkg ->
                val label = labels[pkg] ?: return@mapNotNull null // désinstallée depuis
                val art = AppArtCache.get(context, pkg) // préparée ici, pas pendant l'affichage
                MediaItem(
                    id = "app:$pkg",
                    title = label,
                    meta = "Application",
                    summary = "Appuie sur OK pour ouvrir $label.",
                    credits = "",
                    color = art?.color ?: Color(0xFF1C1C24),
                    appPackage = pkg,
                )
            }
        }
    }
}
