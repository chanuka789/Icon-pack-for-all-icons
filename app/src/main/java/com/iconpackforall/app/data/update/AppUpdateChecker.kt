package com.iconpackforall.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

@Serializable
private data class GitHubReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url")
    val browserDownloadUrl: String = ""
)

@Serializable
private data class GitHubReleaseResponse(
    @SerialName("tag_name")
    val tagName: String = "",
    val name: String = "",
    @SerialName("html_url")
    val htmlUrl: String = "",
    val body: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList()
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val latestVersion: String,
        val releaseNotes: String,
        val downloadUrl: String,
        val releasePageUrl: String
    ) : UpdateCheckResult

    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/**
 * Checks GitHub Releases for `chanuka789/Icon-pack-for-all-icons` on demand so sideloaded release APKs
 * on Samsung S25 Ultra can check and install newer signed updates cleanly in-place.
 */
object AppUpdateChecker {

    private const val REPO_SLUG = "chanuka789/Icon-pack-for-all-icons"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPO_SLUG/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/$REPO_SLUG/releases"

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkForUpdate(currentVersionName: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val connection = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "IconPackForAllIcons/$currentVersionName")
            }

            val code = connection.responseCode
            if (code == 404) {
                return@withContext UpdateCheckResult.UpToDate(currentVersionName)
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("GitHub returned HTTP $code")
            }

            val raw = connection.inputStream.bufferedReader().use { it.readText() }
            val release = json.decodeFromString<GitHubReleaseResponse>(raw)
            val remoteVersion = normalizeVersion(release.tagName)

            if (isNewerVersion(remoteVersion, currentVersionName)) {
                val apkUrl = release.assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true)
                }?.browserDownloadUrl ?: release.htmlUrl.ifBlank { RELEASES_PAGE_URL }

                UpdateCheckResult.UpdateAvailable(
                    latestVersion = remoteVersion,
                    releaseNotes = release.body.trim().take(280),
                    downloadUrl = apkUrl,
                    releasePageUrl = release.htmlUrl.ifBlank { RELEASES_PAGE_URL }
                )
            } else {
                UpdateCheckResult.UpToDate(currentVersionName)
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Unable to reach GitHub Releases")
        }
    }

    fun openDownloadUrl(context: Context, url: String): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun normalizeVersion(tag: String): String {
        return tag.trim().removePrefix("v").removePrefix("V")
    }

    /**
     * Compares semantic versions like `1.0.1` > `1.0.0` or `1.2` > `1.1.9`.
     */
    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = normalizeVersion(remoteTag).split(".")
            .mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        val localParts = normalizeVersion(currentVersion).split(".")
            .mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }
}
