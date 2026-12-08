package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

data class ClashRule(
    val groupName: String,
    val normalProxy: String,
    val whitelistProxy: String,
)

data class ClashSelectorGroup(
    val name: String,
    val currentProxy: String,
    val allProxies: List<String>,
)

enum class ClashMode {
    NORMAL,
    WHITELIST,
    DIRECT_WIFI,
    VPN_SLOT_OFF,
    STANDBY,
}

enum class WifiVpnDisableMode {
    STOP_SLOT,
    DIRECT_API;

    companion object {
        fun fromStored(raw: String?): WifiVpnDisableMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STOP_SLOT
        }
    }
}

data class ClashMiSettings(
    val enabled: Boolean = false,
    val apiUrl: String = DEFAULT_API_URL,
    val secret: String = "",
    val debounceCount: Int = DEFAULT_DEBOUNCE_COUNT,
    val closeConnectionsOnSwitch: Boolean = true,
    val switchToNormalOnWifi: Boolean = true,
    val disableVpnOnWifi: Boolean = false,
    val wifiVpnDisableMode: WifiVpnDisableMode = WifiVpnDisableMode.STOP_SLOT,
    val vpnBypassedForWifi: Boolean = false,
    val savedCoreModeBeforeWifi: String = DEFAULT_CORE_MODE,
    val rules: List<ClashRule> = emptyList(),
) {
    companion object {
        const val DEFAULT_API_URL = "http://127.0.0.1:9090"
        const val DEFAULT_DEBOUNCE_COUNT = 2
        const val MIN_DEBOUNCE = 1
        const val MAX_DEBOUNCE = 5
        const val DEFAULT_CORE_MODE = "rule"
        const val DIRECT_CORE_MODE = "direct"

        fun sanitizeRestoreCoreMode(raw: String?): String {
            return when (raw?.trim()?.lowercase()) {
                "global" -> "global"
                else -> DEFAULT_CORE_MODE
            }
        }

        fun sanitizeSecret(raw: String): String {
            return raw
                .replace("\r", "")
                .replace("\n", "")
                .trim()
        }

        fun sanitizeApiUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return DEFAULT_API_URL
            return if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "http://$trimmed"
            }
        }

        fun isValidApiUrl(raw: String): Boolean {
            val normalized = sanitizeApiUrl(raw)
            return (normalized.startsWith("http://") || normalized.startsWith("https://")) &&
                normalized.substringAfter("://").isNotBlank() &&
                !normalized.contains(' ')
        }

        fun encodeRulesJson(rules: List<ClashRule>): String {
            val array = JSONArray()
            rules.forEach { rule ->
                array.put(
                    JSONObject()
                        .put("groupName", rule.groupName)
                        .put("normalProxy", rule.normalProxy)
                        .put("whitelistProxy", rule.whitelistProxy)
                )
            }
            return array.toString()
        }

        fun decodeRulesJson(raw: String?): List<ClashRule> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val group = obj.optString("groupName").trim()
                        val normal = obj.optString("normalProxy").trim()
                        val whitelist = obj.optString("whitelistProxy").trim()
                        if (group.isNotEmpty() && normal.isNotEmpty() && whitelist.isNotEmpty()) {
                            add(ClashRule(group, normal, whitelist))
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

data class ClashRuntimeState(
    val activeMode: ClashMode = ClashMode.STANDBY,
    val pendingMode: ClashMode? = null,
    val pendingStreak: Int = 0,
    val requiredDebounce: Int = ClashMiSettings.DEFAULT_DEBOUNCE_COUNT,
    val isSwitching: Boolean = false,
    val lastSwitchAtMs: Long? = null,
    val lastSwitchSummary: String? = null,
    val lastError: String? = null,
)

sealed interface ClashConnectionUiState {
    data object Idle : ClashConnectionUiState
    data object Loading : ClashConnectionUiState
    data class Connected(
        val version: String,
        val groups: List<ClashSelectorGroup>,
    ) : ClashConnectionUiState
    data class Error(val message: String) : ClashConnectionUiState
}
