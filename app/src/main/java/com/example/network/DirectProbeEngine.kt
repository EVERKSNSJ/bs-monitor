package com.example.network

import android.net.Network
import com.example.data.model.MonitorSettings
import com.example.data.model.NetworkTransport
import com.example.data.model.ProbeResult
import com.example.data.model.WhitelistStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * Performs parallel direct HTTPS reachability probes strictly inside this app's own process/UID:
 * 1) Target host (default: google.com) — checks whether external internet is unrestricted.
 * 2) Baseline host (default: ya.ru) — checks whether internet itself is alive vs completely shut down.
 *
 * Classification:
 * - target reachable => NO_WHITELIST ("Нет БС")
 * - target blocked + baseline reachable => WHITELIST_ACTIVE ("Есть БС")
 * - target blocked + baseline unreachable => INTERNET_DOWN ("Нет интернета")
 */
class DirectProbeEngine(
    private val networkInspector: NetworkInspector,
) {

    private data class SingleProbeOutcome(
        val reachable: Boolean,
        val latencyMs: Long?,
        val httpCode: Int?,
        val detail: String,
    )

    suspend fun runProbe(settings: MonitorSettings): ProbeResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val snapshot = networkInspector.currentSnapshot()
        val cleanTarget = MonitorSettings.sanitizeHost(settings.targetHost)
            .ifEmpty { MonitorSettings.DEFAULT_HOST }
        val cleanBaseline = MonitorSettings.sanitizeHost(settings.baselineHost)
            .ifEmpty { MonitorSettings.DEFAULT_BASELINE_HOST }

        if (snapshot.transport == NetworkTransport.NONE) {
            return@withContext ProbeResult(
                status = WhitelistStatus.NO_NETWORK,
                transport = NetworkTransport.NONE,
                isVpnActiveForApp = snapshot.isVpnActiveForApp,
                targetHost = cleanTarget,
                targetReachable = null,
                latencyMs = null,
                httpCode = null,
                targetDetail = "Нет сети",
                baselineHost = cleanBaseline,
                baselineReachable = null,
                baselineLatencyMs = null,
                baselineDetail = "Нет сети",
                detail = "Нет активного сетевого интерфейса",
                timestampMs = now,
            )
        }

        if (settings.mobileOnly && snapshot.transport != NetworkTransport.CELLULAR) {
            val detailText = when (snapshot.transport) {
                NetworkTransport.WIFI -> "Подключен Wi-Fi · пауза до мобильной сети"
                NetworkTransport.ETHERNET -> "Подключен Ethernet · пауза до мобильной сети"
                else -> "Ожидание мобильного интернета"
            }
            return@withContext ProbeResult(
                status = WhitelistStatus.WIFI_STANDBY,
                transport = snapshot.transport,
                isVpnActiveForApp = snapshot.isVpnActiveForApp,
                targetHost = cleanTarget,
                targetReachable = null,
                latencyMs = null,
                httpCode = null,
                targetDetail = "Пауза (Wi-Fi)",
                baselineHost = cleanBaseline,
                baselineReachable = null,
                baselineLatencyMs = null,
                baselineDetail = "Пауза (Wi-Fi)",
                detail = detailText,
                timestampMs = now,
            )
        }

        val boundCellularNetwork: Network? =
            if (snapshot.transport == NetworkTransport.CELLULAR && !snapshot.isVpnActiveForApp) {
                networkInspector.findNonVpnCellularNetwork()
            } else {
                null
            }

        val (targetOutcome, baselineOutcome) = coroutineScope {
            val targetDeferred = async(Dispatchers.IO) {
                probeSingleHost(cleanTarget, settings.timeoutSeconds, boundCellularNetwork)
            }
            val baselineDeferred = async(Dispatchers.IO) {
                probeSingleHost(cleanBaseline, settings.timeoutSeconds, boundCellularNetwork)
            }
            targetDeferred.await() to baselineDeferred.await()
        }

        val combinedStatus = classifyDualProbe(
            targetReachable = targetOutcome.reachable,
            baselineReachable = baselineOutcome.reachable,
        )

        val targetSummary = if (targetOutcome.reachable && targetOutcome.latencyMs != null) {
            "$cleanTarget: ${targetOutcome.latencyMs} мс"
        } else {
            "$cleanTarget: ${targetOutcome.detail}"
        }
        val baselineSummary = if (baselineOutcome.reachable && baselineOutcome.latencyMs != null) {
            "$cleanBaseline: ${baselineOutcome.latencyMs} мс"
        } else {
            "$cleanBaseline: ${baselineOutcome.detail}"
        }

        ProbeResult(
            status = combinedStatus,
            transport = snapshot.transport,
            isVpnActiveForApp = snapshot.isVpnActiveForApp,
            targetHost = cleanTarget,
            targetReachable = targetOutcome.reachable,
            latencyMs = targetOutcome.latencyMs,
            httpCode = targetOutcome.httpCode,
            targetDetail = targetOutcome.detail,
            baselineHost = cleanBaseline,
            baselineReachable = baselineOutcome.reachable,
            baselineLatencyMs = baselineOutcome.latencyMs,
            baselineDetail = baselineOutcome.detail,
            detail = "$targetSummary · $baselineSummary",
            timestampMs = System.currentTimeMillis(),
        )
    }

    private fun probeSingleHost(
        cleanHost: String,
        timeoutSeconds: Int,
        boundNetwork: Network?,
    ): SingleProbeOutcome {
        val client = buildFreshClient(
            timeoutSeconds = timeoutSeconds,
            boundNetwork = boundNetwork,
        )
        val probeUrl = buildProbeUrl(cleanHost)
        val startNs = System.nanoTime()

        return try {
            val responseCode = executeDirectRequest(client, probeUrl, cleanHost)
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)

            if (isResponseGenuine(cleanHost, responseCode)) {
                SingleProbeOutcome(
                    reachable = true,
                    latencyMs = elapsedMs,
                    httpCode = responseCode,
                    detail = "HTTP $responseCode · $elapsedMs мс",
                )
            } else {
                SingleProbeOutcome(
                    reachable = false,
                    latencyMs = elapsedMs,
                    httpCode = responseCode,
                    detail = "HTTP $responseCode",
                )
            }
        } catch (_: SocketTimeoutException) {
            SingleProbeOutcome(
                reachable = false,
                latencyMs = null,
                httpCode = null,
                detail = "таймаут",
            )
        } catch (_: UnknownHostException) {
            SingleProbeOutcome(
                reachable = false,
                latencyMs = null,
                httpCode = null,
                detail = "нет DNS",
            )
        } catch (_: SSLException) {
            SingleProbeOutcome(
                reachable = false,
                latencyMs = null,
                httpCode = null,
                detail = "сброс TLS",
            )
        } catch (_: IOException) {
            SingleProbeOutcome(
                reachable = false,
                latencyMs = null,
                httpCode = null,
                detail = "сброс",
            )
        } finally {
            client.connectionPool.evictAll()
        }
    }

    private fun buildFreshClient(
        timeoutSeconds: Int,
        boundNetwork: Network?,
    ): OkHttpClient {
        val timeout = timeoutSeconds.toLong().coerceIn(2L, 15L)
        val builder = OkHttpClient.Builder()
            .connectTimeout(timeout, TimeUnit.SECONDS)
            .readTimeout(timeout, TimeUnit.SECONDS)
            .writeTimeout(timeout, TimeUnit.SECONDS)
            .callTimeout(timeout + 1L, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))

        if (boundNetwork != null) {
            builder.socketFactory(boundNetwork.socketFactory)
            builder.dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    return try {
                        boundNetwork.getAllByName(hostname).toList()
                    } catch (_: Exception) {
                        Dns.SYSTEM.lookup(hostname)
                    }
                }
            })
        }

        return builder.build()
    }

    private fun executeDirectRequest(
        client: OkHttpClient,
        url: String,
        host: String,
    ): Int {
        val useGetFor204 = host == "google.com" || host == "www.google.com"
        val primaryRequest = Request.Builder()
            .url(url)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Connection", "close")
            .header("User-Agent", "BSMonitor/1.0")
            .apply {
                if (useGetFor204) get() else head()
            }
            .build()

        client.newCall(primaryRequest).execute().use { response ->
            if (!useGetFor204 && response.code == 405) {
                val fallbackGet = primaryRequest.newBuilder().get().build()
                client.newCall(fallbackGet).execute().use { getResponse ->
                    return getResponse.code
                }
            }
            return response.code
        }
    }

    companion object {
        fun classifyDualProbe(
            targetReachable: Boolean,
            baselineReachable: Boolean,
        ): WhitelistStatus {
            return when {
                targetReachable -> WhitelistStatus.NO_WHITELIST
                baselineReachable -> WhitelistStatus.WHITELIST_ACTIVE
                else -> WhitelistStatus.INTERNET_DOWN
            }
        }

        fun buildProbeUrl(cleanHost: String): String {
            return if (cleanHost == "google.com" || cleanHost == "www.google.com") {
                "https://www.google.com/generate_204"
            } else {
                "https://$cleanHost/"
            }
        }

        fun isResponseGenuine(cleanHost: String, httpCode: Int): Boolean {
            return if (cleanHost == "google.com" || cleanHost == "www.google.com") {
                httpCode == 204 || httpCode == 200
            } else {
                httpCode in 200..399
            }
        }
    }
}
