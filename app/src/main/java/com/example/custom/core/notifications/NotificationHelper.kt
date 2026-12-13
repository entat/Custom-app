package com.example.custom.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build

object NotificationHelper {
    const val CHANNEL_SHABBAT_STATUS = "shabbat_status"
    const val CHANNEL_SHABBAT_ALARM = "shabbat_alarm"
    const val CHANNEL_FACEBOOK_LIMIT = "facebook_limit"
    const val CHANNEL_APP_UPDATE = "app_update"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val shabbatStatus = NotificationChannel(
            CHANNEL_SHABBAT_STATUS,
            "מצב שבת",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "התראות על הפעלה וכיבוי של מצב שבת והזמנים הקרובים"
        }

        val shabbatAlarm = NotificationChannel(
            CHANNEL_SHABBAT_ALARM,
            "שעון מעורר לשבת",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "שעון מעורר אוטומטי לשבת בבוקר (נכבה לבד)"
            setSound(null, null) // Audio is managed directly on USAGE_ALARM stream by ShabbatAlarmService
            enableVibration(false)
        }

        val facebookLimit = NotificationChannel(
            CHANNEL_FACEBOOK_LIMIT,
            "הגבלת פייסבוק",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "סטטוס שימוש יומי בפייסבוק והתראות חסימה"
        }

        val appUpdate = NotificationChannel(
            CHANNEL_APP_UPDATE,
            "עדכוני Custom Hub",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "התראות על גרסה חדשה שזמינה להורדה"
        }

        manager.createNotificationChannels(listOf(shabbatStatus, shabbatAlarm, facebookLimit, appUpdate))
    }
}
