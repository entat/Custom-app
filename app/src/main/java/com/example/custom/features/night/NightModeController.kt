package com.example.custom.features.night

import android.app.NotificationManager
import android.content.Context
import com.example.custom.core.i18n.AppStrings
import com.example.custom.core.system.PermissionHelper
import com.example.custom.core.system.ShizukuHelper
import com.example.custom.core.system.ShizukuStatus

object NightModeController {

    suspend fun enterNightMode(context: Context): String {
        val cfg = NightModeRepository.load(context)
        val strings = AppStrings.forContext(context)
        val useShizuku = ShizukuHelper.refreshStatus() == ShizukuStatus.READY
        val actions = mutableListOf<String>()

        if (cfg.forceStopWithShizuku && useShizuku) {
            val classified = NightAppClassifier.scanInstalledApps(context, cfg, strings)
            val toStop = classified.filter { !it.effectiveAllowed && !it.isSystemSafeLocked }
            if (toStop.isNotEmpty()) {
                toStop.chunked(25).forEach { chunk ->
                    val cmd = chunk.joinToString("; ") { app ->
                        "am force-stop ${app.packageName}"
                    }
                    ShizukuHelper.runShellCommand(context, cmd)
                }
                actions.add(strings.nightControllerForceStopped(toStop.size))
            }
        }

        if (cfg.enableGrayscaleAtNight && useShizuku) {
            ShizukuHelper.runShellCommand(
                context,
                "settings put secure accessibility_display_daltonizer_enabled 1 && settings put secure accessibility_display_daltonizer 0"
            )
            actions.add(strings.nightControllerGrayscaleOn)
        }

        if (cfg.enableDndAtNight && PermissionHelper.hasNotificationPolicyAccess(context)) {
            runCatching {
                context.getSystemService(NotificationManager::class.java)
                    ?.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            }
            actions.add(strings.nightControllerDndOn)
        }

        val summary = if (actions.isNotEmpty()) {
            actions.joinToString(" • ")
        } else {
            strings.nightControllerActiveFallback(NightModeConfig.formatMinutes(cfg.endMinutesOfDay))
        }

        NightModeRepository.update(context) {
            it.copy(isNightSessionActive = true, lastActionSummary = summary)
        }
        return summary
    }

    suspend fun exitNightMode(context: Context): String {
        val cfg = NightModeRepository.load(context)
        val strings = AppStrings.forContext(context)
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

        val summary = strings.nightControllerMorningSummary
        NightModeRepository.update(context) {
            it.copy(isNightSessionActive = false, lastActionSummary = summary)
        }
        return summary
    }
}
