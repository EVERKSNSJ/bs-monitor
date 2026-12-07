package com.example.data.model

enum class WhitelistStatus {
    NO_WHITELIST,
    WHITELIST_ACTIVE,
    INTERNET_DOWN,
    WIFI_STANDBY,
    NO_NETWORK,
    CHECKING,
    IDLE;

    companion object {
        fun fromStored(value: String): WhitelistStatus =
            entries.firstOrNull { it.name == value } ?: IDLE
    }
}

enum class NetworkTransport {
    CELLULAR,
    WIFI,
    ETHERNET,
    NONE;

    companion object {
        fun fromStored(value: String): NetworkTransport =
            entries.firstOrNull { it.name == value } ?: NONE
    }
}

data class NetworkSnapshot(
    val transport: NetworkTransport,
    val isVpnActiveForApp: Boolean,
    val hasCellularInterface: Boolean,
)

data class ProbeResult(
    val status: WhitelistStatus,
    val transport: NetworkTransport,
    val isVpnActiveForApp: Boolean,
    val targetHost: String,
    val targetReachable: Boolean?,
    val latencyMs: Long?,
    val httpCode: Int?,
    val targetDetail: String,
    val baselineHost: String,
    val baselineReachable: Boolean?,
    val baselineLatencyMs: Long?,
    val baselineDetail: String,
    val detail: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

enum class AppTheme {
    NAVY,
    DARK,
    AMOLED,
    LIGHT;

    val isLight: Boolean
        get() = this == LIGHT

    companion object {
        fun fromStored(value: String?): AppTheme =
            entries.firstOrNull { it.name == value } ?: NAVY
    }
}

data class ReleaseUpdateInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val changelog: String,
    val apkDownloadUrl: String?,
    val releasePageUrl: String,
    val publishedAt: String,
) {
    val openUrl: String
        get() = apkDownloadUrl ?: releasePageUrl
}

sealed interface UpdateCheckUiState {
    data object Idle : UpdateCheckUiState
    data object Checking : UpdateCheckUiState
    data class Available(val release: ReleaseUpdateInfo) : UpdateCheckUiState
    data object UpToDate : UpdateCheckUiState
    data class Error(val message: String) : UpdateCheckUiState
}

data class MonitorSettings(
    val targetHost: String = DEFAULT_HOST,
    val baselineHost: String = DEFAULT_BASELINE_HOST,
    val intervalSeconds: Int = DEFAULT_INTERVAL_SECONDS,
    val timeoutSeconds: Int = DEFAULT_TIMEOUT_SECONDS,
    val mobileOnly: Boolean = true,
    val autoStartOnBoot: Boolean = false,
    val loggingEnabled: Boolean = true,
    val appTheme: AppTheme = AppTheme.NAVY,
    val autoCheckUpdates: Boolean = true,
    val skippedUpdateTag: String? = null,
) {
    companion object {
        const val DEFAULT_HOST = "google.com"
        const val DEFAULT_BASELINE_HOST = "ya.ru"
        const val DEFAULT_INTERVAL_SECONDS = 60
        const val DEFAULT_TIMEOUT_SECONDS = 5

        private val HOST_REGEX = Regex(
            "^(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,}$|^(\\d{1,3}\\.){3}\\d{1,3}$"
        )

        fun sanitizeHost(raw: String): String {
            return raw.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
                .substringBefore("?")
                .substringBefore("#")
                .trim()
                .lowercase()
        }

        fun isValidHost(raw: String): Boolean {
            val clean = sanitizeHost(raw)
            if (clean.isEmpty() || clean.length > 253) return false
            if (!HOST_REGEX.matches(clean)) return false
            if (clean.all { it.isDigit() || it == '.' }) {
                val parts = clean.split('.')
                return parts.size == 4 && parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }
            }
            return true
        }
    }
}

data class MonitorLiveState(
    val isServiceRunning: Boolean = false,
    val isCheckingNow: Boolean = false,
    val lastResult: ProbeResult? = null,
    val nextCheckAtMs: Long? = null,
    val currentNetwork: NetworkSnapshot = NetworkSnapshot(
        transport = NetworkTransport.NONE,
        isVpnActiveForApp = false,
        hasCellularInterface = false,
    ),
    val checksInSession: Int = 0,
)
