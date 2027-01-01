package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkName: String,
    val downloadUrl: String,
    val releaseNotes: String,
    val sha256: String,
    val sizeBytes: Long,
    val isApiAsset: Boolean
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersionName: String, val currentVersionCode: Int) : UpdateState
    data class UpdateAvailable(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float, val downloadedBytes: Long, val totalBytes: Long) : UpdateState
    data class ReadyToInstall(val info: UpdateInfo, val apkFile: File) : UpdateState
    data object PrivateRepoNeedsToken : UpdateState
    data class Error(val message: String) : UpdateState
}

object AppUpdateManager {
    const val REPO_SLUG = "aungko00/ClearRec"
    const val RELEASES_PAGE_URL = "https://github.com/$REPO_SLUG/releases/tag/latest"
    private const val PUBLIC_VERSION_URL = "https://github.com/$REPO_SLUG/releases/download/latest/version.json"
    private const val API_LATEST_RELEASE_URL = "https://api.github.com/repos/$REPO_SLUG/releases/tags/latest"
    private const val TIMEOUT_MS = 15_000
    private const val MAX_JSON_BYTES = 512 * 1024

    suspend fun checkForUpdate(token: String): UpdateState = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        runCatching {
            val info = if (cleanToken.isNotEmpty()) {
                fetchFromGitHubApi(cleanToken)
            } else {
                fetchFromPublicRelease()
            } ?: return@withContext UpdateState.PrivateRepoNeedsToken

            if (info.versionCode > BuildConfig.VERSION_CODE) {
                UpdateState.UpdateAvailable(info)
            } else {
                UpdateState.UpToDate(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
            }
        }.getOrElse { err ->
            val msg = err.localizedMessage?.takeIf { it.isNotBlank() } ?: "Could not check for updates"
            UpdateState.Error(msg)
        }
    }

    private fun fetchFromPublicRelease(): UpdateInfo? {
        val conn = openConnection(PUBLIC_VERSION_URL, token = "", accept = "application/json")
        return try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN) {
                return null
            }
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            val body = readBoundedText(conn)
            parseVersionJson(JSONObject(body), isApiAsset = false, fallbackApkUrl = null)
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchFromGitHubApi(token: String): UpdateInfo? {
        val conn = openConnection(API_LATEST_RELEASE_URL, token = token, accept = "application/vnd.github+json")
        return try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN) {
                return null
            }
            if (code !in 200..299) {
                throw IllegalStateException("GitHub API HTTP $code")
            }
            val release = JSONObject(readBoundedText(conn))
            val assets = release.optJSONArray("assets") ?: return null

