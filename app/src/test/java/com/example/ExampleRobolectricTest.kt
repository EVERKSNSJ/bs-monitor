package com.example

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.NetworkTransport
import com.example.data.model.ProbeResult
import com.example.data.model.WhitelistStatus
import com.example.service.SilentNotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun appNameMatchesRussianBranding() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("БС Монитор", context.getString(R.string.app_name))
    }

    @Test
    fun silentChannelAndStatusNotificationsAreStrictlySilent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = SilentNotificationHelper(context)
        helper.ensureSilentChannel()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = nm.getNotificationChannel(SilentNotificationHelper.CHANNEL_ID)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel.importance)
        assertNull(channel.sound)
        assertFalse(channel.shouldVibrate())

        val blockedNotif = helper.buildStatusNotification(
            ProbeResult(
                status = WhitelistStatus.WHITELIST_ACTIVE,
                transport = NetworkTransport.CELLULAR,
                isVpnActiveForApp = false,
                targetHost = "google.com",
                targetReachable = false,
                latencyMs = null,
                httpCode = null,
                targetDetail = "таймаут",
                baselineHost = "ya.ru",
                baselineReachable = true,
                baselineLatencyMs = 34L,
                baselineDetail = "HTTP 200 · 34 мс",
                detail = "google.com: таймаут · ya.ru: 34 мс",
            )
        )
        assertEquals("Есть БС", blockedNotif.extras.getString(Notification.EXTRA_TITLE))

        val clearNotif = helper.buildStatusNotification(
            ProbeResult(
                status = WhitelistStatus.NO_WHITELIST,
                transport = NetworkTransport.CELLULAR,
                isVpnActiveForApp = false,
                targetHost = "google.com",
                targetReachable = true,
                latencyMs = 45L,
                httpCode = 204,
                targetDetail = "HTTP 204 · 45 мс",
                baselineHost = "ya.ru",
                baselineReachable = true,
                baselineLatencyMs = 31L,
                baselineDetail = "HTTP 200 · 31 мс",
                detail = "google.com: 45 мс · ya.ru: 31 мс",
            )
        )
        assertEquals("Нет БС", clearNotif.extras.getString(Notification.EXTRA_TITLE))

        val offlineNotif = helper.buildStatusNotification(
            ProbeResult(
                status = WhitelistStatus.INTERNET_DOWN,
                transport = NetworkTransport.CELLULAR,
                isVpnActiveForApp = false,
                targetHost = "google.com",
                targetReachable = false,
                latencyMs = null,
                httpCode = null,
                targetDetail = "таймаут",
                baselineHost = "ya.ru",
                baselineReachable = false,
                baselineLatencyMs = null,
                baselineDetail = "таймаут",
                detail = "google.com: таймаут · ya.ru: таймаут",
            )
        )
        assertEquals("Нет интернета", offlineNotif.extras.getString(Notification.EXTRA_TITLE))
    }
}
