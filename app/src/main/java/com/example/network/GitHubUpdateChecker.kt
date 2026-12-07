package com.example.network

import com.example.BuildConfig
import com.example.data.model.ReleaseUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GitHubUpdateChecker {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    sealed interface FetchResult {
        data class Success(val release: ReleaseUpdateInfo) : FetchResult
        data object NoReleasesYet : FetchResult
        data class Failure(val reason: String) : FetchResult
    }

    suspend fun fetchLatestRelease(): FetchResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(LATEST_RELEASE_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "BSMonitor/${BuildConfig.VERSION_NAME}")
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@withContext FetchResult.NoReleasesYet
                }
                if (!response.isSuccessful) {
                    return@withContext FetchResult.Failure("GitHub API HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext FetchResult.Failure("Пустой ответ от GitHub")
                }
                val parsed = parseReleaseJson(body)
                    ?: return@withContext FetchResult.Failure("Не удалось прочитать релиз")
                FetchResult.Success(parsed)
            }
        } catch (e: Exception) {
            FetchResult.Failure(e.localizedMessage ?: "Нет связи с GitHub")
        }
    }

    companion object {
        const val REPO_OWNER = "EVERKSNSJ"
        const val REPO_NAME = "bs-monitor"
        const val REPO_WEB_URL = "https://github.com/$REPO_OWNER/$REPO_NAME"
        const val RELEASES_WEB_URL = "$REPO_WEB_URL/releases/latest"
        const val LATEST_RELEASE_API_URL =
            "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

        fun parseReleaseJson(jsonString: String): ReleaseUpdateInfo? {
            return runCatching {
                val json = JSONObject(jsonString)
                val tagName = json.optString("tag_name").trim()
                if (tagName.isEmpty()) return null

                val releaseTitle = json.optString("name").trim().ifEmpty { tagName }
                val changelog = json.optString("body").trim()
                val publishedAt = json.optString("published_at").trim()
                val rawHtmlUrl = json.optString("html_url").trim()
                val safeReleasePageUrl = if (isSafeGitHubUrl(rawHtmlUrl)) rawHtmlUrl else RELEASES_WEB_URL

                var apkUrl: String? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val assetName = asset.optString("name").trim()
                        val downloadUrl = asset.optString("browser_download_url").trim()
                        if (assetName.endsWith(".apk", ignoreCase = true) && isSafeGitHubUrl(downloadUrl)) {
                            apkUrl = downloadUrl
                            break
                        }
                    }
                }

                val normalizedVersion = normalizeVersion(tagName).ifEmpty { tagName }
                ReleaseUpdateInfo(
                    tagName = tagName,
                    versionName = normalizedVersion,
                    releaseTitle = releaseTitle,
                    changelog = changelog,
                    apkDownloadUrl = apkUrl,
                    releasePageUrl = safeReleasePageUrl,
                    publishedAt = publishedAt,
                )
            }.getOrNull()
        }

        fun releaseSkipKey(release: ReleaseUpdateInfo): String {
            val numeric = parseNumericSegments(release.tagName)
            return if (numeric != null) {
                release.tagName
            } else {
                "${release.tagName}|${release.publishedAt}"
            }
        }

        fun isRemoteVersionNewer(currentVersion: String, remoteTag: String): Boolean {
            val remoteParts = parseNumericSegments(remoteTag)
            val currentParts = parseNumericSegments(currentVersion)
            if (remoteParts != null && currentParts != null) {
                val maxLen = maxOf(remoteParts.size, currentParts.size)
                for (i in 0 until maxLen) {
                    val r = remoteParts.getOrElse(i) { 0 }
                    val c = currentParts.getOrElse(i) { 0 }
                    if (r != c) return r > c
                }
                return false
            }
            // Fallback for non-numeric tags like "latest"
            return normalizeVersion(remoteTag) != normalizeVersion(currentVersion)
        }

        fun normalizeVersion(raw: String): String {
            return raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        }

        fun isSafeGitHubUrl(url: String): Boolean {
            return url.startsWith("https://github.com/") ||
                url.startsWith("https://objects.githubusercontent.com/") ||
                url.startsWith("https://release-assets.githubusercontent.com/")
        }

        private fun parseNumericSegments(raw: String): List<Int>? {
            val cleaned = normalizeVersion(raw)
            if (cleaned.isEmpty()) return null
            val parts = cleaned.split('.')
            val ints = parts.map { it.toIntOrNull() ?: return null }
            return ints.ifEmpty { null }
        }
    }
}
