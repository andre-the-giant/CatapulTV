package com.catapultv.data.sync

import com.catapultv.data.youtube.Http
import com.catapultv.data.youtube.enc
import com.catapultv.data.youtube.json
import org.json.JSONArray
import org.json.JSONObject

/** Un fichier de CatapulTV dans Drive. [modified] : date donnée par Drive, pour ne relire que ce qui a changé. */
data class DriveFile(val id: String, val deviceId: String, val modified: String)

/**
 * Les fichiers de CatapulTV dans le Drive de l'utilisateur : un dossier « CatapulTV », un petit fichier par télé.
 * Autorisation `drive.file` : l'appli ne voit que les fichiers qu'elle a créés. (Le dossier caché `drive.appdata`
 * est refusé par Google pour la connexion par code sur télé, vérifié le 2026-12-14.)
 */
class DriveFiles(private val token: suspend () -> String) {

    suspend fun list(): List<DriveFile> = search("appProperties has { key='$KIND' and value='settings' }").map {
        DriveFile(it.getString("id"), it.optJSONObject("appProperties")?.optString(DEVICE).orEmpty(), it.optString("modifiedTime"))
    }

    suspend fun read(file: DriveFile): String = Http.get("$API/${file.id}?alt=media", auth())

    /** Écrit le fichier de la télé [deviceId] ; le crée (et le dossier avec) s'il n'existe pas encore. */
    suspend fun write(existing: DriveFile?, deviceId: String, fileName: String, content: String) {
        val id = existing?.id ?: create(
            JSONObject().put("name", fileName).put("mimeType", JSON).put("parents", JSONArray().put(folder()))
                .put("appProperties", JSONObject().put(KIND, "settings").put(DEVICE, deviceId))
        )
        Http.send("PATCH", "$UPLOAD/$id?uploadType=media", auth() + ("Content-Type" to JSON), content)
    }

    private suspend fun folder(): String =
        search("appProperties has { key='$KIND' and value='folder' }").firstOrNull()?.getString("id") ?: create(
            JSONObject().put("name", "CatapulTV").put("mimeType", "application/vnd.google-apps.folder")
                .put("appProperties", JSONObject().put(KIND, "folder"))
        )

    private suspend fun create(metadata: JSONObject): String =
        Http.send("POST", "$API?fields=id", auth() + ("Content-Type" to JSON), metadata.toString()).json().getString("id")

    private suspend fun search(filter: String): List<JSONObject> {
        val q = "trashed = false and $filter".enc()
        val fields = "files(id,modifiedTime,appProperties)".enc()
        val files = Http.get("$API?q=$q&fields=$fields&orderBy=createdTime&pageSize=100", auth()).json().optJSONArray("files")
        return List(files?.length() ?: 0) { files!!.getJSONObject(it) }
    }

    private suspend fun auth() = mapOf("Authorization" to "Bearer ${token()}")

    private companion object {
        const val API = "https://www.googleapis.com/drive/v3/files"
        const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
        const val JSON = "application/json; charset=UTF-8"
        const val KIND = "catapultv"
        const val DEVICE = "device"
    }
}
