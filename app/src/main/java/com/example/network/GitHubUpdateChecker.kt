package com.example.network

import com.example.BuildConfig
import com.example.data.model.ReleaseUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

class GitHubUpdateChecker {

    private val noRedirectClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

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
        // Primary: rate-limit-free GitHub web redirect on /releases/latest + expanded_assets HTML.
        // Avoids api.github.com HTTP 403 IP rate limits common on mobile carrier NAT (CGNAT).
        when (val webResult = fetchViaWebRedirect()) {
            is FetchResult.Success -> return@withContext webResult
            FetchResult.NoReleasesYet -> return@withContext FetchResult.NoReleasesYet
            is FetchResult.Failure -> {
                // Fallback to GitHub REST API if web redirect failed for any reason
                val apiResult = fetchViaRestApi()
                if (apiResult is FetchResult.Success || apiResult is FetchResult.NoReleasesYet) {
                    return@withContext apiResult
                }
                return@withContext webResult
            }
        }
    }

    private fun fetchViaWebRedirect(): FetchResult {
        val request = Request.Builder()
            .url(RELEASES_WEB_URL)
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml")
            .get()
            .build()

        return try {
            noRedirectClient.newCall(request).execute().use { response ->
                val location = response.header("Location").orEmpty().trim()
                if (response.code in 300..399 && location.isNotEmpty()) {
                    val tag = extractTagFromReleaseLocation(location)
                    if (tag != null) {
                        val releasePageUrl = "$REPO_WEB_URL/releases/tag/$tag"
                        val apkUrl = fetchApkAssetUrl(tag)
                        val normalizedVersion = normalizeVersion(tag).ifEmpty { tag }
                        return FetchResult.Success(
                            ReleaseUpdateInfo(
                                tagName = tag,
                                versionName = normalizedVersion,
                                releaseTitle = "БС Монитор $tag",
                                changelog = "",
                                apkDownloadUrl = apkUrl,
                                releasePageUrl = releasePageUrl,
                                publishedAt = "",
                            )
                        )
                    }
                    if (location.endsWith("/releases") || location.endsWith("/releases/")) {
                        return FetchResult.NoReleasesYet
                    }
                }
                if (response.code == 404) {
                    return FetchResult.NoReleasesYet
                }
                FetchResult.Failure("GitHub HTTP ${response.code}")
            }
        } catch (e: Exception) {
            FetchResult.Failure(e.localizedMessage ?: "Нет связи с GitHub")
        }
    }

    private fun fetchApkAssetUrl(tag: String): String? {
        val url = "$REPO_WEB_URL/releases/expanded_assets/$tag"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept", "text/html")
            .get()
            .build()

        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val html = response.body?.string().orEmpty()
                extractApkDownloadUrlFromHtml(html)
            }
        }.getOrNull()
    }

    private fun fetchViaRestApi(): FetchResult {
        val request = Request.Builder()
            .url(LATEST_RELEASE_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "BSMonitor/${BuildConfig.VERSION_NAME}")
            .get()
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return FetchResult.NoReleasesYet
                }
                if (!response.isSuccessful) {
                    return FetchResult.Failure("GitHub API HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return FetchResult.Failure("Пустой ответ от GitHub")
                }
                val parsed = parseReleaseJson(body)
                    ?: return FetchResult.Failure("Не удалось прочитать релиз")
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

        private const val WEB_USER_AGENT = "Mozilla/5.0 (Android) BSMonitor"
        private val APK_HREF_REGEX = Regex(
            """href=["'](/[^"']+/releases/download/[^"']+\.apk)["']""",
            RegexOption.IGNORE_CASE,
        )

        fun extractTagFromReleaseLocation(location: String): String? {
            val marker = "/releases/tag/"
            val idx = location.indexOf(marker)
            if (idx == -1) return null
            val rawTag = location.substring(idx + marker.length)
                .substringBefore("?")
                .substringBefore("#")
                .trimEnd('/')
                .trim()
            if (rawTag.isEmpty()) return null
            return runCatching { URLDecoder.decode(rawTag, "UTF-8") }.getOrDefault(rawTag)
        }

        fun extractApkDownloadUrlFromHtml(html: String): String? {
            val match = APK_HREF_REGEX.find(html) ?: return null
            val relativePath = match.groupValues.getOrNull(1)?.trim().orEmpty()
            if (relativePath.isEmpty()) return null
            val fullUrl = "https://github.com$relativePath"
            return if (isSafeGitHubUrl(fullUrl)) fullUrl else null
        }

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
