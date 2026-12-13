package com.example.custom.features.night

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.example.custom.core.accessibility.AccessibilityFeatureDelegate
import java.util.concurrent.ConcurrentHashMap

/**
 * During the Night Sleep Window (default 00:30–07:00), blocks any non-essential app on screen
 * immediately — including Facebook regardless of remaining daily quota, browsers, social media,
 * video streaming, and games.
 */
class NightAccessibilityDelegate(
    private val appContext: Context
) : AccessibilityFeatureDelegate {

    override val featureId: String = NightSleepModeFeature.FEATURE_ID

    private val overlay = NightBlockerOverlay(appContext)
    private val labelCache = ConcurrentHashMap<String, String>()
    private var lastEventScanMs = 0L
    private var lastBlockActionMs = 0L

    override fun onAccessibilityEvent(service: AccessibilityService, event: AccessibilityEvent) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastEventScanMs < 250L && event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            return
        }
        lastEventScanMs = now
        checkAndEnforce(service)
    }

    override fun onScreenTick(service: AccessibilityService) {
        checkAndEnforce(service)
    }

    private fun checkAndEnforce(service: AccessibilityService) {
        val cfg = NightModeRepository.load(appContext)
        if (!cfg.enabled || !cfg.isCurrentlyNightWindow()) {
            overlay.dismiss()
            return
        }

        val packagesOnScreen = collectVisiblePackages(service)
        for (pkg in packagesOnScreen) {
            val (allowed, reason) = NightAppClassifier.isPackageAllowedAtNight(appContext, pkg, cfg)
            if (!allowed) {
                val appLabel = resolveAppLabel(pkg)
                NightModeRepository.update(appContext) {
                    it.copy(lastBlockedLabel = appLabel, isNightSessionActive = true)
                }
                enforceBlock(service, appLabel, reason, NightModeConfig.formatMinutes(cfg.endMinutesOfDay))
                return
            }
        }
    }

    private fun collectVisiblePackages(service: AccessibilityService): List<String> {
        val result = ArrayList<String>(4)
        val windows = runCatching { service.windows }.getOrNull()
        if (!windows.isNullOrEmpty()) {
            for (window in windows) {
                val root = window.root ?: continue
                val pkg = root.packageName?.toString().orEmpty()
                @Suppress("DEPRECATION")
                root.recycle()
                if (pkg.isNotBlank() && pkg != appContext.packageName) {
                    result.add(pkg)
                }
            }
        }
        if (result.isEmpty()) {
            val active = service.rootInActiveWindow
            if (active != null) {
                val pkg = active.packageName?.toString().orEmpty()
                @Suppress("DEPRECATION")
                active.recycle()
                if (pkg.isNotBlank() && pkg != appContext.packageName) {
                    result.add(pkg)
                }
            }
        }
        return result
    }

    private fun enforceBlock(
        service: AccessibilityService,
        appLabel: String,
        reason: String,
        endTimeFormatted: String
    ) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockActionMs < 750L) return
        lastBlockActionMs = now

        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        if (Settings.canDrawOverlays(appContext)) {
            overlay.show(appLabel, reason, endTimeFormatted) {
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            }
        } else {
            NightBlockedActivity.launch(appContext, appLabel, reason, endTimeFormatted)
        }
    }

    private fun resolveAppLabel(packageName: String): String {
        return labelCache.getOrPut(packageName) {
            val pm = appContext.packageManager
            runCatching {
                val info = pm.getApplicationInfo(packageName, 0)
                pm.getApplicationLabel(info).toString()
            }.getOrDefault(packageName)
        }
    }

    override fun onDestroy() {
        overlay.dismiss()
    }
}
