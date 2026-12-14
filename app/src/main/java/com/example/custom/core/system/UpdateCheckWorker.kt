package com.example.custom.core.system

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.custom.MainActivity
import com.example.custom.R
import com.example.custom.core.i18n.AppStrings
import com.example.custom.core.i18n.LanguageRepository
import com.example.custom.core.notifications.NotificationHelper
import java.util.concurrent.TimeUnit

/**
 * Checks GitHub Releases periodically and downloads verified APK updates in the background.
 */
class UpdateCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        runCatching { NotificationHelper.ensureChannels(applicationContext) }
            .onFailure { Log.e(TAG, "Failed to prepare update notifications", it) }
        val update = AppUpdateChecker.checkForUpdate(applicationContext)
        if (update == null) return Result.success()
        try {
            AppUpdateChecker.downloadUpdate(applicationContext, update)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.e(TAG, "Background update download failed", failure)
            return Result.retry()
        }
        if (canPostNotifications()) showUpdateNotification(update)
        return Result.success()
    }

    private fun canPostNotifications(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    private fun showUpdateNotification(update: GitHubReleaseInfo) {
        runCatching { LanguageRepository.load(applicationContext) }
            .onFailure { Log.w(TAG, "Failed to load language preferences", it) }
        val strings = AppStrings.forLanguage(LanguageRepository.language.value)
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            action = ACTION_SHOW_UPDATE
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val launchPendingIntent = PendingIntent.getActivity(
            applicationContext,
            REQUEST_OPEN_UPDATE,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(
            applicationContext,
            NotificationHelper.CHANNEL_APP_UPDATE
        )
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(strings.updateAvailableTitle)
            .setContentText(strings.updateDownloadedBody(update.tagName))
            .setStyle(NotificationCompat.BigTextStyle().bigText(strings.updateDownloadedBody(update.tagName)))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(launchPendingIntent)
            .build()

        val manager = applicationContext.getSystemService(android.app.NotificationManager::class.java)
        manager?.notify(NOTIFICATION_ID_UPDATE_AVAILABLE, notification)
    }

    companion object {
        private const val TAG = "UpdateCheckWorker"
        private const val WORK_NAME = "custom_hub_update_check"
        internal const val ACTION_SHOW_UPDATE = "com.example.custom.action.SHOW_UPDATE"
        private const val REQUEST_OPEN_UPDATE = 3101
        private const val NOTIFICATION_ID_UPDATE_AVAILABLE = 3102
        private const val CHECK_INTERVAL_HOURS = 12L

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(
                CHECK_INTERVAL_HOURS,
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
