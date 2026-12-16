package com.catapultv.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

const val PLEX_PACKAGE = "com.plexapp.android"
const val YOUTUBE_PACKAGE = "com.google.android.youtube.tv"

/** L'appli est-elle sur cette télé, et activée (une appli préinstallée peut être désactivée) ? */
fun appInstalled(context: Context, packageName: String): Boolean =
    runCatching { context.packageManager.getApplicationInfo(packageName, 0).enabled }.getOrDefault(false)

/** Ouvre la fiche de l'appli dans le Play Store de la télé. Faux s'il n'y en a pas. */
fun openStore(context: Context, packageName: String): Boolean = runCatching {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")))
}.isSuccess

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

/**
 * Nouveau choix [chosen] + les applis de l'ancien choix absentes de cette télé : venues d'une autre télé par la
 * synchro, elles restent en réserve (sans tuile) au lieu d'être effacées partout.
 */
fun keepMissingApps(chosen: List<String>, previous: List<String>, installed: Collection<String>): List<String> =
    chosen + previous.filter { it !in installed && it !in chosen }

/** Choix des applis de la rangée « Applis », gardé sur la télé. */
class AppsStore(context: Context) {
    private val prefs = context.getSharedPreferences("apps", Context.MODE_PRIVATE)

    /** Texte enregistré tel quel (sauvegarde et synchro des réglages). */
    var raw: String?
        get() = prefs.getString(KEY_PACKAGES, null)
        set(value) = prefs.edit().putString(KEY_PACKAGES, value).apply()

    /** Paquets choisis, dans l'ordre. null = jamais choisis. */
    var packages: List<String>?
        get() = prefs.getString(KEY_PACKAGES, null)?.let { raw ->
            runCatching { JSONArray(raw).let { arr -> List(arr.length()) { arr.getString(it) } } }.getOrNull()
        }
        set(value) = prefs.edit().putString(KEY_PACKAGES, value?.let { JSONArray(it).toString() }).apply()

    /** Les applis à afficher : seulement celles que l'utilisateur a choisies (aucune par défaut). */
    fun chosen(installed: Collection<String>): List<String> =
        packages.orEmpty().filter { it in installed }

    companion object {
        private const val KEY_PACKAGES = "packages"
    }
}

/**
 * Image d'une appli : sa bannière TV (16:9) si elle en a une, sinon son icône ; [icon] : son icône carrée,
 * à bords francs (rangée « Applis »). [color] : couleur dominante, pour le fond de l'accueil (calculée à la première demande).
 */
class AppArt(
    val image: ImageBitmap,
    val ratio: Float,
    val isBanner: Boolean,
    private val bitmap: android.graphics.Bitmap,
    val icon: ImageBitmap,
    /** Symbole blanc sans fond pour la vitrine : logo de marque (Simple Icons), sinon symbole monochrome Android ; sinon null. */
    val glyph: ImageBitmap?,
) {
    val color: Color by lazy {
        val palette = Palette.from(bitmap).maximumColorCount(16).generate()
        val swatch = palette.vibrantSwatch ?: palette.darkVibrantSwatch ?: palette.dominantSwatch
        swatch?.let { Color(it.rgb) } ?: Color(0xFF1C1C24)
    }
}

/** Bannières et icônes déjà dessinées, par paquet (lues une seule fois : la télé est lente). Une appli absente n'est pas retenue : elle peut être installée ensuite. */
object AppArtCache {
    private val cache = HashMap<String, AppArt?>()

    fun get(context: Context, packageName: String): AppArt? {
        synchronized(cache) { if (packageName in cache) return cache[packageName] }
        val art = load(context, packageName)
        if (art != null) synchronized(cache) { cache[packageName] = art }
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
        val height = 320 // assez de pixels pour la vitrine (logo à la place du titre)
        val bitmap = drawable.toBitmap((height * w.toFloat() / h).toInt(), height)
        val appIcon = pm.getApplicationIcon(packageName)
        val icon = squareIcon(appIcon, ICON_PX)
        val glyph = BrandLogos.brand(packageName)?.let { BrandLogos.render(it, GLYPH_PX) } ?: monochrome(appIcon)
        AppArt(bitmap.asImageBitmap(), w.toFloat() / h, banner != null, bitmap, icon.asImageBitmap(), glyph?.asImageBitmap())
    }.getOrNull()

    private const val ICON_PX = 160
    private const val GLYPH_PX = 192

    /**
     * Logo de l'appli en grand pour la vitrine, à la place de l'image (la mire) : logo de marque ou symbole
     * monochrome, en blanc, centré dans une image aux proportions de l'emplacement (1000×562, transparente).
     * null si l'appli n'a ni l'un ni l'autre (son nom s'écrit alors à la place du titre). Préparé hors affichage.
     */
    fun bigLogo(context: Context, packageName: String): Bitmap? = runCatching {
        val size = 300
        val logo = BrandLogos.brand(packageName)?.let { BrandLogos.render(it, size) }
            ?: monochrome(context.packageManager.getApplicationIcon(packageName), size)
            ?: return null
        Bitmap.createBitmap(1000, 562, Bitmap.Config.ARGB_8888).also {
            // Centré dans l'espace libre entre la barre du haut et la rangée « Applis » : l'emplacement couvre les
            // 2/3 du haut de l'écran (562 px ici pour 360 dp), cet espace va de ~62 dp à ~332 dp, milieu ~197 dp.
            Canvas(it).drawBitmap(logo, (1000 - size) / 2f, 562f * 197f / 360f - size / 2f,
                android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply { alpha = 235 })
        }
    }.getOrNull()

    /** L'appli a-t-elle un logo pour la vitrine ([bigLogo]) ? Sinon son nom s'écrit à la place du titre. */
    fun hasLogo(context: Context, packageName: String): Boolean = get(context, packageName)?.glyph != null

    /**
     * Symbole monochrome de l'icône adaptative (icônes « à thème » d'Android 13), teinté en blanc ; null si l'appli
     * n'en fournit pas. Calque de 108 unités dont 72 visibles : agrandi de 1,5 et centré.
     */
    private fun monochrome(drawable: Drawable, px: Int = GLYPH_PX): Bitmap? {
        val layer = (drawable as? AdaptiveIconDrawable)?.monochrome?.mutate() ?: return null
        layer.colorFilter = android.graphics.PorterDuffColorFilter(android.graphics.Color.WHITE, android.graphics.PorterDuff.Mode.SRC_IN)
        return Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also {
            val inset = px / 4
            layer.setBounds(-inset, -inset, px + inset, px + inset)
            layer.draw(Canvas(it))
        }
    }

    /**
     * Icône carrée sans le masque arrondi du système : pour une icône adaptative, on dessine son fond et son
     * premier plan nus (calques de 108 unités dont 72 visibles : agrandis de 1,5 et centrés).
     */
    private fun squareIcon(drawable: Drawable, px: Int): Bitmap {
        if (drawable !is AdaptiveIconDrawable) return drawable.toBitmap(px, px)
        val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val inset = px / 4
        listOfNotNull(drawable.background, drawable.foreground).forEach {
            it.setBounds(-inset, -inset, px + inset, px + inset)
            it.draw(canvas)
        }
        return bitmap
    }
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
                    // Couleur de la marque si on la connaît (sauf les marques noires), sinon celle de la bannière.
                    color = BrandLogos.brand(pkg)?.color?.let { Color(it) }?.takeIf { it.luminance() > 0.03f }
                        ?: art?.color ?: Color(0xFF1C1C24),
                    appPackage = pkg,
                )
            }
        }
    }
}