            var versionJsonAssetUrl: String? = null
            var apkAssetUrl: String? = null
            var apkAssetName = "ClearRec-debug.apk"
            var apkAssetSize = 0L

            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                val apiUrl = asset.optString("url")
                if (name == "version.json" && apiUrl.startsWith("https://")) {
                    versionJsonAssetUrl = apiUrl
                } else if (name.endsWith(".apk", ignoreCase = true) && apiUrl.startsWith("https://")) {
                    apkAssetUrl = apiUrl
                    apkAssetName = name
                    apkAssetSize = asset.optLong("size", 0L)
                }
            }

            if (versionJsonAssetUrl != null) {
                val vConn = openConnection(versionJsonAssetUrl, token = token, accept = "application/octet-stream")
                try {
                    if (vConn.responseCode in 200..299) {
                        val json = JSONObject(readBoundedText(vConn))
                        return parseVersionJson(
                            json = json,
                            isApiAsset = apkAssetUrl != null,
                            fallbackApkUrl = apkAssetUrl
                        ).copy(
                            downloadUrl = apkAssetUrl ?: json.optString("apkUrl"),
                            apkName = if (apkAssetUrl != null) apkAssetName else json.optString("apkName", apkAssetName),
                            sizeBytes = if (apkAssetSize > 0L) apkAssetSize else json.optLong("sizeBytes", 0L)
                        )
                    }
                } finally {
                    vConn.disconnect()
                }
            }

            if (apkAssetUrl != null) {
                val releaseTitle = release.optString("name", "Latest")
                val releaseBody = release.optString("body", "")
                val parsedCode = Regex("versionCode\\s+(\\d+)").find(releaseBody)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: (BuildConfig.VERSION_CODE + 1)
                return UpdateInfo(
                    versionCode = parsedCode,
                    versionName = releaseTitle.removePrefix("ClearRec ").ifBlank { "latest" },
                    apkName = apkAssetName,
                    downloadUrl = apkAssetUrl,
                    releaseNotes = releaseBody,
                    sha256 = "",
                    sizeBytes = apkAssetSize,
                    isApiAsset = true
                )
            }
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun parseVersionJson(
        json: JSONObject,
        isApiAsset: Boolean,
        fallbackApkUrl: String?
    ): UpdateInfo {
        val rawUrl = json.optString("apkUrl").ifBlank { fallbackApkUrl.orEmpty() }
        require(rawUrl.startsWith("https://")) { "Invalid update URL" }
        return UpdateInfo(
            versionCode = json.optInt("versionCode", 0),
            versionName = json.optString("versionName", "1.0"),
            apkName = json.optString("apkName", "ClearRec-debug.apk"),
            downloadUrl = rawUrl,
            releaseNotes = json.optString("releaseNotes", ""),
            sha256 = json.optString("sha256", "").trim().lowercase(),
            sizeBytes = json.optLong("sizeBytes", 0L),
            isApiAsset = isApiAsset
        )
    }

    suspend fun downloadApk(
        context: Context,
        info: UpdateInfo,
        token: String,
        onProgress: (progress: Float, downloaded: Long, total: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(info.downloadUrl.startsWith("https://")) { "Only HTTPS downloads are allowed" }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Remove older cached APK files before downloading
            dir.listFiles()?.forEach { if (it.isFile) it.delete() }
            val target = File(dir, "ClearRec-update.apk")
            val temp = File(dir, "ClearRec-update.apk.part")

            val accept = if (info.isApiAsset) "application/octet-stream" else "application/vnd.android.package-archive,*/*"
            val conn = openFollowRedirect(info.downloadUrl, token.trim(), accept)
            try {
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException("Download failed (HTTP ${conn.responseCode})")
                }
                val total = conn.contentLengthLong.takeIf { it > 0L } ?: info.sizeBytes
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                val buf = ByteArray(16 * 1024)
                BufferedInputStream(conn.inputStream).use { input ->
                    FileOutputStream(temp).use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            downloaded += read
                            val p = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                            onProgress(p, downloaded, total)
                        }
                        output.fd.sync()
                    }
                }

                if (info.sha256.isNotEmpty()) {
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actual.equals(info.sha256, ignoreCase = true)) {
                        temp.delete()
                        throw SecurityException("APK checksum mismatch — download corrupted, please retry")
                    }
                }

                if (target.exists()) target.delete()
                check(temp.renameTo(target)) { "Could not save downloaded APK" }
                target
            } catch (t: Throwable) {
                temp.delete()
                throw t
            } finally {
                conn.disconnect()
            }
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
            context.safeStartActivity(intent)
        }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        if (!canInstallPackages(context)) {
            openInstallPermissionSettings(context)
            return false
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.safeStartActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun openConnection(urlStr: String, token: String, accept: String): HttpURLConnection {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", accept)
            setRequestProperty("User-Agent", "ClearRec-Android/${BuildConfig.VERSION_NAME}")
            if (token.isNotEmpty()) {
                setRequestProperty("Authorization", "Bearer $token")
            }
        }
        return conn
    }

    /**
     * GitHub API asset downloads respond with HTTP 302 to S3 presigned URLs.
     * Strip the Authorization header when redirecting to a different host so tokens are never leaked.
     */
    private fun openFollowRedirect(startUrl: String, token: String, accept: String): HttpURLConnection {
        var currentUrl = startUrl
        var sendAuth = token.isNotEmpty()
        repeat(5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "ClearRec-Android/${BuildConfig.VERSION_NAME}")
                if (sendAuth && token.isNotEmpty()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 || code == 308
            ) {
                val loc = conn.getHeaderField("Location")
                val oldHost = URL(currentUrl).host
                conn.disconnect()
                if (loc.isNullOrBlank() || !loc.startsWith("https://")) {
                    throw IllegalStateException("Invalid redirect URL")
                }
                val newHost = URL(loc).host
                if (!newHost.equals(oldHost, ignoreCase = true)) {
                    sendAuth = false
                }
                currentUrl = loc
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun readBoundedText(conn: HttpURLConnection): String {
        conn.inputStream.bufferedReader().use { reader ->
            val sb = StringBuilder()
            val buf = CharArray(4096)
            while (sb.length < MAX_JSON_BYTES) {
                val n = reader.read(buf)
                if (n <= 0) break
                sb.append(buf, 0, n)
            }
            return sb.toString()
        }
    }
}
