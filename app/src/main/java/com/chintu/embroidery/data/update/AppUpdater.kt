package com.chintu.embroidery.data.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.chintu.embroidery.BuildConfig
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String = "",
    val body: String = "",
    val assets: List<GitHubAsset> = emptyList()
)

@Serializable
data class GitHubAsset(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L
)

data class UpdateInfo(
    val version: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val releaseNotes: String
)

sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Available(val info: UpdateInfo) : UpdateCheckResult
}

sealed interface UpdateInstallEvent {
    data object PendingUserAction : UpdateInstallEvent
    data object Success : UpdateInstallEvent
    data class Failure(val message: String) : UpdateInstallEvent
}

object VersionUtils {
    fun normalize(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore("-").substringBefore("+")

    fun parseParts(raw: String): List<Int> {
        val clean = normalize(raw)
        if (clean.isBlank()) return emptyList()
        return clean.split(".").map { it.toIntOrNull() ?: 0 }
    }

    fun isNewerVersion(remote: String, current: String): Boolean {
        val r = parseParts(remote)
        val c = parseParts(current)
        if (r.isEmpty()) return false
        val maxLen = maxOf(r.size, c.size)
        for (i in 0 until maxLen) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv > cv) return true
            if (rv < cv) return false
        }
        return false
    }

    fun selectApkAsset(assets: List<GitHubAsset>): GitHubAsset? {
        val apks = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
        }
        if (apks.isEmpty()) return null
        return apks.firstOrNull {
            !it.name.contains("unsigned", ignoreCase = true) &&
                !it.name.contains("debug", ignoreCase = true)
        } ?: apks.first()
    }
}

class AppUpdater(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun checkLatestRelease(currentVersion: String = BuildConfig.VERSION_NAME): UpdateCheckResult {
        val conn = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "EmbroideryStudio/${BuildConfig.VERSION_NAME}")
        }
        try {
            val code = conn.responseCode
            if (code == 404) {
                throw IllegalStateException("No published releases found on GitHub yet.")
            }
            if (code !in 200..299) {
                throw IllegalStateException("Update check failed (HTTP $code).")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val release = json.decodeFromString<GitHubRelease>(body)
            val remoteVersion = VersionUtils.normalize(release.tagName)
            if (remoteVersion.isBlank()) {
                throw IllegalStateException("Invalid release version returned by GitHub.")
            }
            if (!VersionUtils.isNewerVersion(remoteVersion, currentVersion)) {
                return UpdateCheckResult.UpToDate(VersionUtils.normalize(currentVersion))
            }
            val asset = VersionUtils.selectApkAsset(release.assets)
                ?: throw IllegalStateException("Release v$remoteVersion has no APK file attached.")
            return UpdateCheckResult.Available(
                UpdateInfo(
                    version = remoteVersion,
                    downloadUrl = asset.browserDownloadUrl,
                    sizeBytes = asset.size,
                    releaseNotes = release.body.trim()
                )
            )
        } finally {
            conn.disconnect()
        }
    }

    fun downloadApk(info: UpdateInfo, onProgress: (Int?) -> Unit): File {
        val updatesDir = File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }
        updatesDir.listFiles()?.forEach { it.delete() }

        val partFile = File(updatesDir, "embroidery-update.apk.part")
        val finalFile = File(updatesDir, "embroidery-update.apk")

        val conn = openWithRedirects(info.downloadUrl)
        try {
            val status = conn.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("Download failed (HTTP $status).")
            }
            val contentLength = conn.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
            var downloaded = 0L
            var lastReported = -1

            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (contentLength > 0) {
                            val pct = ((downloaded * 100L) / contentLength).toInt().coerceIn(0, 100)
                            if (pct != lastReported) {
                                lastReported = pct
                                onProgress(pct)
                            }
                        } else if (lastReported == -1) {
                            lastReported = 0
                            onProgress(null)
                        }
                    }
                }
            }
            if (downloaded <= 0L || !hasZipMagic(partFile)) {
                partFile.delete()
                throw IllegalStateException("Downloaded file is not a valid APK.")
            }
            if (info.sizeBytes > 0L && downloaded != info.sizeBytes) {
                partFile.delete()
                throw IllegalStateException("Incomplete download ($downloaded of ${info.sizeBytes} bytes).")
            }
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            return finalFile
        } finally {
            conn.disconnect()
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    fun buildUnknownSourcesIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun installApkWithPackageInstaller(apkFile: File) {
        require(apkFile.exists() && apkFile.length() > 0L) { "Update APK file missing." }
        val installer = context.packageManager.packageInstaller

        // Clean up any abandoned sessions from earlier attempts.
        installer.mySessions.forEach { info ->
            runCatching { installer.abandonSession(info.sessionId) }
        }

        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apkFile.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }

        val sessionId = installer.createSession(params)
        var session: PackageInstaller.Session? = null
        try {
            session = installer.openSession(sessionId)
            FileInputStream(apkFile).use { input ->
                session.openWrite("base.apk", 0, apkFile.length()).use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                    session.fsync(out)
                }
            }

            prefs.edit().putBoolean(KEY_PENDING_RELAUNCH, true).apply()

            val callbackIntent = Intent(context, UpdateInstallReceiver::class.java).apply {
                action = ACTION_INSTALL_STATUS
            }
            val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, piFlags)
            session.commit(pendingIntent.intentSender)
        } catch (t: Throwable) {
            prefs.edit().putBoolean(KEY_PENDING_RELAUNCH, false).apply()
            runCatching { session?.abandon() }
            throw t
        } finally {
            runCatching { session?.close() }
        }
    }

    fun cleanupUpdateCache() {
        val dir = File(context.cacheDir, UPDATES_DIR)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    private fun openWithRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "EmbroideryStudio/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val next = conn.getHeaderField("Location")
                conn.disconnect()
                if (next.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header.")
                }
                currentUrl = URL(URL(currentUrl), next).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading APK.")
    }

    private fun hasZipMagic(file: File): Boolean {
        if (file.length() < 4) return false
        val header = ByteArray(4)
        FileInputStream(file).use { it.read(header) }
        return header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()
    }

    companion object {
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/appamchintu-cpu/embroidery-studio-native/releases/latest"
        const val ACTION_INSTALL_STATUS = "com.chintu.embroidery.ACTION_INSTALL_STATUS"
        const val PREFS_NAME = "embroidery_update_prefs"
        const val KEY_PENDING_RELAUNCH = "pending_update_relaunch"
        const val UPDATES_DIR = "updates"

        private val _installEvents = MutableSharedFlow<UpdateInstallEvent>(extraBufferCapacity = 8)
        val installEvents: SharedFlow<UpdateInstallEvent> = _installEvents.asSharedFlow()

        internal fun emitInstallEvent(event: UpdateInstallEvent) {
            _installEvents.tryEmit(event)
        }
    }
}
