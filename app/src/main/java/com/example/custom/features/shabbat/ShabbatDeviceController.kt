package com.example.custom.features.shabbat

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.custom.core.i18n.AppStrings
import com.example.custom.core.system.PermissionHelper
import com.example.custom.core.system.ShizukuHelper
import com.example.custom.core.system.ShizukuStatus
import com.example.custom.core.plugin.ReconcileAction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object ShabbatDeviceController {

    private val transition = Mutex()

    const val SETTING_LOCATION = "location"
    const val SETTING_BATTERY_SAVER = "battery_saver"
    const val SETTING_WIFI = "wifi"
    const val SETTING_BLUETOOTH = "bluetooth"
    const val SETTING_AUTO_SYNC = "auto_sync"
    const val SETTING_DND = "dnd"
    const val SETTING_RESTRICT_BACKGROUND = "restrict_background"

    /**
     * Converges the persisted session with the current Shabbat window.
     * Called after boot, clock/timezone changes, app start, and any relevant
     * settings change, so a phone that was off at entry or exit still ends
     * up in the right state instead of waiting for next week.
     */
    suspend fun reconcile(context: Context) {
        val cfg = ShabbatRepository.load(context)
        val now = System.currentTimeMillis()
        val window = if (cfg.latitude != null && cfg.longitude != null) {
            SolarZmanimCalculator.getCurrentOrNextShabbatWindow(
                nowMillis = now,
                latitude = cfg.latitude,
                longitude = cfg.longitude,
                tzeitAngle = cfg.tzeitAngle,
                sunsetOffsetMinutes = cfg.sunsetOffsetMinutes,
                alarmHour = cfg.alarmHour,
                alarmMinute = cfg.alarmMinute,
                alarmRingSeconds = cfg.alarmRingSeconds,
                alarmGapMinutes = cfg.alarmGapMinutes
            )
        } else {
            null
        }
        when (shabbatReconcileAction(
            enabled = cfg.enabled,
            active = cfg.isShabbatModeActive,
            inWindow = window?.contains(now),
            nowMillis = now,
            activeWindowExitMillis = cfg.activeWindowExitMillis
        )) {
            ReconcileAction.ENTER -> enterShabbatMode(
                context,
                windowExitMillis = window?.exitTimeMillis ?: 0L
            )
            ReconcileAction.REAPPLY -> enterShabbatMode(
                context,
                windowExitMillis = window?.exitTimeMillis ?: cfg.activeWindowExitMillis,
                reapply = true
            )
            ReconcileAction.EXIT -> exitShabbatMode(context)
            ReconcileAction.NONE -> Unit
        }
        ShabbatScheduler.scheduleAll(context)
    }

    /**
     * Enters Shabbat mode. Idempotent: a second call while a session is
     * active returns the existing summary instead of overwriting the restore
     * snapshot with the already-changed device state. With [reapply] the
     * device settings are applied again (e.g. after reboot) while keeping
     * the original snapshot.
     */
    suspend fun enterShabbatMode(
        context: Context,
        windowExitMillis: Long = 0L,
        reapply: Boolean = false
    ): String = transition.withLock {
        val cfg = ShabbatRepository.load(context)
        if (cfg.isShabbatModeActive && !reapply) {
            return@withLock cfg.lastActionSummary
        }
        val strings = AppStrings.forContext(context)
        val useShizuku = ShizukuHelper.refreshStatus() == ShizukuStatus.READY
        val hasSecure = PermissionHelper.hasWriteSecureSettings(context)

        val intended = buildSet {
            if (cfg.toggleLocation) add(SETTING_LOCATION)
            if (cfg.toggleBatterySaver) add(SETTING_BATTERY_SAVER)
            if (cfg.toggleWifi) add(SETTING_WIFI)
            if (cfg.toggleBluetooth) add(SETTING_BLUETOOTH)
            if (cfg.toggleAutoSync) add(SETTING_AUTO_SYNC)
            if (cfg.toggleDoNotDisturb) add(SETTING_DND)
        }
        val appliedBefore = if (cfg.isShabbatModeActive) cfg.appliedSettings else emptySet()

        // Snapshot first, synchronously, before touching any device setting.
        // Settings already applied by this session keep their original
        // snapshot; newly intended settings snapshot the current state.
        fun prevBool(key: String, existing: Boolean?, read: () -> Boolean?): Boolean? = when {
            key in appliedBefore -> existing
            key in intended -> read()
            else -> null
        }
        val prevWifi = prevBool(SETTING_WIFI, cfg.prevWifiEnabled) { readWifiEnabled(context) }
        val prevBt = prevBool(SETTING_BLUETOOTH, cfg.prevBluetoothEnabled) { readBluetoothEnabled(context) }
        val prevLoc = prevBool(SETTING_LOCATION, cfg.prevLocationEnabled) { readLocationEnabled(context) }
        val prevBs = prevBool(SETTING_BATTERY_SAVER, cfg.prevBatterySaverEnabled) { readBatterySaverEnabled(context) }
        val prevSync = prevBool(SETTING_AUTO_SYNC, cfg.prevAutoSyncEnabled) {
            runCatching { ContentResolver.getMasterSyncAutomatically() }.getOrNull()
        }
        val prevZen = when {
            SETTING_DND in appliedBefore -> cfg.prevZenMode
            SETTING_DND in intended -> readInterruptionFilter(context)
            else -> null
        }
        val effectiveWindowExit = when {
            windowExitMillis > 0L -> windowExitMillis
            cfg.isShabbatModeActive -> cfg.activeWindowExitMillis
            else -> 0L
        }
        ShabbatRepository.update(context, commit = true) { current ->
            current.copy(
                isShabbatModeActive = true,
                prevWifiEnabled = prevWifi,
                prevBluetoothEnabled = prevBt,
                prevLocationEnabled = prevLoc,
                prevBatterySaverEnabled = prevBs,
                prevAutoSyncEnabled = prevSync,
                prevZenMode = prevZen,
                appliedSettings = appliedBefore + intended,
                activeWindowExitMillis = effectiveWindowExit
            )
        }

        val applied = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        val succeeded = mutableSetOf<String>()

        if (SETTING_LOCATION in intended) {
            if (setLocationEnabled(context, enabled = false, useShizuku, hasSecure)) {
                applied.add(strings.shabbatCtrlLocOff); succeeded.add(SETTING_LOCATION)
            } else {
                skipped.add(strings.shabbatCtrlLocLabel)
            }
        }
        if (SETTING_BATTERY_SAVER in intended) {
            if (setBatterySaverEnabled(context, enabled = true, useShizuku, hasSecure)) {
                applied.add(strings.shabbatCtrlBsOn); succeeded.add(SETTING_BATTERY_SAVER)
            } else {
                skipped.add(strings.shabbatCtrlBsLabel)
            }
        }
        if (SETTING_WIFI in intended) {
            if (setWifiEnabled(context, enabled = false, useShizuku)) {
                applied.add(strings.shabbatCtrlWifiOff); succeeded.add(SETTING_WIFI)
            } else {
                skipped.add(strings.shabbatCtrlWifiLabel)
            }
        }
        if (SETTING_BLUETOOTH in intended) {
            if (setBluetoothEnabled(context, enabled = false, useShizuku)) {
                applied.add(strings.shabbatCtrlBtOff); succeeded.add(SETTING_BLUETOOTH)
            } else {
                skipped.add(strings.shabbatCtrlBtLabel)
            }
        }
        if (SETTING_AUTO_SYNC in intended) {
            val ok = runCatching { ContentResolver.setMasterSyncAutomatically(false) }.isSuccess
            if (ok) {
                applied.add(strings.shabbatCtrlSyncOff); succeeded.add(SETTING_AUTO_SYNC)
            } else {
                skipped.add(strings.shabbatCtrlSyncLabel)
            }
        }
        if (SETTING_DND in intended) {
            if (setInterruptionFilter(context, NotificationManager.INTERRUPTION_FILTER_PRIORITY)) {
                applied.add(strings.shabbatCtrlDndOn); succeeded.add(SETTING_DND)
            } else {
                skipped.add(strings.shabbatCtrlDndLabel)
            }
        }
        if (useShizuku) {
            ShizukuHelper.runShellCommand(context, "settings put secure doze_always_on 0")
            val res = ShizukuHelper.runShellCommand(
                context, "cmd netpolicy set restrict-background true"
            )
            if (res?.isSuccess == true) succeeded.add(SETTING_RESTRICT_BACKGROUND)
        }

        val summary = buildString {
            if (applied.isNotEmpty()) append(strings.shabbatCtrlAppliedPrefix(applied.joinToString(", ")))
            if (skipped.isNotEmpty()) {
                if (isNotEmpty()) append(" \u2022 ")
                append(strings.shabbatCtrlSkippedPrefix(skipped.joinToString(", ")))
            }
        }.ifBlank { strings.shabbatCtrlEnabledFallback }

        // Record only what actually changed. Settings applied earlier in the
        // session whose toggle was since turned off stay applied, so exit
        // still restores them.
        val finalApplied = (appliedBefore - intended) + succeeded
        ShabbatRepository.update(context, commit = true) { current ->
            current.copy(
                isShabbatModeActive = true,
                prevWifiEnabled = prevWifi.takeIf { SETTING_WIFI in finalApplied },
                prevBluetoothEnabled = prevBt.takeIf { SETTING_BLUETOOTH in finalApplied },
                prevLocationEnabled = prevLoc.takeIf { SETTING_LOCATION in finalApplied },
                prevBatterySaverEnabled = prevBs.takeIf { SETTING_BATTERY_SAVER in finalApplied },
                prevAutoSyncEnabled = prevSync.takeIf { SETTING_AUTO_SYNC in finalApplied },
                prevZenMode = prevZen.takeIf { SETTING_DND in finalApplied },
                appliedSettings = finalApplied,
                activeWindowExitMillis = effectiveWindowExit,
                lastActionSummary = summary
            )
        }
        summary
    }

    /**
     * Exits Shabbat mode and restores exactly the settings this session
     * changed, regardless of the current toggles or enabled flag. A setting
     * whose restore fails keeps its snapshot and stays applied, so the next
     * reconcile retries it instead of losing the information.
     */
    suspend fun exitShabbatMode(context: Context): String = transition.withLock {
        val cfg = ShabbatRepository.load(context)
        val strings = AppStrings.forContext(context)
        val useShizuku = ShizukuHelper.refreshStatus() == ShizukuStatus.READY
        val hasSecure = PermissionHelper.hasWriteSecureSettings(context)

        // Sessions started before appliedSettings existed derive the set
        // from the toggles and snapshots they left behind.
        val applied = cfg.appliedSettings.ifEmpty {
            if (!cfg.isShabbatModeActive) {
                emptySet()
            } else {
                buildSet {
                    if (cfg.toggleLocation && cfg.prevLocationEnabled != null) add(SETTING_LOCATION)
                    if (cfg.toggleBatterySaver && cfg.prevBatterySaverEnabled != null) add(SETTING_BATTERY_SAVER)
                    if (cfg.toggleWifi && cfg.prevWifiEnabled != null) add(SETTING_WIFI)
                    if (cfg.toggleBluetooth && cfg.prevBluetoothEnabled != null) add(SETTING_BLUETOOTH)
                    if (cfg.toggleAutoSync && cfg.prevAutoSyncEnabled != null) add(SETTING_AUTO_SYNC)
                    if (cfg.toggleDoNotDisturb && cfg.prevZenMode != null) add(SETTING_DND)
                    if (useShizuku) add(SETTING_RESTRICT_BACKGROUND)
                }
            }
        }

        val restored = mutableListOf<String>()
        val restoredKeys = mutableSetOf<String>()

        if (SETTING_BATTERY_SAVER in applied && cfg.prevBatterySaverEnabled != null) {
            if (setBatterySaverEnabled(context, cfg.prevBatterySaverEnabled, useShizuku, hasSecure)) {
                restored.add(strings.shabbatCtrlBsLabel); restoredKeys.add(SETTING_BATTERY_SAVER)
            }
        }
        if (SETTING_LOCATION in applied && cfg.prevLocationEnabled != null) {
            if (setLocationEnabled(context, cfg.prevLocationEnabled, useShizuku, hasSecure)) {
                restored.add(strings.shabbatCtrlLocLabel); restoredKeys.add(SETTING_LOCATION)
            }
        }
        if (SETTING_WIFI in applied && cfg.prevWifiEnabled != null) {
            if (setWifiEnabled(context, cfg.prevWifiEnabled, useShizuku)) {
                restored.add(strings.shabbatCtrlWifiLabel); restoredKeys.add(SETTING_WIFI)
            }
        }
        if (SETTING_BLUETOOTH in applied && cfg.prevBluetoothEnabled != null) {
            if (setBluetoothEnabled(context, cfg.prevBluetoothEnabled, useShizuku)) {
                restored.add(strings.shabbatCtrlBtLabel); restoredKeys.add(SETTING_BLUETOOTH)
            }
        }
        if (SETTING_AUTO_SYNC in applied && cfg.prevAutoSyncEnabled != null) {
            val ok = runCatching {
                ContentResolver.setMasterSyncAutomatically(cfg.prevAutoSyncEnabled)
            }.isSuccess
            if (ok) {
                restored.add(strings.shabbatCtrlSyncLabel); restoredKeys.add(SETTING_AUTO_SYNC)
            }
        }
        if (SETTING_DND in applied && cfg.prevZenMode != null) {
            if (setInterruptionFilter(context, cfg.prevZenMode)) {
                restored.add(strings.shabbatCtrlDndLabel); restoredKeys.add(SETTING_DND)
            }
        }
        if (SETTING_RESTRICT_BACKGROUND in applied && useShizuku) {
            val res = ShizukuHelper.runShellCommand(
                context, "cmd netpolicy set restrict-background false"
            )
            if (res?.isSuccess == true) restoredKeys.add(SETTING_RESTRICT_BACKGROUND)
        }

        val remaining = retainedAppliedSettings(applied, restoredKeys)
        val summary = if (restored.isNotEmpty()) {
            strings.shabbatCtrlRestoredPrefix(restored.joinToString(", "))
        } else {
            strings.shabbatCtrlDisabledFallback
        }

        ShabbatRepository.update(context, commit = true) { current ->
            current.copy(
                // Stay active while a restore is still owed, so reconcile
                // keeps retrying instead of forgetting the snapshot.
                isShabbatModeActive = remaining.isNotEmpty(),
                prevWifiEnabled = cfg.prevWifiEnabled.takeIf { SETTING_WIFI in remaining },
                prevBluetoothEnabled = cfg.prevBluetoothEnabled.takeIf { SETTING_BLUETOOTH in remaining },
                prevLocationEnabled = cfg.prevLocationEnabled.takeIf { SETTING_LOCATION in remaining },
                prevBatterySaverEnabled = cfg.prevBatterySaverEnabled.takeIf { SETTING_BATTERY_SAVER in remaining },
                prevAutoSyncEnabled = cfg.prevAutoSyncEnabled.takeIf { SETTING_AUTO_SYNC in remaining },
                prevZenMode = cfg.prevZenMode.takeIf { SETTING_DND in remaining },
                appliedSettings = remaining,
                activeWindowExitMillis = if (remaining.isEmpty()) 0L else cfg.activeWindowExitMillis,
                lastActionSummary = summary
            )
        }
        summary
    }

    private fun readWifiEnabled(context: Context): Boolean? = runCatching {
        val wm = context.applicationContext.getSystemService(WifiManager::class.java) ?: return null
        wm.isWifiEnabled
    }.getOrNull()

    private fun readBluetoothEnabled(context: Context): Boolean? = runCatching {
        val bm = context.getSystemService(BluetoothManager::class.java) ?: return null
        bm.adapter?.isEnabled
    }.getOrNull()

    private fun readLocationEnabled(context: Context): Boolean? = runCatching {
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        LocationManagerCompat.isLocationEnabled(lm)
    }.getOrNull()

    private fun readBatterySaverEnabled(context: Context): Boolean? = runCatching {
        val pm = context.getSystemService(PowerManager::class.java) ?: return null
        pm.isPowerSaveMode
    }.getOrNull()

    private fun readInterruptionFilter(context: Context): Int? = runCatching {
        if (!PermissionHelper.hasNotificationPolicyAccess(context)) return null
        context.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter
    }.getOrNull()

    private suspend fun setWifiEnabled(
        context: Context,
        enabled: Boolean,
        useShizuku: Boolean
    ): Boolean {
        if (useShizuku) {
            val stateWord = if (enabled) "enabled" else "disabled"
            val svcWord = if (enabled) "enable" else "disable"
            val res = ShizukuHelper.runShellCommand(
                context,
                "cmd wifi set-wifi-enabled $stateWord || svc wifi $svcWord"
            )
            if (res?.isSuccess == true) return true
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            val ok = runCatching {
                val wm = context.applicationContext.getSystemService(WifiManager::class.java)
                wm?.setWifiEnabled(enabled) == true
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    @SuppressLint("MissingPermission")
    private suspend fun setBluetoothEnabled(
        context: Context,
        enabled: Boolean,
        useShizuku: Boolean
    ): Boolean {
        if (useShizuku) {
            val word = if (enabled) "enable" else "disable"
            val res = ShizukuHelper.runShellCommand(
                context,
                "cmd bluetooth_manager $word || svc bluetooth $word"
            )
            if (res?.isSuccess == true) return true
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val hasBtPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
            if (hasBtPerm) {
                @Suppress("DEPRECATION")
                val ok = runCatching {
                    val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
                    if (enabled) adapter?.enable() == true else adapter?.disable() == true
                }.getOrDefault(false)
                if (ok) return true
            }
        }
        return false
    }

    private suspend fun setLocationEnabled(
        context: Context,
        enabled: Boolean,
        useShizuku: Boolean,
        hasSecure: Boolean
    ): Boolean {
        if (useShizuku) {
            val boolWord = if (enabled) "true" else "false"
            val modeInt = if (enabled) 3 else 0
            val res = ShizukuHelper.runShellCommand(
                context,
                "cmd location set-location-enabled $boolWord || settings put secure location_mode $modeInt"
            )
            if (res?.isSuccess == true) return true
        }
        if (hasSecure) {
            @Suppress("DEPRECATION")
            val ok = runCatching {
                val mode = if (enabled) {
                    Settings.Secure.LOCATION_MODE_HIGH_ACCURACY
                } else {
                    Settings.Secure.LOCATION_MODE_OFF
                }
                Settings.Secure.putInt(context.contentResolver, Settings.Secure.LOCATION_MODE, mode)
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    private suspend fun setBatterySaverEnabled(
        context: Context,
        enabled: Boolean,
        useShizuku: Boolean,
        hasSecure: Boolean
    ): Boolean {
        val modeInt = if (enabled) 1 else 0
        if (useShizuku) {
            val res = ShizukuHelper.runShellCommand(
                context,
                "cmd power set-mode $modeInt || settings put global low_power $modeInt"
            )
            if (res?.isSuccess == true) return true
        }
        if (hasSecure) {
            val ok = runCatching {
                Settings.Global.putInt(context.contentResolver, "low_power", modeInt)
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    private fun setInterruptionFilter(context: Context, filter: Int): Boolean {
        if (!PermissionHelper.hasNotificationPolicyAccess(context)) return false
        return runCatching {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return false
            nm.setInterruptionFilter(filter)
            true
        }.getOrDefault(false)
    }
}
