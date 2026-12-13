package com.example.custom.core.system

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.custom.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseUrl: String,
    val apkDownloadUrl: String
)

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
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
            val responseString = connection.inputStream.bufferedReader().use { it.readText() }
            parseRelease(responseString, currentVersionName(context))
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
            path.startsWith(GITHUB_RELEASE_DOWNLOAD_PREFIX) &&
            path.endsWith(".apk", ignoreCase = true)
    }

    fun canInstallUpdates(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    fun createInstallPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun downloadAndInstallUpdate(context: Context, apkUrl: String): Boolean {
        if (!isTrustedApkUrl(apkUrl)) return false
        return runCatching {
            val appContext = context.applicationContext
            val destination = File(appContext.cacheDir, "update.apk")
            if (destination.exists()) destination.delete()

            val request = DownloadManager.Request(Uri.parse(apkUrl)).apply {
                setTitle("Custom Hub Update")
                setDescription("Downloading latest update...")
                setMimeType("application/vnd.android.package-archive")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationUri(Uri.fromFile(destination))
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
            }

            val manager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val downloadId = manager.enqueue(request)

            val onComplete = object : BroadcastReceiver() {
                override fun onReceive(ctxt: Context, intent: Intent) {
                    val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                    if (downloadId != id) return

                    try {
                        val succeeded = manager.query(DownloadManager.Query().setFilterById(downloadId)).use { cursor ->
                            cursor.moveToFirst() &&
                                cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) == DownloadManager.STATUS_SUCCESSFUL
                        }
                        if (succeeded && destination.exists() && destination.length() > 0L) {
                            installApk(ctxt.applicationContext, destination)
                        } else {
                            destination.delete()
                        }
                    } finally {
                        runCatching { ctxt.applicationContext.unregisterReceiver(this) }
                    }
                }
            }

            val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(onComplete, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                appContext.registerReceiver(onComplete, filter)
            }
        }.isSuccess
    }

    private fun installApk(context: Context, file: File) {
        if (!canInstallUpdates(context)) return
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
