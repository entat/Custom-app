package com.example.custom.features.night

import android.app.NotificationManager
import android.content.Context
import com.example.custom.core.system.PermissionHelper
import com.example.custom.core.system.ShizukuHelper
import com.example.custom.core.system.ShizukuStatus

/**
 * Performs optional elevated Night Sleep Mode actions at 00:30 / 07:00:
 * - Force-stops currently running non-essential apps via Shizuku
 * - Toggles bedtime grayscale display (via Shizuku) and DND (if granted)
 */
object NightModeController {

    suspend fun enterNightMode(context: Context): String {
        val cfg = NightModeRepository.load(context)
        val useShizuku = ShizukuHelper.refreshStatus() == ShizukuStatus.READY
        val actions = mutableListOf<String>()

        if (cfg.forceStopWithShizuku && useShizuku) {
            val classified = NightAppClassifier.scanInstalledApps(context, cfg)
            val toStop = classified.filter { !it.effectiveAllowed && !it.isSystemSafeLocked }
            if (toStop.isNotEmpty()) {
                // Batch force-stop in chunks to keep shell invocation fast
                toStop.chunked(25).forEach { chunk ->
                    val cmd = chunk.joinToString("; ") { app ->
                        "am force-stop ${app.packageName}"
                    }
                    ShizukuHelper.runShellCommand(context, cmd)
                }
                actions.add("נסגרו ${toStop.size} אפליקציות מסיחות דעת")
            }
        }

        if (cfg.enableGrayscaleAtNight && useShizuku) {
            ShizukuHelper.runShellCommand(
                context,
                "settings put secure accessibility_display_daltonizer_enabled 1 && settings put secure accessibility_display_daltonizer 0"
            )
            actions.add("מצב שחור-לבן הופעל")
        }

        if (cfg.enableDndAtNight && PermissionHelper.hasNotificationPolicyAccess(context)) {
            runCatching {
                context.getSystemService(NotificationManager::class.java)
                    ?.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            }
            actions.add("נא לא להפריע הופעל")
        }

        val summary = if (actions.isNotEmpty()) {
            actions.joinToString(" • ")
        } else {
            "חסימת אפליקציות לא-חיוניות פעילה עד ${NightModeConfig.formatMinutes(cfg.endMinutesOfDay)}"
        }

        NightModeRepository.update(context) {
            it.copy(isNightSessionActive = true, lastActionSummary = summary)
        }
        return summary
    }

    suspend fun exitNightMode(context: Context): String {
        val cfg = NightModeRepository.load(context)
        val useShizuku = ShizukuHelper.refreshStatus() == ShizukuStatus.READY

        if (cfg.enableGrayscaleAtNight && useShizuku) {
            ShizukuHelper.runShellCommand(
                context,
                "settings put secure accessibility_display_daltonizer_enabled 0"
            )
        }

        if (cfg.enableDndAtNight && PermissionHelper.hasNotificationPolicyAccess(context)) {
            runCatching {
                context.getSystemService(NotificationManager::class.java)
                    ?.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
            }
        }

        val summary = "בוקר טוב! מצב הלילה הסתיים — כל האפליקציות זמינות כרגיל"
        NightModeRepository.update(context) {
            it.copy(isNightSessionActive = false, lastActionSummary = summary)
        }
        return summary
    }
}
