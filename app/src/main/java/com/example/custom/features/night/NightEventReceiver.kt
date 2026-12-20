package com.example.custom.features.night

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

class NightEventReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        val action = intent?.action ?: return
        val strings = AppStrings.forContext(appContext)

        when (action) {
            ACTION_NIGHT_START -> {
                val cfg = NightModeRepository.load(appContext)
                if (!cfg.enabled) return
                if (!cfg.shouldRunScheduled()) {
                    NightModeScheduler.scheduleNext(appContext)
                    return
                }
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val summary = NightModeController.enterNightMode(appContext)
                        NightModeScheduler.scheduleNext(appContext)
                        if (summary.isNotBlank()) postNotification(appContext, strings.nightNotifEnteredTitle, summary)
                    } finally {
                        pending.finish()
                    }
                }
            }

            ACTION_NIGHT_END -> {
                // No enabled check: disabling the feature mid-night must
                // still restore grayscale/DND.
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val summary = NightModeController.exitNightMode(appContext)
                        NightModeScheduler.scheduleNext(appContext)
                        postNotification(appContext, strings.nightNotifExitedTitle, summary)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    private fun postNotification(context: Context, title: String, body: String) {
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
        nm.notify(4201, notification)
    }

    companion object {
        const val ACTION_NIGHT_START = "com.example.custom.ACTION_NIGHT_START"
        const val ACTION_NIGHT_END = "com.example.custom.ACTION_NIGHT_END"
    }
}
