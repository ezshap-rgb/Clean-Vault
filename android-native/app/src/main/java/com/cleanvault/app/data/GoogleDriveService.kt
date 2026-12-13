package com.cleanvault.app.data

import android.accounts.Account
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class DriveTokenResult(
    val token: String?,
    val hasFullDriveScope: Boolean = false,
    val recoveryIntent: Intent? = null,
    val errorMessage: String? = null
)

class GoogleDriveService(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val DRIVE_FULL_SCOPE = "oauth2:https://www.googleapis.com/auth/drive"
    private val DRIVE_FILE_SCOPE = "oauth2:https://www.googleapis.com/auth/drive.file"

    suspend fun getAccessTokenWithDetails(account: Account): DriveTokenResult = withContext(Dispatchers.IO) {
        try {
            val fullToken = GoogleAuthUtil.getToken(context, account, DRIVE_FULL_SCOPE)
            return@withContext DriveTokenResult(
                token = fullToken,
                hasFullDriveScope = true
            )
        } catch (e: UserRecoverableAuthException) {
            val recovery = e.intent
            val fallbackToken = try {
                GoogleAuthUtil.getToken(context, account, DRIVE_FILE_SCOPE)
            } catch (_: Exception) {
                null
            }
            return@withContext DriveTokenResult(
                token = fallbackToken,
                hasFullDriveScope = false,
                recoveryIntent = recovery,
                errorMessage = e.message
            )
        } catch (e: Exception) {
            val fallbackToken = try {
                GoogleAuthUtil.getToken(context, account, DRIVE_FILE_SCOPE)
            } catch (_: Exception) {
                null
            }
            return@withContext DriveTokenResult(
                token = fallbackToken,
                hasFullDriveScope = false,
                errorMessage = e.message
            )
        }
    }

    suspend fun getAccessToken(account: Account): String? = getAccessTokenWithDetails(account).token

    suspend fun findOrCreateAppFolder(token: String, targetOwnerEmail: String? = null): Result<String> = withContext(Dispatchers.IO) {
        try {
            // Search for existing folder named "Clean Filing" (either owned or shared with user)
            val query = "name = 'Clean Filing' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
            val searchUrl = "https://www.googleapis.com/drive/v3/files?q=${java.net.URLEncoder.encode(query, "UTF-8")}&fields=files(id,name,owners,createdTime)&orderBy=createdTime&supportsAllDrives=true&includeItemsFromAllDrives=true"

            val searchReq = Request.Builder()
                .url(searchUrl)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()

            val matchingFiles = mutableListOf<JSONObject>()
            httpClient.newCall(searchReq).execute().use { res ->
                val body = res.body?.string() ?: ""
                if (res.isSuccessful) {
                    val json = JSONObject(body)
                    val files = json.optJSONArray("files") ?: JSONArray()
                    for (i in 0 until files.length()) {
                        matchingFiles.add(files.getJSONObject(i))
                    }
                }
            }

            if (matchingFiles.isNotEmpty()) {
                // If a specific target owner email was requested, look for that folder
                if (!targetOwnerEmail.isNullOrBlank()) {
                    val target = targetOwnerEmail.trim().lowercase()
                    for (f in matchingFiles) {
                        val owners = f.optJSONArray("owners")
                        if (owners != null) {
                            for (j in 0 until owners.length()) {
                                val o = owners.getJSONObject(j)
                                val email = o.optString("emailAddress").trim().lowercase()
                                if (email == target) {
                                    return@withContext Result.success(f.getString("id"))
                                }
                            }
                        }
                    }
                    return@withContext Result.failure(Exception("Cabinet owned by '$targetOwnerEmail' not found. Please ensure they granted your email access."))
                }

                // If no specific owner requested, prefer a folder owned by the signed-in user, then earliest created
                val ownedByMe = matchingFiles.firstOrNull { f ->
                    val owners = f.optJSONArray("owners")
                    owners != null && (0 until owners.length()).any { j -> owners.getJSONObject(j).optBoolean("me", false) }
                }
                return@withContext Result.success((ownedByMe ?: matchingFiles.first()).getString("id"))
            }

            // If a specific owner was requested but no folder exists:
            if (!targetOwnerEmail.isNullOrBlank()) {
                return@withContext Result.failure(Exception("No Clean Filing cabinet found from '$targetOwnerEmail'. Please ensure they granted access."))
            }

            // Create new "Clean Filing" folder if not found
            val createUrl = "https://www.googleapis.com/drive/v3/files?supportsAllDrives=true"
            val metaJson = JSONObject().apply {
                put("name", "Clean Filing")
                put("mimeType", "application/vnd.google-apps.folder")
                put("description", "Clean Filing Document Storage")
            }

            val createReq = Request.Builder()
                .url(createUrl)
                .addHeader("Authorization", "Bearer $token")
                .post(metaJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            httpClient.newCall(createReq).execute().use { res ->
                val body = res.body?.string() ?: ""
                if (res.isSuccessful) {
                    val folderId = JSONObject(body).getString("id")
                    Result.success(folderId)
                } else {
                    Result.failure(Exception("Failed to create folder: $body"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadDocument(
        token: String,
        folderId: String,
        file: File,
        docName: String,
        notes: String,
        mimeType: String,
        docId: String,
        isPinned: Boolean,
        isTemporary: Boolean = false,
        isLocked: Boolean = false
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        try {
            val uploadUrl = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,webViewLink&supportsAllDrives=true"

            val ext = VaultRepository.extFromMimeOrPath(mimeType, file.name)
            val cleanBase = VaultRepository.sanitizeFileBaseName(docName.ifBlank { file.nameWithoutExtension }, ext)
            val resolvedTitle = docName.trim().ifBlank { cleanBase }
            val driveFileName = "$cleanBase.$ext"

            val metadata = JSONObject().apply {
                put("name", driveFileName)
                put("parents", JSONArray().put(folderId))
                put("description", notes)
                put("properties", JSONObject().apply {
                    put("docId", docId)
                    put("vaultName", resolvedTitle)
                    put("notes", notes)
                    put("isPinned", isPinned.toString())
                    put("isTemporary", isTemporary.toString())
                    put("isLocked", isLocked.toString())
                    put("origMimeType", mimeType)
                    put("client", "CleanFiling")
                })
            }

            val uploadMime = if (isLocked) "application/octet-stream" else mimeType
            val multipartBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "metadata",
                    null,
                    metadata.toString().toRequestBody("application/json; charset=UTF-8".toMediaType())
                )
                .addFormDataPart(
                    "file",
                    file.name,
                    file.asRequestBody(uploadMime.toMediaType())
                )
                .build()

            val req = Request.Builder()
                .url(uploadUrl)
                .addHeader("Authorization", "Bearer $token")
                .post(multipartBody)
                .build()

            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string() ?: ""
                if (res.isSuccessful) {
                    val json = JSONObject(body)
                    val id = json.getString("id")
                    val link = json.optString("webViewLink", "https://drive.google.com/file/d/$id/view")
                    Result.success(Pair(id, link))
                } else {
                    Result.failure(Exception("Upload failed: $body"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateFileContent(token: String, fileId: String, file: File, mimeType: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val url = "https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=media&supportsAllDrives=true"
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $token")
                .patch(file.asRequestBody(mimeType.toMediaType()))
                .build()

            httpClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    Result.success(true)
                } else {
                    val body = res.body?.string() ?: ""
                    Result.failure(Exception("Update failed: $body"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateFileProperties(token: String, fileId: String, name: String, properties: Map<String, String>): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val url = "https://www.googleapis.com/drive/v3/files/$fileId?fields=id,properties&supportsAllDrives=true"
            val json = JSONObject().apply {
                put("name", name)
                val propObj = JSONObject()
                properties.forEach { (k, v) -> propObj.put(k, v) }
                put("properties", propObj)
            }
            val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $token")
                .patch(body)
                .build()

            httpClient.newCall(req).execute().use { res ->
                if (res.isSuccessful) Result.success(true) else Result.failure(Exception("Property update failed: ${res.body?.string()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listDocuments(token: String, folderId: String): Result<List<JSONObject>> = withContext(Dispatchers.IO) {
        try {
            val query = "'$folderId' in parents and trashed = false and mimeType != 'application/vnd.google-apps.folder'"
            val url = "https://www.googleapis.com/drive/v3/files?q=${java.net.URLEncoder.encode(query, "UTF-8")}&fields=nextPageToken,files(id,name,mimeType,description,properties,webViewLink,createdTime,modifiedTime)&pageSize=200&supportsAllDrives=true&includeItemsFromAllDrives=true"
            val result = mutableListOf<JSONObject>()
            var pageToken = ""
            do {
                val pageUrl = if (pageToken.isEmpty()) url else
                    "$url&pageToken=${java.net.URLEncoder.encode(pageToken, "UTF-8")}"
                val request = Request.Builder()
                    .url(pageUrl)
                    .addHeader("Authorization", "Bearer $token")
                    .build()
                pageToken = httpClient.newCall(request).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    check(res.isSuccessful) { "Failed to list files: $body" }
                    val json = JSONObject(body)
                    val files = json.optJSONArray("files") ?: JSONArray()
                    for (i in 0 until files.length()) {
                        result.add(files.getJSONObject(i))
                    }
                    json.optString("nextPageToken")
                }
            } while (pageToken.isNotEmpty())
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadFile(token: String, fileId: String, destFile: File): Result<File> = withContext(Dispatchers.IO) {
        try {
            val url = "https://www.googleapis.com/drive/v3/files/$fileId?alt=media&supportsAllDrives=true"
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()

            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    return@withContext Result.failure(Exception("Download failed: HTTP ${res.code}"))
                }
                res.body?.byteStream()?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                }
                Result.success(destFile)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteFile(token: String, fileId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val url = "https://www.googleapis.com/drive/v3/files/$fileId?supportsAllDrives=true"
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $token")
                .delete()
                .build()

            httpClient.newCall(req).execute().use { res ->
                if (res.isSuccessful || res.code == 404) {
                    Result.success(true)
                } else {
                    Result.failure(Exception("Delete failed: HTTP ${res.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun shareFolder(token: String, folderId: String, email: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val url = "https://www.googleapis.com/drive/v3/files/$folderId/permissions?sendNotificationEmail=false&supportsAllDrives=true"
            val payload = JSONObject().apply {
                put("role", "writer")
                put("type", "user")
                put("emailAddress", email.trim())
            }
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (res.isSuccessful) {
                    Result.success(true)
                } else {
                    val errMsg = try {
                        JSONObject(body).optJSONObject("error")?.optString("message") ?: body
                    } catch (_: Exception) {
                        body
                    }
                    Result.failure(Exception(errMsg.ifBlank { "Could not share folder (HTTP ${res.code})" }))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

