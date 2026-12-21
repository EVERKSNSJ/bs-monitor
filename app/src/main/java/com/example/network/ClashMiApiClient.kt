package com.example.network

import com.example.data.model.ClashMiSettings
import com.example.data.model.ClashSelectorGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.ConnectException
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ClashMiApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .proxy(Proxy.NO_PROXY)
        .followRedirects(false)
        .build()

    sealed interface ApiResult<out T> {
        data class Success<T>(val data: T) : ApiResult<T>
        data class Failure(val message: String) : ApiResult<Nothing>
    }

    suspend fun fetchVersion(apiUrl: String, secret: String): ApiResult<String> =
        executeRequest(
            apiUrl = apiUrl,
            path = "/version",
            secret = secret,
            method = "GET",
        ) { body ->
            val version = parseVersionJson(body)
            if (version != null) {
                ApiResult.Success(version)
            } else {
                ApiResult.Failure("Некорректный ответ /version")
            }
        }

    suspend fun fetchSelectorGroups(
        apiUrl: String,
        secret: String,
    ): ApiResult<List<ClashSelectorGroup>> = executeRequest(
        apiUrl = apiUrl,
        path = "/proxies",
        secret = secret,
        method = "GET",
    ) { body ->
        val groups = parseSelectorGroupsJson(body)
        if (groups != null) {
            ApiResult.Success(groups)
        } else {
            ApiResult.Failure("Некорректный ответ /proxies")
        }
    }

    suspend fun switchProxy(
        apiUrl: String,
        secret: String,
        groupName: String,
        proxyName: String,
    ): ApiResult<Unit> {
        val encodedGroup = encodePathSegment(groupName)
        val payload = JSONObject().put("name", proxyName).toString()
        val requestBody = payload.toRequestBody(JSON_MEDIA_TYPE)
        return executeRequest(
            apiUrl = apiUrl,
            path = "/proxies/$encodedGroup",
            secret = secret,
            method = "PUT",
            body = requestBody,
        ) {
            ApiResult.Success(Unit)
        }
    }

    suspend fun fetchCoreMode(apiUrl: String, secret: String): ApiResult<String> =
        executeRequest(
            apiUrl = apiUrl,
            path = "/configs",
            secret = secret,
            method = "GET",
        ) { body ->
            val mode = parseCoreModeJson(body)
            if (mode != null) {
                ApiResult.Success(mode)
            } else {
                ApiResult.Failure("Некорректный ответ /configs")
            }
        }

    suspend fun setCoreMode(
        apiUrl: String,
        secret: String,
        mode: String,
    ): ApiResult<Unit> {
        val normalizedMode = mode.trim().lowercase()
        val payload = JSONObject().put("mode", normalizedMode).toString()
        val requestBody = payload.toRequestBody(JSON_MEDIA_TYPE)
        return executeRequest(
            apiUrl = apiUrl,
            path = "/configs",
            secret = secret,
            method = "PATCH",
            body = requestBody,
        ) {
            ApiResult.Success(Unit)
        }
    }

    suspend fun closeAllConnections(apiUrl: String, secret: String): ApiResult<Unit> =
        executeRequest(
            apiUrl = apiUrl,
            path = "/connections",
            secret = secret,
            method = "DELETE",
        ) {
            ApiResult.Success(Unit)
        }

    private suspend fun <T> executeRequest(
        apiUrl: String,
        path: String,
        secret: String,
        method: String,
        body: RequestBody? = null,
        onSuccess: (String) -> ApiResult<T>,
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        val base = ClashMiSettings.sanitizeApiUrl(apiUrl)
        val fullUrl = "$base$path"
        val request = buildSafeRequest(
            url = fullUrl,
            secret = secret,
            method = method,
            body = body,
        ) ?: return@withContext ApiResult.Failure("Некорректный API URL или Secret")

        try {
            client.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    onSuccess(bodyText)
                } else {
                    val hint = when (response.code) {
                        401 -> "Ошибка 401: неверный Secret"
                        404 -> "Ошибка 404: группа или узел не найдены"
                        else -> "HTTP ${response.code}"
                    }
                    ApiResult.Failure(hint)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: ConnectException) {
            ApiResult.Failure("Нет связи с $base (включите External Controller в Clash Mi)")
        } catch (_: SocketTimeoutException) {
            ApiResult.Failure("Таймаут ответа от $base")
        } catch (t: Throwable) {
            val msg = t.localizedMessage?.takeIf { it.isNotBlank() }
                ?: t.javaClass.simpleName
            ApiResult.Failure(msg)
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun buildSafeRequest(
            url: String,
            secret: String,
            method: String = "GET",
            body: RequestBody? = null,
        ): Request? {
            val parsedUrl = url.toHttpUrlOrNull() ?: return null
            val cleanSecret = ClashMiSettings.sanitizeSecret(secret)

            return runCatching {
                val headersBuilder = Headers.Builder()
                    .add("Accept", "application/json")
                if (cleanSecret.isNotEmpty()) {
                    // Use addUnsafeNonAscii so UTF-8 / Cyrillic secrets never crash OkHttp's ASCII header check
                    headersBuilder.addUnsafeNonAscii("Authorization", "Bearer $cleanSecret")
                }

                Request.Builder()
                    .url(parsedUrl)
                    .headers(headersBuilder.build())
                    .method(method, body)
                    .build()
            }.getOrNull()
        }

        fun encodePathSegment(segment: String): String {
            return URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }

        fun isNoConnectionError(error: String?): Boolean {
            if (error.isNullOrBlank()) return false
            return error.contains("Нет связи с", ignoreCase = true) ||
                error.contains("Таймаут ответа от", ignoreCase = true) ||
                error.contains("Failed to connect", ignoreCase = true) ||
                error.contains("ECONNREFUSED", ignoreCase = true)
        }

        fun parseVersionJson(body: String): String? {
            return runCatching {
                val json = JSONObject(body)
                val version = json.optString("version").trim()
                version.ifEmpty { null }
            }.getOrNull()
        }

        fun parseCoreModeJson(body: String): String? {
            return runCatching {
                val json = JSONObject(body)
                val mode = json.optString("mode").trim().lowercase()
                mode.ifEmpty { null }
            }.getOrNull()
        }

        fun parseSelectorGroupsJson(body: String): List<ClashSelectorGroup>? {
            return runCatching {
                val root = JSONObject(body)
                val proxiesObj = root.optJSONObject("proxies") ?: return null
                val result = mutableListOf<ClashSelectorGroup>()
                val keys = proxiesObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val item = proxiesObj.optJSONObject(key) ?: continue
                    if (item.optString("type").equals("Selector", ignoreCase = true)) {
                        val name = item.optString("name").trim().ifEmpty { key }
                        val now = item.optString("now").trim()
                        val allArray = item.optJSONArray("all")
                        val allNodes = buildList {
                            if (allArray != null) {
                                for (i in 0 until allArray.length()) {
                                    val node = allArray.optString(i).trim()
                                    if (node.isNotEmpty()) add(node)
                                }
                            }
                        }
                        result.add(
                            ClashSelectorGroup(
                                name = name,
                                currentProxy = now,
                                allProxies = allNodes,
                            )
                        )
                    }
                }
                result.sortedBy { it.name.lowercase() }
            }.getOrNull()
        }
    }
}
