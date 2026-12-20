package com.example.custom.features.shabbat

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.custom.core.i18n.AppStrings
import com.example.custom.core.notifications.NotificationHelper
import com.example.custom.core.system.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ShabbatEventReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        val action = intent?.action ?: return
        val strings = AppStrings.forContext(appContext)

        when (action) {
            ACTION_PRE_SHABBAT_REFRESH -> {
                val cfg = ShabbatRepository.load(appContext)
                if (!cfg.enabled || cfg.isShabbatModeActive) return
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        ShabbatLocationProvider.refreshAndSaveLocation(appContext)
                        ShabbatScheduler.scheduleAll(appContext)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ACTION_SHABBAT_ENTRY -> {
                val cfg = ShabbatRepository.load(appContext)
                if (!cfg.enabled) return
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        if (!cfg.isShabbatModeActive) {
                            ShabbatLocationProvider.refreshAndSaveLocation(appContext)
                        }
                        val summary = ShabbatDeviceController.enterShabbatMode(appContext)
                        ShabbatScheduler.scheduleAll(appContext)
                        postStatusNotification(appContext, strings.shabbatNotifEntryTitle, summary)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ACTION_SHABBAT_ALARM -> {
                val cfg = ShabbatRepository.load(appContext)
                if (!cfg.enabled || !cfg.alarmEnabled) return
                val round = intent.getIntExtra(ShabbatAlarmService.EXTRA_ROUND, 1)
                ShabbatAlarmService.startAlarm(appContext, round, cfg.alarmRingSeconds)
            }

            ACTION_SHABBAT_EXIT -> {
                // No enabled check: disabling the feature mid-Shabbat must
                // still restore the device settings the session changed.
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val summary = ShabbatDeviceController.exitShabbatMode(appContext)
                        ShabbatLocationProvider.refreshAndSaveLocation(appContext)
                        ShabbatScheduler.scheduleAll(appContext)
                        postStatusNotification(appContext, strings.shabbatNotifExitTitle, summary)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private fun postStatusNotification(context: Context, title: String, body: String) {
        if (!PermissionHelper.hasNotificationPermission(context)) return
        NotificationHelper.ensureChannels(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val notification = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_SHABBAT_STATUS)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .build()
        nm.notify(4101, notification)
    }

    companion object {
        const val ACTION_PRE_SHABBAT_REFRESH = "com.example.custom.ACTION_PRE_SHABBAT_REFRESH"
        const val ACTION_SHABBAT_ENTRY = "com.example.custom.ACTION_SHABBAT_ENTRY"
        const val ACTION_SHABBAT_ALARM = "com.example.custom.ACTION_SHABBAT_ALARM"
        const val ACTION_SHABBAT_EXIT = "com.example.custom.ACTION_SHABBAT_EXIT"
    }
}
