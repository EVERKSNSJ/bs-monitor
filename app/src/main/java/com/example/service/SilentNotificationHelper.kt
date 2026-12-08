package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.ProbeResult
import com.example.data.model.WhitelistStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SilentNotificationHelper(private val context: Context) {

    data class VpnQuickAction(
        val label: String,
        val intent: Intent,
        val expectSlotActiveAfterTap: Boolean,
    )

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

    fun ensureSilentChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun buildStartingNotification(): Notification {
        ensureSilentChannel()
        return finalizeNonDismissible(
            baseSilentBuilder(
                smallIcon = R.drawable.ic_notif_standby,
                title = context.getString(R.string.notif_starting_title),
                text = context.getString(R.string.notif_starting_text),
                timestampMs = System.currentTimeMillis(),
            ).build()
        )
    }

    fun buildStatusNotification(
        result: ProbeResult,
        vpnQuickAction: VpnQuickAction? = null,
    ): Notification {
        ensureSilentChannel()

        val title = when (result.status) {
            WhitelistStatus.WHITELIST_ACTIVE -> context.getString(R.string.status_whitelist_active)
            WhitelistStatus.NO_WHITELIST -> context.getString(R.string.status_no_whitelist)
            WhitelistStatus.INTERNET_DOWN -> context.getString(R.string.status_internet_down)
            WhitelistStatus.WIFI_STANDBY -> context.getString(R.string.status_wifi_standby)
            WhitelistStatus.NO_NETWORK -> context.getString(R.string.status_no_network)
            WhitelistStatus.CHECKING -> context.getString(R.string.status_checking)
            WhitelistStatus.IDLE -> context.getString(R.string.status_idle)
        }

        val icon = when (result.status) {
            WhitelistStatus.NO_WHITELIST -> R.drawable.ic_notif_clear
            WhitelistStatus.WHITELIST_ACTIVE -> R.drawable.ic_notif_blocked
            WhitelistStatus.INTERNET_DOWN -> R.drawable.ic_notif_offline
            else -> R.drawable.ic_notif_standby
        }

        val timeText = synchronized(timeFormat) {
            timeFormat.format(Date(result.timestampMs))
        }

        val bodyParts = buildList {
            add(result.detail)
            if (result.isVpnActiveForApp) {
                add("VPN!")
            }
            add(timeText)
        }

        return finalizeNonDismissible(
            baseSilentBuilder(
                smallIcon = icon,
                title = title,
                text = bodyParts.joinToString(" · "),
                timestampMs = result.timestampMs,
                vpnQuickAction = vpnQuickAction,
            ).build()
        )
    }

    fun postSilentUpdate(
        result: ProbeResult,
        vpnQuickAction: VpnQuickAction? = null,
    ) {
        notificationManager.notify(NOTIFICATION_ID, buildStatusNotification(result, vpnQuickAction))
    }

    fun postStartingNotification() {
        notificationManager.notify(NOTIFICATION_ID, buildStartingNotification())
    }

    private fun finalizeNonDismissible(notification: Notification): Notification {
        notification.flags = notification.flags or
            Notification.FLAG_ONGOING_EVENT or
            Notification.FLAG_NO_CLEAR
        return notification
    }

    private fun baseSilentBuilder(
        smallIcon: Int,
        title: String,
        text: String,
        timestampMs: Long,
        vpnQuickAction: VpnQuickAction? = null,
    ): NotificationCompat.Builder {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val checkNowIntent = Intent(context, MonitoringService::class.java).apply {
            action = MonitoringService.ACTION_CHECK_NOW
        }
        val checkNowPendingIntent = PendingIntent.getService(
            context,
            1,
            checkNowIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(context, MonitoringService::class.java).apply {
            action = MonitoringService.ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            context,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val repostIntent = Intent(context, MonitoringService::class.java).apply {
            action = MonitoringService.ACTION_REPOST_NOTIFICATION
        }
        val repostPendingIntent = PendingIntent.getService(
            context,
            3,
            repostIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(smallIcon)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppPendingIntent)
            .setDeleteIntent(repostPendingIntent)
            .setOngoing(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setSound(null)
            .setVibrate(null)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(timestampMs)
            .setShowWhen(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (vpnQuickAction != null) {
            val vpnPendingIntent = PendingIntent.getActivity(
                context,
                4,
                vpnQuickAction.intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, vpnQuickAction.label, vpnPendingIntent)
        }

        return builder
            .addAction(
                0,
                context.getString(R.string.notif_action_check_now),
                checkNowPendingIntent,
            )
            .addAction(
                0,
                context.getString(R.string.notif_action_stop),
                stopPendingIntent,
            )
    }

    companion object {
        const val CHANNEL_ID = "bs_monitor_silent_status_v1"
        const val NOTIFICATION_ID = 1042
    }
}
