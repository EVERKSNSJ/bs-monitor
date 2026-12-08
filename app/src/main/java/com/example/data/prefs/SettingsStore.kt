package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppTheme
import com.example.data.model.ClashMiSettings
import com.example.data.model.ClashRule
import com.example.data.model.MonitorSettings
import com.example.data.model.WifiVpnDisableMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.monitorDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "bs_monitor_settings"
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val TARGET_HOST = stringPreferencesKey("target_host")
        val BASELINE_HOST = stringPreferencesKey("baseline_host")
        val INTERVAL_SECONDS = intPreferencesKey("interval_seconds")
        val TIMEOUT_SECONDS = intPreferencesKey("timeout_seconds")
        val MOBILE_ONLY = booleanPreferencesKey("mobile_only")
        val AUTO_START_ON_BOOT = booleanPreferencesKey("auto_start_on_boot")
        val LOGGING_ENABLED = booleanPreferencesKey("logging_enabled")
        val APP_THEME = stringPreferencesKey("app_theme")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")
        val CLASH_ENABLED = booleanPreferencesKey("clash_enabled")
        val CLASH_API_URL = stringPreferencesKey("clash_api_url")
        val CLASH_SECRET = stringPreferencesKey("clash_secret")
        val CLASH_DEBOUNCE_COUNT = intPreferencesKey("clash_debounce_count")
        val CLASH_CLOSE_CONNECTIONS = booleanPreferencesKey("clash_close_connections")
        val CLASH_SWITCH_WIFI = booleanPreferencesKey("clash_switch_wifi")
        val CLASH_DISABLE_VPN_ON_WIFI = booleanPreferencesKey("clash_disable_vpn_on_wifi")
        val CLASH_WIFI_VPN_DISABLE_MODE = stringPreferencesKey("clash_wifi_vpn_disable_mode")
        val CLASH_VPN_BYPASSED_FOR_WIFI = booleanPreferencesKey("clash_vpn_bypassed_for_wifi")
        val CLASH_SAVED_CORE_MODE = stringPreferencesKey("clash_saved_core_mode")
        val CLASH_RULES_JSON = stringPreferencesKey("clash_rules_json")
    }

    val settingsFlow: Flow<MonitorSettings> = context.monitorDataStore.data.map { prefs ->
        MonitorSettings(
            targetHost = prefs[Keys.TARGET_HOST] ?: MonitorSettings.DEFAULT_HOST,
            baselineHost = prefs[Keys.BASELINE_HOST] ?: MonitorSettings.DEFAULT_BASELINE_HOST,
            intervalSeconds = prefs[Keys.INTERVAL_SECONDS] ?: MonitorSettings.DEFAULT_INTERVAL_SECONDS,
            timeoutSeconds = prefs[Keys.TIMEOUT_SECONDS] ?: MonitorSettings.DEFAULT_TIMEOUT_SECONDS,
            mobileOnly = prefs[Keys.MOBILE_ONLY] ?: true,
            autoStartOnBoot = prefs[Keys.AUTO_START_ON_BOOT] ?: false,
            loggingEnabled = prefs[Keys.LOGGING_ENABLED] ?: true,
            appTheme = AppTheme.fromStored(prefs[Keys.APP_THEME]),
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            skippedUpdateTag = prefs[Keys.SKIPPED_UPDATE_TAG],
        )
    }

    val clashSettingsFlow: Flow<ClashMiSettings> = context.monitorDataStore.data.map { prefs ->
        ClashMiSettings(
            enabled = prefs[Keys.CLASH_ENABLED] ?: false,
            apiUrl = prefs[Keys.CLASH_API_URL] ?: ClashMiSettings.DEFAULT_API_URL,
            secret = prefs[Keys.CLASH_SECRET] ?: "",
            debounceCount = (prefs[Keys.CLASH_DEBOUNCE_COUNT] ?: ClashMiSettings.DEFAULT_DEBOUNCE_COUNT)
                .coerceIn(ClashMiSettings.MIN_DEBOUNCE, ClashMiSettings.MAX_DEBOUNCE),
            closeConnectionsOnSwitch = prefs[Keys.CLASH_CLOSE_CONNECTIONS] ?: true,
            switchToNormalOnWifi = prefs[Keys.CLASH_SWITCH_WIFI] ?: true,
            disableVpnOnWifi = prefs[Keys.CLASH_DISABLE_VPN_ON_WIFI] ?: false,
            wifiVpnDisableMode = WifiVpnDisableMode.fromStored(prefs[Keys.CLASH_WIFI_VPN_DISABLE_MODE]),
            vpnBypassedForWifi = prefs[Keys.CLASH_VPN_BYPASSED_FOR_WIFI] ?: false,
            savedCoreModeBeforeWifi = ClashMiSettings.sanitizeRestoreCoreMode(prefs[Keys.CLASH_SAVED_CORE_MODE]),
            rules = ClashMiSettings.decodeRulesJson(prefs[Keys.CLASH_RULES_JSON]),
        )
    }

    suspend fun updateTargetHost(host: String) {
        val clean = MonitorSettings.sanitizeHost(host)
        if (MonitorSettings.isValidHost(clean)) {
            context.monitorDataStore.edit { it[Keys.TARGET_HOST] = clean }
        }
    }

    suspend fun updateBaselineHost(host: String) {
        val clean = MonitorSettings.sanitizeHost(host)
        if (MonitorSettings.isValidHost(clean)) {
            context.monitorDataStore.edit { it[Keys.BASELINE_HOST] = clean }
        }
    }

    suspend fun updateIntervalSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(15, 600)
        context.monitorDataStore.edit { it[Keys.INTERVAL_SECONDS] = clamped }
    }

    suspend fun updateTimeoutSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(2, 15)
        context.monitorDataStore.edit { it[Keys.TIMEOUT_SECONDS] = clamped }
    }

    suspend fun updateMobileOnly(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.MOBILE_ONLY] = enabled }
    }

    suspend fun updateAutoStartOnBoot(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.AUTO_START_ON_BOOT] = enabled }
    }

    suspend fun updateLoggingEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.LOGGING_ENABLED] = enabled }
    }

    suspend fun updateAppTheme(theme: AppTheme) {
        context.monitorDataStore.edit { it[Keys.APP_THEME] = theme.name }
    }

    suspend fun updateAutoCheckUpdates(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun updateSkippedUpdateTag(tag: String?) {
        context.monitorDataStore.edit { prefs ->
            if (tag.isNullOrBlank()) {
                prefs.remove(Keys.SKIPPED_UPDATE_TAG)
            } else {
                prefs[Keys.SKIPPED_UPDATE_TAG] = tag
            }
        }
    }

    suspend fun updateClashEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.CLASH_ENABLED] = enabled }
    }

    suspend fun updateClashApiUrl(rawUrl: String) {
        if (ClashMiSettings.isValidApiUrl(rawUrl)) {
            context.monitorDataStore.edit {
                it[Keys.CLASH_API_URL] = ClashMiSettings.sanitizeApiUrl(rawUrl)
            }
        }
    }

    suspend fun updateClashSecret(secret: String) {
        context.monitorDataStore.edit {
            it[Keys.CLASH_SECRET] = ClashMiSettings.sanitizeSecret(secret)
        }
    }

    suspend fun updateClashDebounceCount(count: Int) {
        val clamped = count.coerceIn(ClashMiSettings.MIN_DEBOUNCE, ClashMiSettings.MAX_DEBOUNCE)
        context.monitorDataStore.edit { it[Keys.CLASH_DEBOUNCE_COUNT] = clamped }
    }

    suspend fun updateClashCloseConnections(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.CLASH_CLOSE_CONNECTIONS] = enabled }
    }

    suspend fun updateClashSwitchOnWifi(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.CLASH_SWITCH_WIFI] = enabled }
    }

    suspend fun updateClashDisableVpnOnWifi(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.CLASH_DISABLE_VPN_ON_WIFI] = enabled }
    }

    suspend fun updateClashWifiVpnDisableMode(mode: WifiVpnDisableMode) {
        context.monitorDataStore.edit { it[Keys.CLASH_WIFI_VPN_DISABLE_MODE] = mode.name }
    }

    suspend fun updateClashWifiBypassState(
        bypassed: Boolean,
        savedCoreMode: String? = null,
    ) {
        context.monitorDataStore.edit { prefs ->
            prefs[Keys.CLASH_VPN_BYPASSED_FOR_WIFI] = bypassed
            if (savedCoreMode != null) {
                prefs[Keys.CLASH_SAVED_CORE_MODE] = ClashMiSettings.sanitizeRestoreCoreMode(savedCoreMode)
            }
        }
    }

    suspend fun addClashRule(rule: ClashRule) {
        val group = rule.groupName.trim()
        val normal = rule.normalProxy.trim()
        val whitelist = rule.whitelistProxy.trim()
        if (group.isEmpty() || normal.isEmpty() || whitelist.isEmpty()) return

        context.monitorDataStore.edit { prefs ->
            val current = ClashMiSettings.decodeRulesJson(prefs[Keys.CLASH_RULES_JSON])
            val updated = current.filterNot { it.groupName.equals(group, ignoreCase = true) } +
                ClashRule(group, normal, whitelist)
            prefs[Keys.CLASH_RULES_JSON] = ClashMiSettings.encodeRulesJson(updated)
        }
    }

    suspend fun removeClashRule(groupName: String) {
        context.monitorDataStore.edit { prefs ->
            val current = ClashMiSettings.decodeRulesJson(prefs[Keys.CLASH_RULES_JSON])
            val updated = current.filterNot { it.groupName == groupName }
            prefs[Keys.CLASH_RULES_JSON] = ClashMiSettings.encodeRulesJson(updated)
        }
    }
}
