package com.example.custom.features.shabbat

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Periodically refreshes location before Shabbat so sunset & tzeit times reflect the user's
 * current city/timezone even when traveling. Skips refreshing while Shabbat Mode is active.
 */
class ShabbatLocationRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val cfg = ShabbatRepository.load(applicationContext)
        if (!cfg.enabled || cfg.isShabbatModeActive) {
            return Result.success()
        }
        ShabbatLocationProvider.refreshAndSaveLocation(applicationContext)
        ShabbatScheduler.scheduleAll(applicationContext)
        return Result.success()
    }
}
