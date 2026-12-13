package com.example.custom.core.system

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?
)

object AppUpdateChecker {
    private const val GITHUB_LATEST_RELEASE_URL = "https://api.github.com/repos/entat/Custom-app/releases/latest"

    suspend fun checkForUpdate(context: Context): GitHubReleaseInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val currentVersionName = runCatching {
                val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                pInfo.versionName ?: "1.0.13"
            }.getOrDefault("1.0.13")

            val url = URL(GITHUB_LATEST_RELEASE_URL)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 5000
                readTimeout = 5000
            }
            if (connection.responseCode != 200) return@runCatching null
            val responseString = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(responseString)
            val tagName = json.optString("tag_name", "v1.0.12")
            val htmlUrl = json.optString("html_url", "https://github.com/entat/Custom-app/releases")

            val assets = json.optJSONArray("assets")
            var apkUrl: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        break
                    }
                }
            }

            val cleanedLatest = tagName.removePrefix("v").trim()
            val cleanedCurrent = currentVersionName.removePrefix("v").trim()

            if (isNewerVersion(cleanedCurrent, cleanedLatest)) {
                GitHubReleaseInfo(
                    tagName = tagName,
                    releaseUrl = htmlUrl,
                    apkDownloadUrl = apkUrl ?: htmlUrl
                )
            } else {
                null
            }
        }.getOrNull()
    }

    private fun isNewerVersion(current: String, latest: String): Boolean {
        val currParts = current.removePrefix("v").trim().split(".").map { it.toIntOrNull() ?: 0 }
        val lateParts = latest.removePrefix("v").trim().split(".").map { it.toIntOrNull() ?: 0 }

        val currNum = (currParts.getOrElse(0) { 0 } * 10000) + (currParts.getOrElse(1) { 0 } * 100) + currParts.getOrElse(2) { 0 }
        val lateNum = (lateParts.getOrElse(0) { 0 } * 10000) + (lateParts.getOrElse(1) { 0 } * 100) + lateParts.getOrElse(2) { 0 }

        return lateNum > currNum
    }

    fun downloadAndInstallUpdate(context: Context, apkUrl: String) {
        runCatching {
            val destination = File(context.cacheDir, "update.apk")
            if (destination.exists()) destination.delete()

            val request = DownloadManager.Request(Uri.parse(apkUrl)).apply {
                setTitle("Custom Hub Update")
                setDescription("Downloading latest update...")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationUri(Uri.fromFile(destination))
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
            }

            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val downloadId = manager.enqueue(request)

            val onComplete = object : BroadcastReceiver() {
                override fun onReceive(ctxt: Context, intent: Intent) {
                    val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                    if (downloadId == id) {
                        try {
                            ctxt.unregisterReceiver(this)
                        } catch (_: Throwable) {}
                        installApk(ctxt, destination)
                    }
                }
            }

            val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(onComplete, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(onComplete, filter)
            }
        }.onFailure {
            openDownloadUrl(context, apkUrl)
        }
    }

    private fun installApk(context: Context, file: File) {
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

    fun openDownloadUrl(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
