package com.example.network

import com.example.data.model.ClashMiSettings
import com.example.data.model.ClashSelectorGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ClashMiApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    sealed interface ApiResult<out T> {
        data class Success<T>(val data: T) : ApiResult<T>
        data class Failure(val message: String) : ApiResult<Nothing>
    }

    suspend fun fetchVersion(apiUrl: String, secret: String): ApiResult<String> =
        withContext(Dispatchers.IO) {
            val base = ClashMiSettings.sanitizeApiUrl(apiUrl)
            val request = buildRequest("$base/version", secret).get().build()
            execute(request) { body ->
                val version = parseVersionJson(body)
                if (version != null) {
                    ApiResult.Success(version)
                } else {
                    ApiResult.Failure("Некорректный ответ /version")
                }
            }
        }

    suspend fun fetchSelectorGroups(
        apiUrl: String,
        secret: String,
    ): ApiResult<List<ClashSelectorGroup>> = withContext(Dispatchers.IO) {
        val base = ClashMiSettings.sanitizeApiUrl(apiUrl)
        val request = buildRequest("$base/proxies", secret).get().build()
        execute(request) { body ->
            val groups = parseSelectorGroupsJson(body)
            if (groups != null) {
                ApiResult.Success(groups)
            } else {
                ApiResult.Failure("Некорректный ответ /proxies")
            }
        }
    }

    suspend fun switchProxy(
        apiUrl: String,
        secret: String,
        groupName: String,
        proxyName: String,
    ): ApiResult<Unit> = withContext(Dispatchers.IO) {
        val base = ClashMiSettings.sanitizeApiUrl(apiUrl)
        val encodedGroup = encodePathSegment(groupName)
        val payload = JSONObject().put("name", proxyName).toString()
        val requestBody = payload.toRequestBody(JSON_MEDIA_TYPE)
        val request = buildRequest("$base/proxies/$encodedGroup", secret)
            .put(requestBody)
            .build()

        execute(request) {
            ApiResult.Success(Unit)
        }
    }

    suspend fun fetchCoreMode(apiUrl: String, secret: String): ApiResult<String> =
        withContext(Dispatchers.IO) {
            val base = ClashMiSettings.sanitizeApiUrl(apiUrl)
            val request = buildRequest("$base/configs", secret).get().build()
            execute(request) { body ->
                val mode = parseCoreModeJson(body)
                if (mode != null) {
                    ApiResult.Success(mode)
                } else {
                    ApiResult.Failure("Некорректный ответ /configs")
                }
            }
        }

    suspend fun setCoreMode(
        apiUrl: String,
        secret: String,
        mode: String,
    ): ApiResult<Unit> = withContext(Dispatchers.IO) {
        val base = ClashMiSettings.sanitizeApiUrl(apiUrl)
        val normalizedMode = mode.trim().lowercase()
        val payload = JSONObject().put("mode", normalizedMode).toString()
        val requestBody = payload.toRequestBody(JSON_MEDIA_TYPE)
        val request = buildRequest("$base/configs", secret)
            .patch(requestBody)
            .build()
        execute(request) {
            ApiResult.Success(Unit)
        }
    }

    suspend fun closeAllConnections(apiUrl: String, secret: String): ApiResult<Unit> =
        withContext(Dispatchers.IO) {
            val base = ClashMiSettings.sanitizeApiUrl(apiUrl)
            val request = buildRequest("$base/connections", secret)
                .delete()
                .build()
            execute(request) {
                ApiResult.Success(Unit)
            }
        }

    private fun buildRequest(url: String, secret: String): Request.Builder {
        return Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .apply {
                val trimmedSecret = secret.trim()
                if (trimmedSecret.isNotEmpty()) {
                    header("Authorization", "Bearer $trimmedSecret")
                }
            }
    }

    private fun <T> execute(
        request: Request,
        onSuccess: (String) -> ApiResult<T>,
    ): ApiResult<T> {
        return try {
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
        } catch (e: Exception) {
            val msg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Нет связи с контроллером"
            ApiResult.Failure(msg)
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun encodePathSegment(segment: String): String {
            return URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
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
                    if (item.optString("type") == "Selector") {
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
