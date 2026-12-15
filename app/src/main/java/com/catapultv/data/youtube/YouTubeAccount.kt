package com.catapultv.data.youtube

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.catapultv.BuildConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.IOException

/** Jeton refusé (accès retiré par l'utilisateur dans son compte Google) : il faut se reconnecter. */
class YouTubeAuthException(message: String) : IOException(message)

/** Code à saisir sur [url] pour connecter le compte, valable [expiresInSeconds]. */
data class GoogleDeviceCode(
    val deviceCode: String,
    val userCode: String,
    val url: String,
    val intervalSeconds: Int,
    val expiresInSeconds: Int,
)

/**
 * Une connexion au compte Google de l'utilisateur, façon « TV » (code à saisir sur google.com/device), pour un seul
 * accès [scope]. Jetons gardés sur la télé uniquement (préférences privées [prefsName]), renouvelés automatiquement.
 * YouTube et Drive sont deux connexions séparées : Google refuse de les accorder ensemble
 * (« scopes that cannot be requested together », vu le 2026-12-14).
 */
open class GoogleAccount(context: Context, prefsName: String, private val scope: String, private val label: String) {
    protected val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val mutex = Mutex()

    /** Identifiants Google présents dans la compilation (local.properties). Sans eux, ni YouTube ni Drive. */
    val configured: Boolean = BuildConfig.YOUTUBE_CLIENT_ID.isNotBlank() && BuildConfig.YOUTUBE_CLIENT_SECRET.isNotBlank()

    var connected by mutableStateOf(prefs.getString(KEY_REFRESH, null) != null)
        private set

    // --- Connexion par code ---

    suspend fun createDeviceCode(): GoogleDeviceCode {
        val o = Http.postForm(
            "https://oauth2.googleapis.com/device/code",
            mapOf("client_id" to BuildConfig.YOUTUBE_CLIENT_ID, "scope" to scope),
        ).json()
        return GoogleDeviceCode(
            deviceCode = o.getString("device_code"),
            userCode = o.getString("user_code"),
            url = o.optString("verification_url", "google.com/device"),
            intervalSeconds = o.optInt("interval", 5),
            expiresInSeconds = o.optInt("expires_in", 1800),
        )
    }

    /**
     * Attend que l'utilisateur ait saisi le code. Renvoie vrai une fois connecté,
     * faux si le code a expiré ou si l'utilisateur a refusé.
     */
    open suspend fun awaitLogin(code: GoogleDeviceCode): Boolean {
        val deadline = System.currentTimeMillis() + code.expiresInSeconds * 1000L
        var interval = code.intervalSeconds.coerceAtLeast(2)
        while (System.currentTimeMillis() < deadline) {
            delay(interval * 1000L)
            val response = try {
                Http.postForm(
                    TOKEN_URL,
                    mapOf(
                        "client_id" to BuildConfig.YOUTUBE_CLIENT_ID,
                        "client_secret" to BuildConfig.YOUTUBE_CLIENT_SECRET,
                        "device_code" to code.deviceCode,
                        "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                    ),
                    acceptErrors = true,
                ).json()
            } catch (e: IOException) {
                Log.w(TAG, "$label, connexion : ${e.message}")
                continue // réseau : on réessaie au prochain tour
            }
            when (response.optString("error")) {
                "" -> {
                    saveTokens(response)
                    connected = true
                    return true
                }
                "authorization_pending" -> Unit
                "slow_down" -> interval += 5
                else -> {
                    Log.w(TAG, "$label, connexion refusée : ${response.optString("error")}")
                    return false
                }
            }
        }
        return false
    }

    open fun disconnect() {
        prefs.edit().clear().apply()
        connected = false
    }

    // --- Jeton d'accès ---

    /** Jeton d'accès valide (renouvelé si besoin). Lève [YouTubeAuthException] si non connecté ou accès retiré. */
    suspend fun accessToken(): String = mutex.withLock {
        val current = prefs.getString(KEY_ACCESS, null)
        if (current != null && System.currentTimeMillis() < prefs.getLong(KEY_EXPIRY, 0)) return current
        val refresh = prefs.getString(KEY_REFRESH, null) ?: throw YouTubeAuthException("Compte $label non connecté")
        val response = Http.postForm(
            TOKEN_URL,
            mapOf(
                "client_id" to BuildConfig.YOUTUBE_CLIENT_ID,
                "client_secret" to BuildConfig.YOUTUBE_CLIENT_SECRET,
                "refresh_token" to refresh,
                "grant_type" to "refresh_token",
            ),
            acceptErrors = true,
        ).json()
        if (response.optString("error") == "invalid_grant") {
            disconnect()
            throw YouTubeAuthException("Accès $label retiré : reconnecte le compte dans les réglages")
        }
        if (response.has("error")) throw IOException("$label, jeton : ${response.optString("error")}")
        saveTokens(response)
        response.getString("access_token")
    }

    private fun saveTokens(o: JSONObject) {
        prefs.edit().apply {
            putString(KEY_ACCESS, o.getString("access_token"))
            // Une minute de marge avant l'expiration annoncée.
            putLong(KEY_EXPIRY, System.currentTimeMillis() + (o.optLong("expires_in", 3600) - 60) * 1000)
            o.optString("refresh_token").takeIf { it.isNotEmpty() }?.let { putString(KEY_REFRESH, it) }
        }.apply()
    }

    private companion object {
        const val TAG = "CatapulTV"
        const val TOKEN_URL = "https://oauth2.googleapis.com/token"
        const val KEY_ACCESS = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_EXPIRY = "expiry"
    }
}

/** Le compte YouTube, en lecture seule, avec le nom de sa chaîne. */
class YouTubeAccount(context: Context) :
    GoogleAccount(context, "youtube", "https://www.googleapis.com/auth/youtube.readonly", "YouTube") {

    /** Nom de la chaîne du compte connecté, pour l'afficher dans les réglages. */
    var accountName by mutableStateOf(prefs.getString(KEY_NAME, null))
        private set

    val api = YouTubeApi(::accessToken)

    override suspend fun awaitLogin(code: GoogleDeviceCode): Boolean {
        if (!super.awaitLogin(code)) return false
        accountName = runCatching { api.myChannelName() }.getOrNull()
        prefs.edit().putString(KEY_NAME, accountName).apply()
        return true
    }

    override fun disconnect() {
        super.disconnect()
        accountName = null
    }

    private companion object {
        const val KEY_NAME = "account_name"
    }
}

/** Google Drive, pour la sauvegarde des réglages : seulement les fichiers créés par CatapulTV. Facultatif. */
class DriveAccount(context: Context) :
    GoogleAccount(context, "drive", "https://www.googleapis.com/auth/drive.file", "Google Drive")
