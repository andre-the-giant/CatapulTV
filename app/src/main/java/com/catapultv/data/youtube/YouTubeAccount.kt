package com.catapultv.data.youtube

import android.content.Context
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
 * Le compte Google de l'utilisateur, pour YouTube : connexion « TV » (code à saisir sur google.com/device),
 * jetons gardés sur la télé uniquement (préférences privées), jeton d'accès renouvelé automatiquement.
 * YouTube en lecture seule (youtube.readonly) ; Drive (drive.file : seulement les fichiers créés par CatapulTV)
 * uniquement si l'utilisateur demande la sauvegarde de ses réglages.
 */
class YouTubeAccount(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("youtube", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    /** Identifiants Google présents dans la compilation (local.properties). Sans eux, pas de YouTube. */
    val configured: Boolean = BuildConfig.YOUTUBE_CLIENT_ID.isNotBlank() && BuildConfig.YOUTUBE_CLIENT_SECRET.isNotBlank()

    var connected by mutableStateOf(prefs.getString(KEY_REFRESH, null) != null)
        private set

    /** Nom de la chaîne du compte connecté, pour l'afficher dans les réglages. */
    var accountName by mutableStateOf(prefs.getString(KEY_NAME, null))
        private set

    /** L'utilisateur a accordé l'accès à Drive (sauvegarde des réglages). */
    var driveGranted by mutableStateOf(DRIVE_SCOPE in prefs.getString(KEY_SCOPES, null).orEmpty())
        private set

    val api = YouTubeApi(::accessToken)

    // --- Connexion par code ---

    suspend fun createDeviceCode(withDrive: Boolean = false): GoogleDeviceCode {
        val o = Http.postForm(
            "https://oauth2.googleapis.com/device/code",
            mapOf("client_id" to BuildConfig.YOUTUBE_CLIENT_ID, "scope" to if (withDrive) "$SCOPE $DRIVE_SCOPE" else SCOPE),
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
    suspend fun awaitLogin(code: GoogleDeviceCode): Boolean {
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
                Log.w(TAG, "YouTube, connexion : ${e.message}")
                continue // réseau : on réessaie au prochain tour
            }
            when (response.optString("error")) {
                "" -> {
                    saveTokens(response)
                    // Ce que l'utilisateur a vraiment coché sur la page de Google.
                    val scopes = response.optString("scope")
                    prefs.edit().putString(KEY_SCOPES, scopes).apply()
                    driveGranted = DRIVE_SCOPE in scopes
                    connected = true
                    accountName = runCatching { api.myChannelName() }.getOrNull()
                    prefs.edit().putString(KEY_NAME, accountName).apply()
                    return true
                }
                "authorization_pending" -> Unit
                "slow_down" -> interval += 5
                else -> {
                    Log.w(TAG, "YouTube, connexion refusée : ${response.optString("error")}")
                    return false
                }
            }
        }
        return false
    }

    fun disconnect() {
        prefs.edit().clear().apply()
        connected = false
        driveGranted = false
        accountName = null
    }

    // --- Jeton d'accès ---

    /** Jeton d'accès valide (renouvelé si besoin). Lève [YouTubeAuthException] si non connecté ou accès retiré. */
    suspend fun accessToken(): String = mutex.withLock {
        val current = prefs.getString(KEY_ACCESS, null)
        if (current != null && System.currentTimeMillis() < prefs.getLong(KEY_EXPIRY, 0)) return current
        val refresh = prefs.getString(KEY_REFRESH, null) ?: throw YouTubeAuthException("Compte YouTube non connecté")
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
            throw YouTubeAuthException("Accès YouTube retiré : reconnecte le compte dans les réglages")
        }
        if (response.has("error")) throw IOException("YouTube, jeton : ${response.optString("error")}")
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
        const val SCOPE = "https://www.googleapis.com/auth/youtube.readonly"
        const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive.file"
        const val TOKEN_URL = "https://oauth2.googleapis.com/token"
        const val KEY_ACCESS = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_EXPIRY = "expiry"
        const val KEY_SCOPES = "scopes"
        const val KEY_NAME = "account_name"
    }
}
