package com.openmusic.app.data.update

import com.openmusic.innertube.network.NetworkClientProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url")
    val browserDownloadUrl: String = ""
)

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name")
    val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url")
    val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList()
)

data class AppUpdateInfo(
    val versionName: String,
    val downloadUrl: String,
    val releasePageUrl: String,
    val notes: String,
    val apkSizeBytes: Long?
)

sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String, val latestVersion: String) : UpdateCheckResult
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data class NoReleasesYet(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/**
 * Checks GitHub Releases for newer OpenMusic versions without requiring extra
 * install permissions (downloads open directly in the user's browser).
 */
object AppUpdateChecker {
    const val RELEASES_API_URL = "https://api.github.com/repos/Anurag-996/OpenMusic/releases/latest"
    const val RELEASES_PAGE_URL = "https://github.com/Anurag-996/OpenMusic/releases/latest"

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkForUpdate(currentVersion: String): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(RELEASES_API_URL)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "OpenMusic/$currentVersion")
                    .build()

                NetworkClientProvider.sharedOkHttpClient.newCall(request).execute().use { response ->
                    when {
                        response.code == 404 -> UpdateCheckResult.NoReleasesYet(currentVersion)
                        !response.isSuccessful -> UpdateCheckResult.Error("HTTP ${response.code}")
                        else -> {
                            val body = response.body?.string().orEmpty()
                            if (body.isBlank()) {
                                UpdateCheckResult.Error("Empty response")
                            } else {
                                parseReleaseResponse(currentVersion, body)
                            }
                        }
                    }
                }
            }.getOrElse { e ->
                UpdateCheckResult.Error(e.localizedMessage ?: "Network error")
            }
        }

    internal fun parseReleaseResponse(currentVersion: String, responseBody: String): UpdateCheckResult {
        val release = json.decodeFromString<GitHubReleaseDto>(responseBody)
        if (release.draft || release.prerelease || release.tagName.isBlank()) {
            return UpdateCheckResult.NoReleasesYet(currentVersion)
        }
        val normalizedLatest = normalizeVersion(release.tagName)
        if (!isNewerVersion(currentVersion, normalizedLatest)) {
            return UpdateCheckResult.UpToDate(currentVersion, normalizedLatest)
        }
        val fallbackPage = release.htmlUrl.ifBlank { RELEASES_PAGE_URL }
        val (downloadUrl, apkSizeBytes) = selectApkAsset(release.assets, fallbackPage)
        return UpdateCheckResult.UpdateAvailable(
            AppUpdateInfo(
                versionName = normalizedLatest,
                downloadUrl = downloadUrl,
                releasePageUrl = fallbackPage,
                notes = release.body.trim(),
                apkSizeBytes = apkSizeBytes
            )
        )
    }

    internal fun selectApkAsset(
        assets: List<GitHubAssetDto>,
        fallbackUrl: String
    ): Pair<String, Long?> {
        val apkAssets = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
        }
        val chosen = apkAssets.firstOrNull { !it.name.contains("unsigned", ignoreCase = true) }
            ?: apkAssets.firstOrNull()
        return if (chosen != null) {
            chosen.browserDownloadUrl to chosen.size.takeIf { it > 0L }
        } else {
            fallbackUrl to null
        }
    }

    internal fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    internal fun isNewerVersion(current: String, latest: String): Boolean {
        val currentParts = parseVersionParts(current)
        val latestParts = parseVersionParts(latest)
        if (currentParts.isEmpty() || latestParts.isEmpty()) return false
        val maxLen = maxOf(currentParts.size, latestParts.size)
        for (i in 0 until maxLen) {
            val c = currentParts.getOrElse(i) { 0 }
            val l = latestParts.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    private fun parseVersionParts(version: String): List<Int> {
        val core = normalizeVersion(version).substringBefore('-').substringBefore('+')
        if (core.isBlank()) return emptyList()
        val parts = core.split('.')
        val parsed = parts.map { it.toIntOrNull() }
        return if (parsed.any { it == null }) emptyList() else parsed.filterNotNull()
    }
}
