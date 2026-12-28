package com.example

import com.example.data.model.AppTheme
import com.example.data.model.ClashMiSettings
import com.example.data.model.ClashMode
import com.example.data.model.MonitorSettings
import com.example.data.model.NetworkTransport
import com.example.data.model.WhitelistStatus
import com.example.data.model.WifiVpnDisableMode
import com.example.network.ClashMiApiClient
import com.example.network.DirectProbeEngine
import com.example.network.GitHubUpdateChecker
import com.example.service.ClashAutoSwitchController
import com.example.service.ClashVpnSlotController
import com.example.service.MonitoringService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun sanitizeAndValidateHosts() {
        assertEquals("google.com", MonitorSettings.sanitizeHost("https://Google.com/path?a=1"))
        assertEquals("ya.ru", MonitorSettings.sanitizeHost("https://ya.ru/"))
        assertTrue(MonitorSettings.isValidHost("google.com"))
        assertTrue(MonitorSettings.isValidHost("ya.ru"))
        assertTrue(MonitorSettings.isValidHost("1.1.1.1"))
        assertFalse(MonitorSettings.isValidHost(""))
        assertFalse(MonitorSettings.isValidHost("not a host"))
        assertFalse(MonitorSettings.isValidHost("999.999.1.1"))
    }

    @Test
    fun probeUrlAndGenuineResponseLogic() {
        assertEquals("https://www.google.com/generate_204", DirectProbeEngine.buildProbeUrl("google.com"))
        assertEquals("https://ya.ru/", DirectProbeEngine.buildProbeUrl("ya.ru"))
        assertEquals("https://1.1.1.1/", DirectProbeEngine.buildProbeUrl("1.1.1.1"))

        assertTrue(DirectProbeEngine.isResponseGenuine("google.com", 204))
        assertTrue(DirectProbeEngine.isResponseGenuine("google.com", 200))
        assertFalse(DirectProbeEngine.isResponseGenuine("google.com", 302))
        assertFalse(DirectProbeEngine.isResponseGenuine("google.com", 403))

        assertTrue(DirectProbeEngine.isResponseGenuine("ya.ru", 200))
        assertTrue(DirectProbeEngine.isResponseGenuine("ya.ru", 302))
        assertFalse(DirectProbeEngine.isResponseGenuine("ya.ru", 451))
    }

    @Test
    fun dualProbeClassificationDistinguishesWhitelistVsInternetOutage() {
        assertEquals(
            WhitelistStatus.NO_WHITELIST,
            DirectProbeEngine.classifyDualProbe(targetReachable = true, baselineReachable = true),
        )
        assertEquals(
            WhitelistStatus.NO_WHITELIST,
            DirectProbeEngine.classifyDualProbe(targetReachable = true, baselineReachable = false),
        )
        assertEquals(
            WhitelistStatus.WHITELIST_ACTIVE,
            DirectProbeEngine.classifyDualProbe(targetReachable = false, baselineReachable = true),
        )
        assertEquals(
            WhitelistStatus.INTERNET_DOWN,
            DirectProbeEngine.classifyDualProbe(targetReachable = false, baselineReachable = false),
        )
    }

    @Test
    fun defaultSettingsAndThemeParsing() {
        val defaults = MonitorSettings()
        assertEquals(AppTheme.NAVY, defaults.appTheme)
        assertTrue(defaults.loggingEnabled)
        assertFalse(defaults.autoStartOnBoot)
        assertTrue(defaults.autoCheckUpdates)

        assertEquals(AppTheme.NAVY, AppTheme.fromStored(null))
        assertEquals(AppTheme.NAVY, AppTheme.fromStored("UNKNOWN"))
        assertEquals(AppTheme.DARK, AppTheme.fromStored("DARK"))
        assertEquals(AppTheme.AMOLED, AppTheme.fromStored("AMOLED"))
        assertEquals(AppTheme.LIGHT, AppTheme.fromStored("LIGHT"))
        assertTrue(AppTheme.LIGHT.isLight)
        assertFalse(AppTheme.NAVY.isLight)
        assertFalse(AppTheme.AMOLED.isLight)
    }

    @Test
    fun gitHubReleaseVersionComparisonAndUrlValidation() {
        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("1.0.0", "v1.0.1"))
        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("1.0.2", "v1.0.10"))
        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("1.0.9", "v1.1.0"))
        assertFalse(GitHubUpdateChecker.isRemoteVersionNewer("1.0.5", "v1.0.5"))
        assertFalse(GitHubUpdateChecker.isRemoteVersionNewer("1.2.0", "v1.0.9"))

        assertTrue(
            GitHubUpdateChecker.isSafeGitHubUrl(
                "https://github.com/EVERKSNSJ/bs-monitor/releases/download/v1.0.1/BS-Monitor.apk"
            )
        )
        assertFalse(GitHubUpdateChecker.isSafeGitHubUrl("http://evil.example.com/app.apk"))
        assertFalse(GitHubUpdateChecker.isSafeGitHubUrl("javascript:alert(1)"))

        assertEquals(
            "v1.0.3",
            GitHubUpdateChecker.extractTagFromReleaseLocation(
                "https://github.com/EVERKSNSJ/bs-monitor/releases/tag/v1.0.3"
            ),
        )
        assertEquals(
            null,
            GitHubUpdateChecker.extractTagFromReleaseLocation(
                "https://github.com/EVERKSNSJ/bs-monitor/releases"
            ),
        )
        assertEquals(
            "https://github.com/EVERKSNSJ/bs-monitor/releases/download/v1.0.3/BS-Monitor-v1.0.3.apk",
            GitHubUpdateChecker.extractApkDownloadUrlFromHtml(
                """<a href="/EVERKSNSJ/bs-monitor/releases/download/v1.0.3/BS-Monitor-v1.0.3.apk">apk</a>"""
            ),
        )
    }

    @Test
    fun clashMiPathEncodingAndApiUrlSanitization() {
        assertEquals(
            "Proxy%20Group%20%2F%20Test",
            ClashMiApiClient.encodePathSegment("Proxy Group / Test"),
        )
        assertFalse(ClashMiApiClient.encodePathSegment("My Proxy Group").contains('+'))

        assertEquals("http://127.0.0.1:9090", ClashMiSettings.sanitizeApiUrl(""))
        assertEquals("http://127.0.0.1:9090", ClashMiSettings.sanitizeApiUrl("127.0.0.1:9090/"))
        assertEquals("http://localhost:9090", ClashMiSettings.sanitizeApiUrl("http://localhost:9090///"))
        assertTrue(ClashMiSettings.isValidApiUrl("http://127.0.0.1:9090"))
        assertFalse(ClashMiSettings.isValidApiUrl("http://127.0.0.1:9090 bad"))
    }

    @Test
    fun clashMiAutoSwitchDebounceAndWifiLogic() {
        // 1st WHITELIST_ACTIVE tick with debounce=2 -> pending streak 1, no switch yet
        val tick1 = ClashAutoSwitchController.evaluateDebounceStep(
            probeStatus = WhitelistStatus.WHITELIST_ACTIVE,
            currentActiveMode = ClashMode.STANDBY,
            currentPendingMode = null,
            currentPendingStreak = 0,
            debounceCount = 2,
            switchToNormalOnWifi = true,
        )
        assertEquals(ClashMode.WHITELIST, tick1.nextPendingMode)
        assertEquals(1, tick1.nextPendingStreak)
        assertNull(tick1.modeToSwitchNow)

        // 2nd WHITELIST_ACTIVE tick -> triggers switch to WHITELIST
        val tick2 = ClashAutoSwitchController.evaluateDebounceStep(
            probeStatus = WhitelistStatus.WHITELIST_ACTIVE,
            currentActiveMode = ClashMode.STANDBY,
            currentPendingMode = tick1.nextPendingMode,
            currentPendingStreak = tick1.nextPendingStreak,
            debounceCount = 2,
            switchToNormalOnWifi = true,
        )
        assertNull(tick2.nextPendingMode)
        assertEquals(0, tick2.nextPendingStreak)
        assertEquals(ClashMode.WHITELIST, tick2.modeToSwitchNow)

        // Already in WHITELIST -> no duplicate switch
        val alreadyActive = ClashAutoSwitchController.evaluateDebounceStep(
            probeStatus = WhitelistStatus.WHITELIST_ACTIVE,
            currentActiveMode = ClashMode.WHITELIST,
            currentPendingMode = null,
            currentPendingStreak = 0,
            debounceCount = 2,
            switchToNormalOnWifi = true,
        )
        assertNull(alreadyActive.modeToSwitchNow)
        assertEquals(0, alreadyActive.nextPendingStreak)

        // INTERNET_DOWN & NO_NETWORK -> do not switch, reset pending streak
        val outage = ClashAutoSwitchController.evaluateDebounceStep(
            probeStatus = WhitelistStatus.INTERNET_DOWN,
            currentActiveMode = ClashMode.WHITELIST,
            currentPendingMode = ClashMode.NORMAL,
            currentPendingStreak = 1,
            debounceCount = 2,
            switchToNormalOnWifi = true,
        )
        assertNull(outage.modeToSwitchNow)
        assertNull(outage.nextPendingMode)
        assertEquals(0, outage.nextPendingStreak)

        val noNet = ClashAutoSwitchController.evaluateDebounceStep(
            probeStatus = WhitelistStatus.NO_NETWORK,
            currentActiveMode = ClashMode.NORMAL,
            currentPendingMode = ClashMode.WHITELIST,
            currentPendingStreak = 1,
            debounceCount = 2,
            switchToNormalOnWifi = true,
        )
        assertNull(noNet.modeToSwitchNow)
        assertEquals(0, noNet.nextPendingStreak)

        // WIFI_STANDBY with switchToNormalOnWifi = true -> immediate switch to NORMAL without debounce
        val wifiReturn = ClashAutoSwitchController.evaluateDebounceStep(
            probeStatus = WhitelistStatus.WIFI_STANDBY,
            currentActiveMode = ClashMode.WHITELIST,
            currentPendingMode = null,
            currentPendingStreak = 0,
            debounceCount = 3,
            switchToNormalOnWifi = true,
        )
        assertEquals(ClashMode.NORMAL, wifiReturn.modeToSwitchNow)
        assertEquals(0, wifiReturn.nextPendingStreak)

        // WIFI_STANDBY with switchToNormalOnWifi = false -> no switch
        val wifiNoReturn = ClashAutoSwitchController.evaluateDebounceStep(
            probeStatus = WhitelistStatus.WIFI_STANDBY,
            currentActiveMode = ClashMode.WHITELIST,
            currentPendingMode = null,
            currentPendingStreak = 0,
            debounceCount = 3,
            switchToNormalOnWifi = false,
        )
        assertNull(wifiNoReturn.modeToSwitchNow)
    }

    @Test
    fun clashMiWifiVpnBypassAndRestoreLogic() {
        assertEquals("rule", ClashMiSettings.sanitizeRestoreCoreMode(null))
        assertEquals("rule", ClashMiSettings.sanitizeRestoreCoreMode("direct"))
        assertEquals("rule", ClashMiSettings.sanitizeRestoreCoreMode("RULE"))
        assertEquals("global", ClashMiSettings.sanitizeRestoreCoreMode("Global"))

        // Connecting to Wi-Fi with disableVpnOnWifi=true -> immediately enable Direct mode
        assertEquals(
            ClashAutoSwitchController.WifiVpnAction.ENABLE_DIRECT,
            ClashAutoSwitchController.evaluateWifiVpnBypass(
                transport = NetworkTransport.WIFI,
                probeStatus = WhitelistStatus.WIFI_STANDBY,
                disableVpnOnWifi = true,
                isCurrentlyBypassed = false,
            ),
        )

        // Works on Wi-Fi even if mobileOnly=false (probeStatus is NO_WHITELIST on WIFI transport)
        assertEquals(
            ClashAutoSwitchController.WifiVpnAction.ENABLE_DIRECT,
            ClashAutoSwitchController.evaluateWifiVpnBypass(
                transport = NetworkTransport.WIFI,
                probeStatus = WhitelistStatus.NO_WHITELIST,
                disableVpnOnWifi = true,
                isCurrentlyBypassed = false,
            ),
        )

        // Already bypassed on Wi-Fi -> no duplicate PATCH
        assertEquals(
            ClashAutoSwitchController.WifiVpnAction.NONE,
            ClashAutoSwitchController.evaluateWifiVpnBypass(
                transport = NetworkTransport.WIFI,
                probeStatus = WhitelistStatus.WIFI_STANDBY,
                disableVpnOnWifi = true,
                isCurrentlyBypassed = true,
            ),
        )

        // Leaving Wi-Fi to mobile data -> immediately restore VPN mode
        assertEquals(
            ClashAutoSwitchController.WifiVpnAction.RESTORE_VPN,
            ClashAutoSwitchController.evaluateWifiVpnBypass(
                transport = NetworkTransport.CELLULAR,
                probeStatus = WhitelistStatus.NO_WHITELIST,
                disableVpnOnWifi = true,
                isCurrentlyBypassed = true,
            ),
        )

        // Leaving Wi-Fi to mobile data with active whitelist -> still immediately restore VPN mode
        assertEquals(
            ClashAutoSwitchController.WifiVpnAction.RESTORE_VPN,
            ClashAutoSwitchController.evaluateWifiVpnBypass(
                transport = NetworkTransport.CELLULAR,
                probeStatus = WhitelistStatus.WHITELIST_ACTIVE,
                disableVpnOnWifi = true,
                isCurrentlyBypassed = true,
            ),
        )

        // Transient NO_NETWORK while radio switches -> wait for cellular, do not flap
        assertEquals(
            ClashAutoSwitchController.WifiVpnAction.NONE,
            ClashAutoSwitchController.evaluateWifiVpnBypass(
                transport = NetworkTransport.NONE,
                probeStatus = WhitelistStatus.NO_NETWORK,
                disableVpnOnWifi = true,
                isCurrentlyBypassed = true,
            ),
        )

        // Disabling toggle while on Wi-Fi & bypassed -> restore VPN immediately
        assertEquals(
            ClashAutoSwitchController.WifiVpnAction.RESTORE_VPN,
            ClashAutoSwitchController.evaluateWifiVpnBypass(
                transport = NetworkTransport.WIFI,
                probeStatus = WhitelistStatus.WIFI_STANDBY,
                disableVpnOnWifi = false,
                isCurrentlyBypassed = true,
            ),
        )

        // Default Wi-Fi VPN disable mode is full VPN slot shutdown, prioritizing FlClashX control intents
        assertEquals(WifiVpnDisableMode.STOP_SLOT, WifiVpnDisableMode.fromStored(null))
        assertEquals(WifiVpnDisableMode.STOP_SLOT, WifiVpnDisableMode.fromStored("STOP_SLOT"))
        assertEquals(WifiVpnDisableMode.DIRECT_API, WifiVpnDisableMode.fromStored("DIRECT_API"))

        val stopSpecs = ClashVpnSlotController.buildActionSpecs(connect = false)
        assertEquals(ClashVpnSlotController.ACTION_FLCLASHX_STOP, stopSpecs[0].action)
        assertEquals(ClashVpnSlotController.PKG_FLCLASHX, stopSpecs[0].targetPackage)
        assertEquals("FlClashX", stopSpecs[0].clientLabel)
        assertEquals(ClashVpnSlotController.PKG_FLCLASHX_PRE, stopSpecs[1].targetPackage)
        assertTrue(stopSpecs.any { it.action == ClashVpnSlotController.ACTION_FLCLASH_STOP && it.targetPackage == ClashVpnSlotController.PKG_FLCLASH })

        val startSpecs = ClashVpnSlotController.buildActionSpecs(connect = true)
        assertEquals(ClashVpnSlotController.ACTION_FLCLASHX_START, startSpecs[0].action)
        assertEquals(ClashVpnSlotController.PKG_FLCLASHX, startSpecs[0].targetPackage)
        assertEquals("FlClashX", startSpecs[0].clientLabel)
        assertEquals(ClashVpnSlotController.PKG_FLCLASHX_PRE, startSpecs[1].targetPackage)
        assertTrue(startSpecs.any { it.action == ClashVpnSlotController.ACTION_FLCLASH_START && it.targetPackage == ClashVpnSlotController.PKG_FLCLASH })
    }

    @Test
    fun clashMiSafeRequestHandlesNonAsciiSecretsAndMalformedUrlsWithoutCrashing() {
        assertEquals("секрет123", ClashMiSettings.sanitizeSecret("  секрет123\r\n "))

        val cyrillicSecretReq = ClashMiApiClient.buildSafeRequest(
            url = "http://127.0.0.1:9090/version",
            secret = "пароль_с_кириллицей\n",
        )
        assertEquals(
            "Bearer пароль_с_кириллицей",
            cyrillicSecretReq?.header("Authorization"),
        )

        val invalidUrlReq = ClashMiApiClient.buildSafeRequest(
            url = "http://not a valid host/version",
            secret = "abc",
        )
        assertNull(invalidUrlReq)
    }

    @Test
    fun mobileFollowUpCheckSchedulingLogic() {
        assertEquals(3_000L, MonitoringService.FOLLOW_UP_MOBILE_CHECK_DELAY_MS)

        // Switching from Wi-Fi to mobile internet schedules Check #2 after 3s
        assertTrue(
            MonitoringService.shouldScheduleMobileFollowUpCheck(
                previousTransport = NetworkTransport.WIFI,
                currentTransport = NetworkTransport.CELLULAR,
                vpnRestoredThisCycle = true,
                isFollowUpCycle = false,
            )
        )

        // Transitioning Wi-Fi -> brief NONE -> CELLULAR still schedules Check #2
        assertTrue(
            MonitoringService.shouldScheduleMobileFollowUpCheck(
                previousTransport = NetworkTransport.NONE,
                currentTransport = NetworkTransport.CELLULAR,
                vpnRestoredThisCycle = false,
                isFollowUpCycle = false,
            )
        )

        // First probe starting on mobile internet schedules Check #2
        assertTrue(
            MonitoringService.shouldScheduleMobileFollowUpCheck(
                previousTransport = null,
                currentTransport = NetworkTransport.CELLULAR,
                vpnRestoredThisCycle = false,
                isFollowUpCycle = false,
            )
        )

        // Already on mobile internet, but Clash VPN slot was just restored -> schedules Check #2
        assertTrue(
            MonitoringService.shouldScheduleMobileFollowUpCheck(
                previousTransport = NetworkTransport.CELLULAR,
                currentTransport = NetworkTransport.CELLULAR,
                vpnRestoredThisCycle = true,
                isFollowUpCycle = false,
            )
        )

        // Follow-up cycle itself must NEVER trigger another 3s check (prevents loop)
        assertFalse(
            MonitoringService.shouldScheduleMobileFollowUpCheck(
                previousTransport = NetworkTransport.WIFI,
                currentTransport = NetworkTransport.CELLULAR,
                vpnRestoredThisCycle = true,
                isFollowUpCycle = true,
            )
        )

        // Routine mobile checks without transport change or VPN restore do not re-trigger 3s delay
        assertFalse(
            MonitoringService.shouldScheduleMobileFollowUpCheck(
                previousTransport = NetworkTransport.CELLULAR,
                currentTransport = NetworkTransport.CELLULAR,
                vpnRestoredThisCycle = false,
                isFollowUpCycle = false,
            )
        )

        // Switching to Wi-Fi or losing network does not schedule mobile follow-up
        assertFalse(
            MonitoringService.shouldScheduleMobileFollowUpCheck(
                previousTransport = NetworkTransport.CELLULAR,
                currentTransport = NetworkTransport.WIFI,
                vpnRestoredThisCycle = false,
                isFollowUpCycle = false,
            )
        )
        assertFalse(
            MonitoringService.shouldScheduleMobileFollowUpCheck(
                previousTransport = NetworkTransport.WIFI,
                currentTransport = NetworkTransport.NONE,
                vpnRestoredThisCycle = false,
                isFollowUpCycle = false,
            )
        )
    }

    @Test
    fun clashMiNoConnectionErrorDetection() {
        assertTrue(ClashMiApiClient.isNoConnectionError("Нет связи с http://127.0.0.1:9090 (включите External Controller в FlClashX)"))
        assertTrue(ClashMiApiClient.isNoConnectionError("Direct (Wi-Fi): Нет связи с http://127.0.0.1:9090"))
        assertTrue(ClashMiApiClient.isNoConnectionError("Таймаут ответа от http://127.0.0.1:9090"))
        assertTrue(ClashMiApiClient.isNoConnectionError("Failed to connect to /127.0.0.1:9090"))
        assertTrue(ClashMiApiClient.isNoConnectionError("recvfrom failed: ECONNREFUSED"))

        assertFalse(ClashMiApiClient.isNoConnectionError(null))
        assertFalse(ClashMiApiClient.isNoConnectionError(""))
        assertFalse(ClashMiApiClient.isNoConnectionError("Ошибка 401: неверный Secret"))
        assertFalse(ClashMiApiClient.isNoConnectionError("Добавьте хотя бы одно правило группы"))
        assertFalse(ClashMiApiClient.isNoConnectionError("Не найден FlClashX для управления слотом VPN"))
    }
}
