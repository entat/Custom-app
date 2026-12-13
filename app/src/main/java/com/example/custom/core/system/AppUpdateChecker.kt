package com.example.custom.core.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?
)

object AppUpdateChecker {
    private const val GITHUB_LATEST_RELEASE_URL = "https://api.github.com/repos/entat/Custom-app/releases/latest"

    suspend fun checkForUpdate(currentVersionName: String = "1.0.7"): GitHubReleaseInfo? = withContext(Dispatchers.IO) {
        runCatching {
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
            val tagName = json.optString("tag_name", "v1.0.7")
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
        val currParts = current.split(".").map { it.toIntOrNull() ?: 0 }
        val lateParts = latest.split(".").map { it.toIntOrNull() ?: 0 }

        for (i in 0 until maxOf(currParts.size, lateParts.size)) {
            val c = currParts.getOrElse(i) { 0 }
            val l = lateParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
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
