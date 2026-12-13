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

object ShabbatDeviceController {

    suspend fun enterShabbatMode(context: Context): String {
        val cfg = ShabbatRepository.load(context)
        val strings = AppStrings.forContext(context)
        val useShizuku = ShizukuHelper.refreshStatus() == ShizukuStatus.READY
        val hasSecure = PermissionHelper.hasWriteSecureSettings(context)

        val prevWifi = readWifiEnabled(context)
        val prevBt = readBluetoothEnabled(context)
        val prevLoc = readLocationEnabled(context)
        val prevBs = readBatterySaverEnabled(context)
        val prevSync = runCatching { ContentResolver.getMasterSyncAutomatically() }.getOrNull()
        val prevZen = readInterruptionFilter(context)

        val applied = mutableListOf<String>()
        val skipped = mutableListOf<String>()

        if (cfg.toggleLocation) {
            if (setLocationEnabled(context, enabled = false, useShizuku, hasSecure)) {
                applied.add(strings.shabbatCtrlLocOff)
            } else {
                skipped.add(strings.shabbatCtrlLocLabel)
            }
        }

        if (cfg.toggleBatterySaver) {
            if (setBatterySaverEnabled(context, enabled = true, useShizuku, hasSecure)) {
                applied.add(strings.shabbatCtrlBsOn)
            } else {
                skipped.add(strings.shabbatCtrlBsLabel)
            }
        }

        if (cfg.toggleWifi) {
            if (setWifiEnabled(context, enabled = false, useShizuku)) {
                applied.add(strings.shabbatCtrlWifiOff)
            } else {
                skipped.add(strings.shabbatCtrlWifiLabel)
            }
        }

        if (cfg.toggleBluetooth) {
            if (setBluetoothEnabled(context, enabled = false, useShizuku)) {
                applied.add(strings.shabbatCtrlBtOff)
            } else {
                skipped.add(strings.shabbatCtrlBtLabel)
            }
        }

        if (cfg.toggleAutoSync) {
            val ok = runCatching { ContentResolver.setMasterSyncAutomatically(false) }.isSuccess
            if (ok) applied.add(strings.shabbatCtrlSyncOff) else skipped.add(strings.shabbatCtrlSyncLabel)
        }

        if (cfg.toggleDoNotDisturb) {
            if (setInterruptionFilter(context, NotificationManager.INTERRUPTION_FILTER_PRIORITY)) {
                applied.add(strings.shabbatCtrlDndOn)
            } else {
                skipped.add(strings.shabbatCtrlDndLabel)
            }
        }

        if (useShizuku) {
            ShizukuHelper.runShellCommand(context, "settings put secure doze_always_on 0")
            ShizukuHelper.runShellCommand(context, "cmd netpolicy set restrict-background true")
        }

        val summary = buildString {
            if (applied.isNotEmpty()) append(strings.shabbatCtrlAppliedPrefix(applied.joinToString(", ")))
            if (skipped.isNotEmpty()) {
                if (isNotEmpty()) append(" • ")
                append(strings.shabbatCtrlSkippedPrefix(skipped.joinToString(", ")))
            }
        }.ifBlank { strings.shabbatCtrlEnabledFallback }

        ShabbatRepository.update(context) { current ->
            current.copy(
                isShabbatModeActive = true,
                prevWifiEnabled = prevWifi,
                prevBluetoothEnabled = prevBt,
                prevLocationEnabled = prevLoc,
                prevBatterySaverEnabled = prevBs,
                prevAutoSyncEnabled = prevSync,
                prevZenMode = prevZen,
                lastActionSummary = summary
            )
        }
        return summary
    }

    suspend fun exitShabbatMode(context: Context): String {
        val cfg = ShabbatRepository.load(context)
        val strings = AppStrings.forContext(context)
        val useShizuku = ShizukuHelper.refreshStatus() == ShizukuStatus.READY
        val hasSecure = PermissionHelper.hasWriteSecureSettings(context)

        val restored = mutableListOf<String>()

        if (cfg.toggleBatterySaver && cfg.prevBatterySaverEnabled != null) {
            if (setBatterySaverEnabled(context, cfg.prevBatterySaverEnabled, useShizuku, hasSecure)) {
                restored.add(strings.shabbatCtrlBsLabel)
            }
        }

        if (cfg.toggleLocation && cfg.prevLocationEnabled != null) {
            if (setLocationEnabled(context, cfg.prevLocationEnabled, useShizuku, hasSecure)) {
                restored.add(strings.shabbatCtrlLocLabel)
            }
        }

        if (cfg.toggleWifi && cfg.prevWifiEnabled != null) {
            if (setWifiEnabled(context, cfg.prevWifiEnabled, useShizuku)) {
                restored.add(strings.shabbatCtrlWifiLabel)
            }
        }

        if (cfg.toggleBluetooth && cfg.prevBluetoothEnabled != null) {
            if (setBluetoothEnabled(context, cfg.prevBluetoothEnabled, useShizuku)) {
                restored.add(strings.shabbatCtrlBtLabel)
            }
        }

        if (cfg.toggleAutoSync && cfg.prevAutoSyncEnabled != null) {
            val ok = runCatching {
                ContentResolver.setMasterSyncAutomatically(cfg.prevAutoSyncEnabled)
            }.isSuccess
            if (ok) restored.add(strings.shabbatCtrlSyncLabel)
        }

        if (cfg.toggleDoNotDisturb && cfg.prevZenMode != null) {
            if (setInterruptionFilter(context, cfg.prevZenMode)) {
                restored.add(strings.shabbatCtrlDndLabel)
            }
        }

        if (useShizuku) {
            ShizukuHelper.runShellCommand(context, "cmd netpolicy set restrict-background false")
        }

        val summary = if (restored.isNotEmpty()) {
            strings.shabbatCtrlRestoredPrefix(restored.joinToString(", "))
        } else {
            strings.shabbatCtrlDisabledFallback
        }

        ShabbatRepository.update(context) { current ->
            current.copy(
                isShabbatModeActive = false,
                prevWifiEnabled = null,
                prevBluetoothEnabled = null,
                prevLocationEnabled = null,
                prevBatterySaverEnabled = null,
                prevAutoSyncEnabled = null,
                prevZenMode = null,
                lastActionSummary = summary
            )
        }
        return summary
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
