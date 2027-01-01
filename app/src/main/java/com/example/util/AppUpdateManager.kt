package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
    val sizeBytes: Long
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersionName: String, val currentVersionCode: Int) : UpdateState
    data class UpdateAvailable(val info: UpdateInfo) : UpdateState
    data class Downloading(
        val info: UpdateInfo,
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateState
    data class ReadyToInstall(
        val info: UpdateInfo,
        val apkFile: File,
        val signatureMismatch: Boolean = false
    ) : UpdateState
    data object NoReleaseYet : UpdateState
    data class Error(val message: String) : UpdateState
}

/**
 * Public GitHub Releases in-app updater for aungko00/ClearRec (no token required).
 * 1. Primary check fetches version.json directly from the latest release (avoids API rate limits).
 * 2. Fallback queries the public GitHub Releases REST API so tagged releases also work seamlessly.
 */
object AppUpdateManager {
    const val REPO_SLUG = "aungko00/ClearRec"
    const val RELEASES_PAGE_URL = "https://github.com/$REPO_SLUG/releases"
    private const val PUBLIC_VERSION_URL = "https://github.com/$REPO_SLUG/releases/download/latest/version.json"
    private const val API_LATEST_URL = "https://api.github.com/repos/$REPO_SLUG/releases/latest"
    private const val API_TAG_LATEST_URL = "https://api.github.com/repos/$REPO_SLUG/releases/tags/latest"
    private const val TIMEOUT_MS = 15_000
    private const val MAX_JSON_BYTES = 512 * 1024

