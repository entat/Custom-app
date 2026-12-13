package com.example.custom.features.shabbat

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.custom.MainActivity
import java.util.concurrent.TimeUnit

object ShabbatScheduler {

    private const val REQ_PRE_REFRESH = 5001
    private const val REQ_ENTRY = 5002
    private const val REQ_ALARM_1 = 5003
    private const val REQ_ALARM_2 = 5004
    private const val REQ_EXIT = 5005

    private const val PERIODIC_LOCATION_WORK = "shabbat_location_refresh"

    fun scheduleAll(context: Context) {
        val cfg = ShabbatRepository.load(context)
        if (!cfg.enabled) {
            cancelAll(context)
            return
        }

        schedulePeriodicLocationRefresh(context)

        val lat = cfg.latitude ?: return
        val lon = cfg.longitude ?: return
        val now = System.currentTimeMillis()
        val window = SolarZmanimCalculator.getCurrentOrNextShabbatWindow(
            nowMillis = now,
            latitude = lat,
            longitude = lon,
            tzeitAngle = cfg.tzeitAngle,
            sunsetOffsetMinutes = cfg.sunsetOffsetMinutes,
            alarmHour = cfg.alarmHour,
            alarmMinute = cfg.alarmMinute,
            alarmRingSeconds = cfg.alarmRingSeconds,
            alarmGapMinutes = cfg.alarmGapMinutes
        ) ?: return

        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return

        // Refresh location 45 minutes before Friday sunset so travel updates the zmanim
        val preRefreshTime = window.entryTimeMillis - 45 * 60_000L
        if (preRefreshTime > now) {
            scheduleExactOrInexact(
                context = context,
                alarmManager = alarmManager,
                triggerAtMillis = preRefreshTime,
                requestCode = REQ_PRE_REFRESH,
                action = ShabbatEventReceiver.ACTION_PRE_SHABBAT_REFRESH
            )
        } else {
            cancelPending(context, alarmManager, REQ_PRE_REFRESH, ShabbatEventReceiver.ACTION_PRE_SHABBAT_REFRESH)
        }

        if (window.entryTimeMillis > now) {
            scheduleAlarmClock(
                context = context,
                alarmManager = alarmManager,
                triggerAtMillis = window.entryTimeMillis,
                requestCode = REQ_ENTRY,
                action = ShabbatEventReceiver.ACTION_SHABBAT_ENTRY
            )
        } else {
            cancelPending(context, alarmManager, REQ_ENTRY, ShabbatEventReceiver.ACTION_SHABBAT_ENTRY)
        }

        if (cfg.alarmEnabled && window.firstAlarmMillis > now) {
            scheduleAlarmClock(
                context = context,
                alarmManager = alarmManager,
                triggerAtMillis = window.firstAlarmMillis,
                requestCode = REQ_ALARM_1,
                action = ShabbatEventReceiver.ACTION_SHABBAT_ALARM,
                round = 1
            )
        } else {
            cancelPending(context, alarmManager, REQ_ALARM_1, ShabbatEventReceiver.ACTION_SHABBAT_ALARM)
        }

        if (cfg.alarmEnabled && window.secondAlarmMillis > now) {
            scheduleAlarmClock(
                context = context,
                alarmManager = alarmManager,
                triggerAtMillis = window.secondAlarmMillis,
                requestCode = REQ_ALARM_2,
                action = ShabbatEventReceiver.ACTION_SHABBAT_ALARM,
                round = 2
            )
        } else {
            cancelPending(context, alarmManager, REQ_ALARM_2, ShabbatEventReceiver.ACTION_SHABBAT_ALARM)
        }

        if (window.exitTimeMillis > now) {
            scheduleAlarmClock(
                context = context,
                alarmManager = alarmManager,
                triggerAtMillis = window.exitTimeMillis,
                requestCode = REQ_EXIT,
                action = ShabbatEventReceiver.ACTION_SHABBAT_EXIT
            )
        } else {
            cancelPending(context, alarmManager, REQ_EXIT, ShabbatEventReceiver.ACTION_SHABBAT_EXIT)
        }
    }

    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        if (alarmManager != null) {
            cancelPending(context, alarmManager, REQ_PRE_REFRESH, ShabbatEventReceiver.ACTION_PRE_SHABBAT_REFRESH)
            cancelPending(context, alarmManager, REQ_ENTRY, ShabbatEventReceiver.ACTION_SHABBAT_ENTRY)
            cancelPending(context, alarmManager, REQ_ALARM_1, ShabbatEventReceiver.ACTION_SHABBAT_ALARM)
            cancelPending(context, alarmManager, REQ_ALARM_2, ShabbatEventReceiver.ACTION_SHABBAT_ALARM)
            cancelPending(context, alarmManager, REQ_EXIT, ShabbatEventReceiver.ACTION_SHABBAT_EXIT)
        }
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_LOCATION_WORK)
    }

    private fun schedulePeriodicLocationRefresh(context: Context) {
        val request = PeriodicWorkRequestBuilder<ShabbatLocationRefreshWorker>(
            6, TimeUnit.HOURS
        ).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_LOCATION_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private fun scheduleAlarmClock(
        context: Context,
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        requestCode: Int,
        action: String,
        round: Int = 1
    ) {
        val operation = buildReceiverPendingIntent(context, requestCode, action, round)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            val showIntent = PendingIntent.getActivity(
                context,
                requestCode,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent),
                operation
            )
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
        }
    }

    private fun scheduleExactOrInexact(
        context: Context,
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        requestCode: Int,
        action: String
    ) {
        val operation = buildReceiverPendingIntent(context, requestCode, action, 1)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
        }
    }

    private fun cancelPending(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        action: String
    ) {
        val intent = Intent(context, ShabbatEventReceiver::class.java).apply { this.action = action }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun buildReceiverPendingIntent(
        context: Context,
        requestCode: Int,
        action: String,
        round: Int
    ): PendingIntent {
        val intent = Intent(context, ShabbatEventReceiver::class.java).apply {
            this.action = action
            putExtra(ShabbatAlarmService.EXTRA_ROUND, round)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
