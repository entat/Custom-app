package com.example.custom.features.night

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.example.custom.core.accessibility.AccessibilityFeatureDelegate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NightAccessibilityDelegate(private val appContext: Context) : AccessibilityFeatureDelegate {
    override val featureId = NightSleepModeFeature.FEATURE_ID
    private val overlay = NightBlockerOverlay()
    private var lastScanMillis = 0L
    private var screenReceiverRegistered = false
    private val screenOff = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: android.content.Intent) {
            if (intent.action == android.content.Intent.ACTION_SCREEN_OFF) onInterrupt()
        }
    }

    override fun onServiceConnected(service: AccessibilityService) {
        if (!screenReceiverRegistered) {
            androidx.core.content.ContextCompat.registerReceiver(appContext, screenOff,
                android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
            screenReceiverRegistered = true
        }
    }

    override fun onAccessibilityEvent(service: AccessibilityService, event: AccessibilityEvent) {
        val now = SystemClock.elapsedRealtime()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && now - lastScanMillis < 250L) return
        lastScanMillis = now
        checkAndEnforce(service)
    }

    override fun onScreenTick(service: AccessibilityService) = checkAndEnforce(service)

    private fun checkAndEnforce(service: AccessibilityService) {
        val cfg = NightModeRepository.load(appContext)
        if (!cfg.shouldEnforce()) return overlay.dismiss()

        // Do not scan or enforce against background apps, notification windows, or third-party overlays.
        val windows = runCatching { service.windows }.getOrNull().orEmpty()
        val focused = NightBlockPolicy.singleFocusedWindow(windows) { it.isFocused } ?: return overlay.dismiss()
        if (!NightBlockPolicy.isEligibleWindow(focused.type == AccessibilityWindowInfo.TYPE_APPLICATION, focused.isFocused)) {
            return overlay.dismiss()
        }
        if (windows.any { it.isActive && it.type == AccessibilityWindowInfo.TYPE_SYSTEM }) return overlay.dismiss()
        if (android.os.Build.VERSION.SDK_INT >= 30 && focused.displayId != android.view.Display.DEFAULT_DISPLAY) {
            return overlay.dismiss()
        }
        val root = focused.root ?: return overlay.dismiss()
        val pkg = try { root.packageName?.toString().orEmpty() } finally {
            @Suppress("DEPRECATION")
            root.recycle()
        }
        if (pkg.isBlank()) return overlay.dismiss()
        val (allowed, reason) = NightAppClassifier.isPackageAllowedAtNight(appContext, pkg, cfg)
        if (allowed) return overlay.dismiss()
        val bounds = Rect().also(focused::getBoundsInScreen)
        if (bounds.isEmpty) return overlay.dismiss()
        val appLabel = runCatching {
            val pm = appContext.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
        if (cfg.lastBlockedLabel != appLabel) {
            NightModeRepository.update(appContext) { it.copy(lastBlockedLabel = appLabel) }
        }
        val latest = NightModeRepository.load(appContext)
        val elapsed = SystemClock.elapsedRealtime()
        val deadline = if (latest.isTesting(elapsed)) latest.testUntilElapsedMillis else null
        if (deadline == null && !latest.shouldRunScheduled()) return overlay.dismiss()
        overlay.show(service, bounds, appLabel, reason, NightModeConfig.formatMinutes(latest.endMinutesOfDay), deadline) {
            // Save the release before removing the UI, so a new event cannot reapply it.
            NightModeRepository.release(appContext)
            overlay.dismiss()
            CoroutineScope(Dispatchers.Main.immediate).launch { NightModeController.exitNightMode(appContext) }
        }
    }

    override fun onInterrupt() {
        overlay.dismiss()
        NightModeRepository.cancelTest(appContext)
    }

    override fun onDestroy() {
        if (screenReceiverRegistered) {
            appContext.unregisterReceiver(screenOff)
            screenReceiverRegistered = false
        }
        onInterrupt()
    }
}

internal object NightBlockPolicy {
    fun <T> singleFocusedWindow(windows: List<T>, isFocused: (T) -> Boolean): T? =
        windows.singleOrNull(isFocused)

    fun isEligibleWindow(isAppWindow: Boolean, isFocused: Boolean) = isAppWindow && isFocused
    fun canTarget(isLaunchable: Boolean) = isLaunchable
}
