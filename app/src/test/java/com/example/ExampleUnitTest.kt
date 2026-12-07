package com.example

import com.example.data.model.AppTheme
import com.example.data.model.MonitorSettings
import com.example.data.model.WhitelistStatus
import com.example.network.DirectProbeEngine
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

        assertEquals(AppTheme.NAVY, AppTheme.fromStored(null))
        assertEquals(AppTheme.NAVY, AppTheme.fromStored("UNKNOWN"))
        assertEquals(AppTheme.DARK, AppTheme.fromStored("DARK"))
        assertEquals(AppTheme.AMOLED, AppTheme.fromStored("AMOLED"))
        assertEquals(AppTheme.LIGHT, AppTheme.fromStored("LIGHT"))
        assertTrue(AppTheme.LIGHT.isLight)
        assertFalse(AppTheme.NAVY.isLight)
        assertFalse(AppTheme.AMOLED.isLight)
    }
}
