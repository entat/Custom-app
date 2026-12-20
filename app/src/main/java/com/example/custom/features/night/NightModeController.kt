package com.example.custom.features.night

import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import com.example.custom.core.i18n.AppStrings
import com.example.custom.core.plugin.ReconcileAction
import com.example.custom.core.system.PermissionHelper
import com.example.custom.core.system.ShizukuHelper
import com.example.custom.core.system.ShizukuStatus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object NightModeController {
    private val transition = Mutex()

    const val SETTING_GRAYSCALE = "grayscale"
    const val SETTING_DND = "dnd"

    /**
     * Converges the persisted session with the current night window.
     * Called after boot, clock/timezone changes, app start, and any relevant
     * settings change, so a phone that was off at 00:30 or 06:00 still ends
     * up in the right state.
     */
    suspend fun reconcile(context: Context) {
        val cfg = NightModeRepository.load(context)
        when (nightReconcileAction(
            enabled = cfg.enabled,
            sessionActive = cfg.isNightSessionActive,
            shouldRun = cfg.shouldRunScheduled()
        )) {
            ReconcileAction.ENTER -> enterNightMode(context)
            ReconcileAction.REAPPLY -> enterNightMode(context, reapply = true)
            ReconcileAction.EXIT -> exitNightMode(context)
            ReconcileAction.NONE -> Unit
        }
        NightModeScheduler.scheduleNext(context)
    }

    /**
     * Enters night mode. Idempotent: a second call while a session is active
     * returns the existing summary instead of overwriting the grayscale/DND
     * snapshot. With [reapply] the device settings are applied again (e.g.
     * after reboot) while keeping the original snapshot.
     */
    suspend fun enterNightMode(
        context: Context,
        reapply: Boolean = false
    ): String = transition.withLock {
        val cfg = NightModeRepository.load(context)
        if (cfg.isNightSessionActive && !reapply) {
            return@withLock cfg.lastActionSummary
        }
        if (!cfg.enabled || !cfg.shouldRunScheduled()) return@withLock ""

        val strings = AppStrings.forContext(context)
        val useShizuku = ShizukuHelper.refreshStatus() == ShizukuStatus.READY
        val hasPolicyAccess = PermissionHelper.hasNotificationPolicyAccess(context)
        val actions = mutableListOf<String>()

        val intended = buildSet {
            if (cfg.enableGrayscaleAtNight && useShizuku) add(SETTING_GRAYSCALE)
            if (cfg.enableDndAtNight && hasPolicyAccess) add(SETTING_DND)
        }
        val appliedBefore = if (cfg.isNightSessionActive) cfg.appliedSettings else emptySet()

        // Snapshot first, synchronously, before touching any device setting,
        // so grayscale/DND that were already on before the night come back
        // in the morning instead of being forced off.
        val prevGrayscaleEnabled = when {
            SETTING_GRAYSCALE in appliedBefore -> cfg.prevGrayscaleEnabled
            SETTING_GRAYSCALE in intended -> readGrayscaleEnabled(context)
            else -> null
        }
        val prevGrayscaleMode = when {
            SETTING_GRAYSCALE in appliedBefore -> cfg.prevGrayscaleMode
            SETTING_GRAYSCALE in intended -> readGrayscaleMode(context)
            else -> null
        }
        val prevZenMode = when {
            SETTING_DND in appliedBefore -> cfg.prevZenMode
            SETTING_DND in intended -> readInterruptionFilter(context)
            else -> null
        }
        NightModeRepository.update(context, commit = true) {
            it.copy(
                isNightSessionActive = true,
                prevGrayscaleEnabled = prevGrayscaleEnabled,
                prevGrayscaleMode = prevGrayscaleMode,
                prevZenMode = prevZenMode,
                appliedSettings = appliedBefore + intended
            )
        }

        if (cfg.forceStopWithShizuku && useShizuku) {
            val classified = NightAppClassifier.scanInstalledApps(context, cfg, strings)
            val toStop = classified.filter { !it.effectiveAllowed && !it.isSystemSafeLocked }
            if (toStop.isNotEmpty()) {
                toStop.chunked(25).forEach { chunk ->
                    if (!NightModeRepository.load(context).shouldRunScheduled()) {
                        rollbackPendingSnapshot(context, cfg.isNightSessionActive)
                        return@withLock ""
                    }
                    val cmd = chunk.joinToString("; ") { app ->
                        "am force-stop ${app.packageName}"
                    }
                    ShizukuHelper.runShellCommand(context, cmd)
                }
                actions.add(strings.nightControllerForceStopped(toStop.size))
            }
        }

        if (!NightModeRepository.load(context).shouldRunScheduled()) {
            rollbackPendingSnapshot(context, cfg.isNightSessionActive)
            return@withLock ""
        }

        val succeeded = mutableSetOf<String>()
        if (SETTING_GRAYSCALE in intended) {
            val res = ShizukuHelper.runShellCommand(
                context,
                "settings put secure accessibility_display_daltonizer_enabled 1 && settings put secure accessibility_display_daltonizer 0"
            )
            if (res?.isSuccess == true) {
                succeeded.add(SETTING_GRAYSCALE)
                actions.add(strings.nightControllerGrayscaleOn)
            }
        }
        if (SETTING_DND in intended) {
            if (setInterruptionFilter(context, NotificationManager.INTERRUPTION_FILTER_PRIORITY)) {
                succeeded.add(SETTING_DND)
                actions.add(strings.nightControllerDndOn)
            }
        }

        val summary = if (actions.isNotEmpty()) {
            actions.joinToString(" \u2022 ")
        } else {
            strings.nightControllerActiveFallback(NightModeConfig.formatMinutes(cfg.endMinutesOfDay))
        }

        // Record only what actually changed. Settings applied earlier in the
        // session whose toggle was since turned off stay applied, so exit
        // still restores them.
        val finalApplied = (appliedBefore - intended) + succeeded
        NightModeRepository.update(context, commit = true) {
            it.copy(
                isNightSessionActive = true,
                prevGrayscaleEnabled = prevGrayscaleEnabled.takeIf { SETTING_GRAYSCALE in finalApplied },
                prevGrayscaleMode = prevGrayscaleMode.takeIf { SETTING_GRAYSCALE in finalApplied },
                prevZenMode = prevZenMode.takeIf { SETTING_DND in finalApplied },
                appliedSettings = finalApplied,
                lastActionSummary = summary
            )
        }
        summary
    }

    /**
     * Exits night mode and restores exactly the settings this session
     * changed, regardless of the current toggles or enabled flag. A setting
     * whose restore fails keeps its snapshot and stays applied, so the next
     * reconcile retries it instead of losing the information.
     */
    suspend fun exitNightMode(context: Context): String = transition.withLock {
        val cfg = NightModeRepository.load(context)
        val strings = AppStrings.forContext(context)
        val useShizuku = ShizukuHelper.refreshStatus() == ShizukuStatus.READY

        // Sessions started before appliedSettings existed derive the set
        // from the toggles they were entered with.
        val applied = cfg.appliedSettings.ifEmpty {
            if (!cfg.isNightSessionActive) {
                emptySet()
            } else {
                buildSet {
                    if (cfg.enableGrayscaleAtNight) add(SETTING_GRAYSCALE)
                    if (cfg.enableDndAtNight) add(SETTING_DND)
                }
            }
        }

        val restoredKeys = mutableSetOf<String>()

        if (SETTING_GRAYSCALE in applied && useShizuku) {
            val cmd = if (cfg.prevGrayscaleEnabled == true) {
                "settings put secure accessibility_display_daltonizer ${cfg.prevGrayscaleMode ?: 0} && " +
                    "settings put secure accessibility_display_daltonizer_enabled 1"
            } else {
                "settings put secure accessibility_display_daltonizer_enabled 0"
            }
            val res = ShizukuHelper.runShellCommand(context, cmd)
            if (res?.isSuccess == true) restoredKeys.add(SETTING_GRAYSCALE)
        }
        if (SETTING_DND in applied) {
            val target = cfg.prevZenMode ?: NotificationManager.INTERRUPTION_FILTER_ALL
            if (setInterruptionFilter(context, target)) {
                restoredKeys.add(SETTING_DND)
            }
        }

        val remaining = applied - restoredKeys
        val summary = strings.nightControllerMorningSummary
        NightModeRepository.update(context, commit = true) {
            it.copy(
                // Stay active while a restore is still owed, so reconcile
                // keeps retrying instead of forgetting the snapshot.
                isNightSessionActive = remaining.isNotEmpty(),
                prevGrayscaleEnabled = cfg.prevGrayscaleEnabled.takeIf { SETTING_GRAYSCALE in remaining },
                prevGrayscaleMode = cfg.prevGrayscaleMode.takeIf { SETTING_GRAYSCALE in remaining },
                prevZenMode = cfg.prevZenMode.takeIf { SETTING_DND in remaining },
                appliedSettings = remaining,
                lastActionSummary = summary
            )
        }
        summary
    }

    /**
     * Undoes the pending snapshot when entry aborts before grayscale/DND
     * were touched. A session that was already active keeps its snapshot.
     */
    private fun rollbackPendingSnapshot(context: Context, wasAlreadyActive: Boolean) {
        if (wasAlreadyActive) return
        NightModeRepository.update(context, commit = true) {
            it.copy(
                isNightSessionActive = false,
                prevGrayscaleEnabled = null,
                prevGrayscaleMode = null,
                prevZenMode = null,
                appliedSettings = emptySet()
            )
        }
    }

    private fun readGrayscaleEnabled(context: Context): Boolean? = runCatching {
        Settings.Secure.getInt(
            context.contentResolver,
            "accessibility_display_daltonizer_enabled",
            0
        ) == 1
    }.getOrNull()

    private fun readGrayscaleMode(context: Context): Int? = runCatching {
        Settings.Secure.getInt(
            context.contentResolver,
            "accessibility_display_daltonizer",
            0
        )
    }.getOrNull()

    private fun readInterruptionFilter(context: Context): Int? = runCatching {
        if (!PermissionHelper.hasNotificationPolicyAccess(context)) return null
        context.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter
    }.getOrNull()

    private fun setInterruptionFilter(context: Context, filter: Int): Boolean {
        if (!PermissionHelper.hasNotificationPolicyAccess(context)) return false
        return runCatching {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return false
            nm.setInterruptionFilter(filter)
            nm.currentInterruptionFilter == filter
        }.getOrDefault(false)
    }
}
