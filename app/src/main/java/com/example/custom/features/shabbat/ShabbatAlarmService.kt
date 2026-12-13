package com.example.custom.features.shabbat

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.custom.MainActivity
import com.example.custom.core.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Plays the Shabbat morning alarm for a fixed duration (default 60 seconds)
 * and automatically stops without requiring user interaction.
 */
class ShabbatAlarmService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var autoStopJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAlarmAndSelf()
            return START_NOT_STICKY
        }

        val round = intent?.getIntExtra(EXTRA_ROUND, 1) ?: 1
        val ringSeconds = (intent?.getIntExtra(EXTRA_RING_SECONDS, 60) ?: 60).coerceIn(5, 300)

        NotificationHelper.ensureChannels(this)
        val notification = buildNotification(round, ringSeconds)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        startPlayback(ringSeconds)
        return START_NOT_STICKY
    }

    private fun startPlayback(ringSeconds: Int) {
        stopPlaybackOnly()

        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CustomHub:ShabbatAlarm")?.apply {
            acquire((ringSeconds + 15) * 1_000L)
        }

        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        if (alarmUri != null) {
            runCatching {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(applicationContext, alarmUri)
                    isLooping = true
                    prepare()
                    start()
                }
            }
        }

        autoStopJob?.cancel()
        autoStopJob = scope.launch {
            delay(ringSeconds * 1_000L)
            stopAlarmAndSelf()
        }
    }

    private fun stopPlaybackOnly() {
        autoStopJob?.cancel()
        autoStopJob = null
        runCatching {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun stopAlarmAndSelf() {
        stopPlaybackOnly()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(round: Int, ringSeconds: Int): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ShabbatAlarmService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = if (round == 2) "שעון שבת (צלצול שני)" else "שעון שבת (צלצול ראשון)"
        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_SHABBAT_ALARM)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText("פועל למשך $ringSeconds שניות וייכבה אוטומטית")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "עצור", stopIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        stopPlaybackOnly()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 4102
        const val ACTION_START = "com.example.custom.SHABBAT_ALARM_START"
        const val ACTION_STOP = "com.example.custom.SHABBAT_ALARM_STOP"
        const val EXTRA_ROUND = "round"
        const val EXTRA_RING_SECONDS = "ring_seconds"

        fun startAlarm(context: Context, round: Int, ringSeconds: Int) {
            val intent = Intent(context, ShabbatAlarmService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_ROUND, round)
                putExtra(EXTRA_RING_SECONDS, ringSeconds)
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
