package com.example.custom.features.night

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.custom.MainActivity
import java.util.Calendar

object NightModeScheduler {
    private const val REQ_NIGHT_START = 6001
    private const val REQ_NIGHT_END = 6002

    fun scheduleNext(context: Context) {
        val cfg = NightModeRepository.load(context)
        if (!cfg.enabled) {
            cancelAll(context)
            return
        }

        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()

        val nextStart = nextOccurrenceMillis(now, cfg.startMinutesOfDay)
        val nextEnd = nextOccurrenceMillis(now, cfg.endMinutesOfDay)

        scheduleExact(context, alarmManager, nextStart, REQ_NIGHT_START, NightEventReceiver.ACTION_NIGHT_START)
        scheduleExact(context, alarmManager, nextEnd, REQ_NIGHT_END, NightEventReceiver.ACTION_NIGHT_END)
    }

    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        cancelPending(context, alarmManager, REQ_NIGHT_START, NightEventReceiver.ACTION_NIGHT_START)
        cancelPending(context, alarmManager, REQ_NIGHT_END, NightEventReceiver.ACTION_NIGHT_END)
    }

    fun nextOccurrenceMillis(nowMillis: Long, minutesOfDay: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, minutesOfDay / 60)
            set(Calendar.MINUTE, minutesOfDay % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMillis) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    private fun scheduleExact(
        context: Context,
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        requestCode: Int,
        action: String
    ) {
        val intent = Intent(context, NightEventReceiver::class.java).apply { this.action = action }
        val op = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            val showIntent = PendingIntent.getActivity(
                context,
                requestCode,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), op)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, op)
        }
    }

    private fun cancelPending(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        action: String
    ) {
        val intent = Intent(context, NightEventReceiver::class.java).apply { this.action = action }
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
}
