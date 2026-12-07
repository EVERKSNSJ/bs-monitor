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
import com.example.data.model.MonitorSettings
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
}
