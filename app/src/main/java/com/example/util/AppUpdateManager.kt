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
 * Hardened public GitHub Releases in-app updater (adapted from ME Translator's proven flow):
 * - Single source of truth repo slug & version from version.properties (BuildConfig)
 * - Strict HTTPS + GitHub host allowlist on initial URL and every redirect hop (max 6)
 * - Streams APK to cacheDir/updates/ temp file with 120ms progress throttling and atomic rename
 * - Pre-install signing certificate comparison + EXTRA_NOT_UNKNOWN_SOURCE launch intent
 */
object AppUpdateManager {
    val REPO_SLUG: String = BuildConfig.GITHUB_REPO
    val RELEASES_PAGE_URL: String = "https://github.com/$REPO_SLUG/releases"
    private val API_LATEST_URL: String = "https://api.github.com/repos/$REPO_SLUG/releases/latest"
    private val PUBLIC_VERSION_URL: String = "https://github.com/$REPO_SLUG/releases/latest/download/version.json"
    private const val TIMEOUT_MS = 15_000
    private const val MAX_REDIRECTS = 6
    private const val MAX_JSON_BYTES = 512 * 1024
    private const val PROGRESS_EMIT_INTERVAL_MS = 120L

    private fun isAllowedUrl(rawUrl: String): Boolean {
        val parsed = runCatching { URL(rawUrl) }.getOrNull() ?: return false
        if (!parsed.protocol.equals("https", ignoreCase = true)) return false
        val host = parsed.host.orEmpty().lowercase()
        return host == "github.com" ||
            host.endsWith(".github.com") ||
            host == "objects.githubusercontent.com" ||
            host == "release-assets.githubusercontent.com" ||
            host.endsWith(".githubusercontent.com")
    }

    suspend fun checkForUpdate(): UpdateState = withContext(Dispatchers.IO) {
        runCatching {
            val info = fetchFromReleasesApi("$API_LATEST_URL?t=${System.currentTimeMillis()}")
                ?: fetchPublicVersionJson()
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
        val semverCmp = compareSemVer(remote.versionName, BuildConfig.VERSION_NAME)
        if (semverCmp != 0) return semverCmp > 0
        if (remote.versionCode > 0) return remote.versionCode > BuildConfig.VERSION_CODE
        return false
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
        if (!isAllowedUrl(urlWithCacheBust)) return null
        val conn = openFollowRedirects(urlWithCacheBust, accept = "application/json") ?: return null
        return try {
            if (conn.responseCode !in 200..299) return null
            val body = readBoundedText(conn)
            parseVersionJson(JSONObject(body), fallbackApkUrl = null)
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchFromReleasesApi(apiUrl: String): UpdateInfo? {
        if (!isAllowedUrl(apiUrl)) return null
        val conn = openFollowRedirects(apiUrl, accept = "application/vnd.github+json") ?: return null
        return try {
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (code !in 200..299) return null
            val release = JSONObject(readBoundedText(conn))
            val assets = release.optJSONArray("assets") ?: return null

            var versionJsonUrl: String? = null
            var apkDownloadUrl: String? = null
            var apkName = "ClearRec-debug.apk"
            var apkSize = 0L

            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                val browserUrl = asset.optString("browser_download_url")
                if (!isAllowedUrl(browserUrl)) continue
                if (name == "version.json") {
                    versionJsonUrl = browserUrl
                } else if (name.endsWith(".apk", ignoreCase = true) && apkDownloadUrl == null) {
                    apkDownloadUrl = browserUrl
                    apkName = name
                    apkSize = asset.optLong("size", 0L)
                }
            }

            if (versionJsonUrl != null) {
                val vConn = openFollowRedirects(
                    "$versionJsonUrl?t=${System.currentTimeMillis()}",
                    accept = "application/json"
                )
                if (vConn != null) {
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
            }

            if (apkDownloadUrl != null) {
                val tagName = release.optString("tag_name", "").removePrefix("v").removePrefix("V")
                val body = release.optString("body", "")
                val parsedCode = Regex("versionCode\\s+(\\d+)").find(body)
                    ?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val verName = tagName.ifBlank { BuildConfig.VERSION_NAME }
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
        require(isAllowedUrl(rawUrl)) { "Blocked untrusted update URL" }
        return UpdateInfo(
            versionCode = json.optInt("versionCode", 0),
            versionName = json.optString("versionName", BuildConfig.VERSION_NAME).removePrefix("v").removePrefix("V"),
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
        val safeName = info.apkName.filter { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' }
            .ifBlank { "ClearRec-update.apk" }
        val target = File(dir, safeName)
        val temp = File(dir, "$safeName.tmp")
        runCatching {
            require(isAllowedUrl(info.downloadUrl)) { "Blocked untrusted download host" }
            dir.listFiles()?.forEach { if (it.isFile) it.delete() }

            var lastError: Throwable? = null
            for (attempt in 1..3) {
                currentCoroutineContext().ensureActive()
                val attemptResult = runCatching {
                    val conn = openFollowRedirects(
                        info.downloadUrl,
                        accept = "application/vnd.android.package-archive,*/*"
                    ) ?: throw IllegalStateException("Download connection failed")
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
                                    if (now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS || (total > 0L && downloaded >= total)) {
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
                                throw SecurityException("APK checksum mismatch — retrying")
                            }
                        }

                        if (target.exists()) target.delete()
                        check(temp.renameTo(target)) { "Could not save downloaded APK" }
                        check(isValidApkFile(context, target)) { "Downloaded APK is incomplete or invalid — retrying" }
                        target
                    } finally {
                        conn.disconnect()
                    }
                }
                if (attemptResult.isSuccess) return@runCatching attemptResult.getOrThrow()
                lastError = attemptResult.exceptionOrNull()
                temp.delete()
                target.delete()
                if (lastError is kotlinx.coroutines.CancellationException) throw lastError
            }
            throw (lastError ?: IllegalStateException("Download failed after 3 attempts"))
        }.onFailure {
            temp.delete()
            target.delete()
        }
    }

    /** Ensures downloaded file is a real, parseable APK matching ClearRec's package name. */
    private fun isValidApkFile(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists() || apkFile.length() < 1024L) return false
        val hasZipMagic = runCatching {
            apkFile.inputStream().use { ins ->
                val header = ByteArray(4)
                ins.read(header) == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
        if (!hasZipMagic) return false
        val archiveInfo = runCatching {
            context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
        }.getOrNull() ?: return false
        return archiveInfo.packageName == context.packageName
    }

    /** Manually follows HTTP redirects up to MAX_REDIRECTS and validates every hop with isAllowedUrl(). */
    private fun openFollowRedirects(startUrl: String, accept: String): HttpURLConnection? {
        var current = startUrl
        repeat(MAX_REDIRECTS + 1) {
            if (!isAllowedUrl(current)) {
                throw SecurityException("Blocked redirect to untrusted host")
            }
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                useCaches = false
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", accept)
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("Cache-Control", "no-store, no-cache")
                setRequestProperty("Pragma", "no-cache")
                setRequestProperty("User-Agent", "ClearRec-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location").orEmpty()
                conn.disconnect()
                if (location.isBlank()) return null
                current = URL(URL(current), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects")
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

    /** Checks whether downloaded APK certificate differs from currently installed app. */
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
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
        }
        return runCatching {
            context.safeStartActivity(intent)
            true
        }.getOrDefault(false)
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
