package com.example.custom.core.system

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.custom.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseUrl: String,
    val apkDownloadUrl: String
)

class UpdateSigningKeyMismatchException : IOException("Update is signed with a different certificate")

object AppUpdateChecker {
    private const val GITHUB_LATEST_RELEASE_URL = "https://api.github.com/repos/entat/Custom-app/releases/latest"
    private const val GITHUB_RELEASE_DOWNLOAD_PREFIX = "/entat/Custom-app/releases/download/"

    suspend fun checkForUpdate(context: Context): GitHubReleaseInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL(GITHUB_LATEST_RELEASE_URL)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 5000
                readTimeout = 5000
            }
            try {
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                val responseString = connection.inputStream.bufferedReader().use { it.readText() }
                parseRelease(responseString, currentVersionName(context))
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    internal fun parseRelease(responseString: String, currentVersionName: String): GitHubReleaseInfo? {
        val json = JSONObject(responseString)
        if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) return null

        val tagName = json.optString("tag_name").trim()
        val htmlUrl = json.optString("html_url").trim()
        if (tagName.isBlank() || htmlUrl.isBlank()) return null

        val assets = json.optJSONArray("assets") ?: return null
        var apkUrl: String? = null
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name", "")
            val downloadUrl = asset.optString("browser_download_url", "")
            if (name.endsWith(".apk", ignoreCase = true) && isTrustedApkUrl(downloadUrl)) {
                apkUrl = downloadUrl
                break
            }
        }
        if (apkUrl == null) return null

        val cleanedLatest = tagName.removePrefix("v").removePrefix("V").trim()
        val cleanedCurrent = currentVersionName.removePrefix("v").removePrefix("V").trim()
        return if (isNewerVersion(cleanedCurrent, cleanedLatest)) {
            GitHubReleaseInfo(
                tagName = tagName,
                releaseUrl = htmlUrl,
                apkDownloadUrl = apkUrl
            )
        } else {
            null
        }
    }

    private fun currentVersionName(context: Context): String {
        if (BuildConfig.VERSION_NAME.isNotBlank()) return BuildConfig.VERSION_NAME
        return runCatching {
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pInfo.versionName ?: "0.0.0"
        }.getOrDefault("0.0.0")
    }

    internal fun isNewerVersion(current: String, latest: String): Boolean {
        val currParts = versionParts(current)
        val lateParts = versionParts(latest)
        val maxLength = maxOf(currParts.size, lateParts.size)

        for (index in 0 until maxLength) {
            val currentPart = currParts.getOrElse(index) { 0 }
            val latestPart = lateParts.getOrElse(index) { 0 }
            if (latestPart > currentPart) return true
            if (latestPart < currentPart) return false
        }
        return false
    }

    private fun versionParts(version: String): List<Int> {
        return version
            .trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .split('.')
            .map { segment -> segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
    }

    internal fun isTrustedApkUrl(apkUrl: String): Boolean {
        val uri = runCatching { URI(apkUrl) }.getOrNull() ?: return false
        val path = uri.path.orEmpty()
        return uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals("github.com", ignoreCase = true) &&
            uri.port in listOf(-1, 443) && uri.userInfo == null && uri.rawQuery == null && uri.rawFragment == null &&
            uri.rawPath == path && uri.normalize().path == path &&
            path.startsWith(GITHUB_RELEASE_DOWNLOAD_PREFIX) &&
            path.endsWith(".apk", ignoreCase = true)
    }

    fun canInstallUpdates(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    suspend fun findDownloadedUpdate(context: Context, release: GitHubReleaseInfo): File? =
        withContext(Dispatchers.IO) {
            val file = cachedUpdateFile(context, release.tagName)
            if (!file.isFile) return@withContext null
            try {
                validateApk(context, file)
                file
            } catch (invalid: IOException) {
                if (!file.delete() && file.exists()) {
                    throw IOException("Could not remove invalid cached update", invalid)
                }
                null
            }
        }

    fun createInstallPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )
    }

    // Android requires the user to confirm installation in its package installer.
    suspend fun downloadUpdate(context: Context, release: GitHubReleaseInfo): File =
        withContext(Dispatchers.IO) {
            require(isTrustedApkUrl(release.apkDownloadUrl))
            val directory = File(context.cacheDir, "app-updates")
            if (!directory.isDirectory && !directory.mkdirs()) {
                throw IOException("Could not create update cache")
            }
            val cachedFile = cachedUpdateFile(context, release.tagName)
            if (cachedFile.isFile) {
                try {
                    validateApk(context, cachedFile)
                    return@withContext cachedFile
                } catch (invalid: IOException) {
                    if (!cachedFile.delete() && cachedFile.exists()) {
                        throw IOException("Could not replace invalid cached update", invalid)
                    }
                }
            }
            directory.listFiles()?.filter { it.isFile &&
                System.currentTimeMillis() - it.lastModified() > 2L * 24 * 60 * 60 * 1000
            }?.forEach { it.delete() }
            val file = File.createTempFile("update-", ".apk", directory)
            var valid = false
            try {
                var url = URL(release.apkDownloadUrl)
                var downloaded = false
                repeat(4) {
                    if (downloaded) return@repeat
                    val connection = (url.openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 10_000
                        readTimeout = 15_000
                    }
                    try {
                        when (connection.responseCode) {
                            200 -> {
                                var bytes = 0L
                                connection.inputStream.use { input ->
                                    file.outputStream().use { output ->
                                        val buffer = ByteArray(64 * 1024)
                                        while (true) {
                                            currentCoroutineContext().ensureActive()
                                            val count = input.read(buffer)
                                            if (count < 0) break
                                            bytes += count
                                            if (bytes > 100L * 1024 * 1024) throw IOException("Update is too large")
                                            output.write(buffer, 0, count)
                                        }
                                    }
                                }
                                downloaded = true
                            }
                            301, 302, 303, 307, 308 -> {
                                val location = connection.getHeaderField("Location")
                                    ?: throw IOException("Missing redirect")
                                val next = URL(url, location)
                                if (next.protocol != "https" || next.port !in listOf(-1, 443) ||
                                    next.userInfo != null || next.host !in setOf(
                                        "github.com", "release-assets.githubusercontent.com",
                                        "objects.githubusercontent.com"
                                    )
                                ) throw IOException("Untrusted download redirect")
                                url = next
                            }
                            else -> throw IOException("Download failed")
                        }
                    } finally {
                        connection.disconnect()
                    }
                }
                if (!downloaded) throw IOException("Download did not finish")
                validateApk(context, file)
                if (!file.renameTo(cachedFile)) {
                    if (cachedFile.isFile) {
                        validateApk(context, cachedFile)
                        file.delete()
                        valid = true
                        return@withContext cachedFile
                    }
                    throw IOException("Could not save downloaded update")
                }
                valid = true
                cachedFile
            } finally {
                if (!valid) file.delete()
            }
        }

    private fun cachedUpdateFile(context: Context, tagName: String): File {
        val tagHash = MessageDigest.getInstance("SHA-256")
            .digest(tagName.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
        return File(File(context.cacheDir, "app-updates"), "update-$tagHash.apk")
    }

    @Suppress("DEPRECATION")
    private fun validateApk(context: Context, file: File) {
        val manager = context.packageManager
        val installed = manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        val candidate = manager.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES)
            ?: throw IOException("Not a valid APK")
        val installedSigners = installed.signatures.orEmpty().toSet()
        if (candidate.packageName != context.packageName ||
            PackageInfoCompat.getLongVersionCode(candidate) <= PackageInfoCompat.getLongVersionCode(installed)
        ) throw IOException("APK package or version does not match")
        if (installedSigners.isEmpty() || installedSigners != candidate.signatures.orEmpty().toSet()) {
            throw UpdateSigningKeyMismatchException()
        }
    }

    fun openInstaller(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    }
}