    suspend fun checkForUpdate(): UpdateState = withContext(Dispatchers.IO) {
        runCatching {
            val info = fetchPublicVersionJson()
                ?: fetchFromReleasesApi(API_LATEST_URL)
                ?: fetchFromReleasesApi(API_TAG_LATEST_URL)
                ?: return@withContext UpdateState.NoReleaseYet

            if (isNewerVersion(info)) {
                UpdateState.UpdateAvailable(info)
            } else {
                UpdateState.UpToDate(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
            }
        }.getOrElse { err ->
            val msg = err.localizedMessage?.takeIf { it.isNotBlank() } ?: "Network error"
            UpdateState.Error(msg)
        }
    }

    private fun isNewerVersion(remote: UpdateInfo): Boolean {
        if (remote.versionCode > 0) {
            return remote.versionCode > BuildConfig.VERSION_CODE
        }
        return compareSemVer(remote.versionName, BuildConfig.VERSION_NAME) > 0
    }

    private fun compareSemVer(a: String, b: String): Int {
        val partsA = a.trim().removePrefix("v").removePrefix("V").split(".").map { it.toIntOrNull() ?: 0 }
        val partsB = b.trim().removePrefix("v").removePrefix("V").split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    private fun fetchPublicVersionJson(): UpdateInfo? {
        val urlWithCacheBust = "$PUBLIC_VERSION_URL?t=${System.currentTimeMillis()}"
        val conn = openConnection(urlWithCacheBust, accept = "application/json")
        return try {
            val code = conn.responseCode
            if (code !in 200..299) return null
            val body = readBoundedText(conn)
            parseVersionJson(JSONObject(body), fallbackApkUrl = null)
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchFromReleasesApi(apiUrl: String): UpdateInfo? {
        val conn = openConnection(apiUrl, accept = "application/vnd.github+json")
        return try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (code !in 200..299) return null
            val release = JSONObject(readBoundedText(conn))
            val assets = release.optJSONArray("assets") ?: return null

            var versionJsonDownloadUrl: String? = null
            var apkDownloadUrl: String? = null
            var apkName = "ClearRec-debug.apk"
            var apkSize = 0L

            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                val browserUrl = asset.optString("browser_download_url")
                if (!browserUrl.startsWith("https://")) continue
                if (name == "version.json") {
                    versionJsonDownloadUrl = browserUrl
                } else if (name.endsWith(".apk", ignoreCase = true) && apkDownloadUrl == null) {
                    apkDownloadUrl = browserUrl
                    apkName = name
                    apkSize = asset.optLong("size", 0L)
                }
            }

            if (versionJsonDownloadUrl != null) {
                val vConn = openConnection(versionJsonDownloadUrl, accept = "application/json")
                try {
                    if (vConn.responseCode in 200..299) {
                        val json = JSONObject(readBoundedText(vConn))
                        return parseVersionJson(json, fallbackApkUrl = apkDownloadUrl).copy(
                            downloadUrl = apkDownloadUrl ?: json.optString("apkUrl"),
                            apkName = if (apkDownloadUrl != null) apkName else json.optString("apkName", apkName),
                            sizeBytes = if (apkSize > 0L) apkSize else json.optLong("sizeBytes", 0L)
                        )
                    }
                } finally {
                    vConn.disconnect()
                }
            }

            if (apkDownloadUrl != null) {
                val tagName = release.optString("tag_name", "").removePrefix("v").removePrefix("V")
                val title = release.optString("name", "").removePrefix("ClearRec ").trim()
                val body = release.optString("body", "")
                val parsedCode = Regex("versionCode\\s+(\\d+)").find(body)
                    ?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val verName = when {
                    title.startsWith("v", ignoreCase = true) -> title.drop(1)
                    title.isNotBlank() && !title.equals("Latest", ignoreCase = true) -> title
                    tagName.isNotBlank() && !tagName.equals("latest", ignoreCase = true) -> tagName
                    else -> BuildConfig.VERSION_NAME
                }
                return UpdateInfo(
                    versionCode = parsedCode,
                    versionName = verName,
                    apkName = apkName,
                    downloadUrl = apkDownloadUrl,
                    releaseNotes = body.trim(),
                    sha256 = "",
                    sizeBytes = apkSize
                )
            }
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun parseVersionJson(json: JSONObject, fallbackApkUrl: String?): UpdateInfo {
        val rawUrl = json.optString("apkUrl").ifBlank { fallbackApkUrl.orEmpty() }
        require(rawUrl.startsWith("https://")) { "Invalid update URL" }
        return UpdateInfo(
            versionCode = json.optInt("versionCode", 0),
            versionName = json.optString("versionName", "1.0"),
            apkName = json.optString("apkName", "ClearRec-debug.apk"),
            downloadUrl = rawUrl,
            releaseNotes = json.optString("releaseNotes", ""),
            sha256 = json.optString("sha256", "").trim().lowercase(),
            sizeBytes = json.optLong("sizeBytes", 0L)
        )
    }

    suspend fun downloadApk(
        context: Context,
        info: UpdateInfo,
        onProgress: (progress: Float, downloaded: Long, total: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "ClearRec-update.apk")
        val temp = File(dir, "ClearRec-update.apk.part")
        runCatching {
            require(info.downloadUrl.startsWith("https://")) { "Only HTTPS downloads are allowed" }
            dir.listFiles()?.forEach { if (it.isFile) it.delete() }

            val conn = openConnection(info.downloadUrl, accept = "application/vnd.android.package-archive,*/*")
            try {
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException("Download failed (HTTP ${conn.responseCode})")
                }
                val total = conn.contentLengthLong.takeIf { it > 0L } ?: info.sizeBytes
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                val buf = ByteArray(16 * 1024)
                var lastEmitMs = 0L

                BufferedInputStream(conn.inputStream).use { input ->
                    FileOutputStream(temp).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 80L || (total > 0L && downloaded >= total)) {
                                lastEmitMs = now
                                val p = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                onProgress(p, downloaded, total)
                            }
                        }
                        output.fd.sync()
                    }
                }

                if (info.sha256.isNotEmpty()) {
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actual.equals(info.sha256, ignoreCase = true)) {
                        temp.delete()
                        throw SecurityException("APK checksum mismatch — please retry")
                    }
                }

                if (target.exists()) target.delete()
                check(temp.renameTo(target)) { "Could not save downloaded APK" }
                target
            } finally {
                conn.disconnect()
            }
        }.onFailure {
            temp.delete()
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

    /**
     * Checks whether the downloaded APK is signed with a different certificate than the
     * currently installed app (which causes "App not installed as package conflicts").
     */
    fun hasSignatureMismatch(context: Context, apkFile: File): Boolean {
        return runCatching {
            val installedSig = readSigningCertSha256(context.packageManager, packageName = context.packageName, apkPath = null)
                ?: return false
            val downloadedSig = readSigningCertSha256(context.packageManager, packageName = null, apkPath = apkFile.absolutePath)
                ?: return false
            !installedSig.equals(downloadedSig, ignoreCase = true)
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun readSigningCertSha256(
        pm: PackageManager,
        packageName: String?,
        apkPath: String?
    ): String? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val pkgInfo: PackageInfo = when {
            apkPath != null -> pm.getPackageArchiveInfo(apkPath, flags)
            packageName != null -> pm.getPackageInfo(packageName, flags)
            else -> null
        } ?: return null

        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pkgInfo.signingInfo ?: return null
            val signers = if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory
            signers?.firstOrNull()?.toByteArray()
        } else {
            pkgInfo.signatures?.firstOrNull()?.toByteArray()
        } ?: return null

        return MessageDigest.getInstance("SHA-256")
            .digest(certBytes)
            .joinToString("") { "%02x".format(it) }
    }

    fun openAppInfoForUninstall(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
        context.safeStartActivity(intent)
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

    private fun openConnection(urlStr: String, accept: String): HttpURLConnection {
        return (URL(urlStr).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            useCaches = false
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", accept)
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "ClearRec-Android/${BuildConfig.VERSION_NAME}")
        }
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
