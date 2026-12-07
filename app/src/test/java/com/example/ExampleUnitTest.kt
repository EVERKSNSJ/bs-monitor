package com.example

import com.example.data.model.AppTheme
import com.example.data.model.MonitorSettings
import com.example.data.model.WhitelistStatus
import com.example.network.DirectProbeEngine
import com.example.network.GitHubUpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
