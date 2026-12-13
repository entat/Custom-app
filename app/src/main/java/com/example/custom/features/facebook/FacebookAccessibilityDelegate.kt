package com.example.custom.features.facebook

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.example.custom.core.accessibility.AccessibilityFeatureDelegate

/**
 * Monitors all interactive windows for Facebook usage (native app, Lite, any browser,
 * Chrome Custom Tabs, WebAPKs, or in-app WebViews inside Messenger/WhatsApp/etc.).
 * Enforces the daily limit immediately once reached.
 */
class FacebookAccessibilityDelegate(
    private val appContext: Context
) : AccessibilityFeatureDelegate {

    override val featureId: String = FacebookLimiterFeature.FEATURE_ID

    private val overlay = FacebookBlockerOverlay(appContext)
    private var lastEventScanMs = 0L
    private var lastBlockActionMs = 0L
    private var consecutiveBlocks = 0
    private val browserOverlay = FacebookBrowserPageOverlay()

    override fun onAccessibilityEvent(service: AccessibilityService, event: AccessibilityEvent) {
        val snapshot = FacebookUsageRepository.load(appContext)
        if (!snapshot.enabled) {
            overlay.dismiss()
            browserOverlay.dismiss()
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastEventScanMs < 250L && event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            return
        }
        lastEventScanMs = now

        val detection = FacebookWindowDetector.detectOnScreen(
            service = service,
            ownPackageName = appContext.packageName,
            includeMessengerApp = snapshot.includeMessengerApp
        )

        FacebookUsageRepository.updatePresence(appContext, detection.detected, detection.sourceLabel)
        if (detection.detected && snapshot.isLimitReached) {
            enforceBlock(service, detection, snapshot.dailyLimitMinutes)
        } else {
            consecutiveBlocks = 0
            browserOverlay.dismiss()
        }
    }

    override fun onScreenTick(service: AccessibilityService) {
        val snapshot = FacebookUsageRepository.load(appContext)
        if (!snapshot.enabled) {
            overlay.dismiss()
            browserOverlay.dismiss()
            return
        }

        val detection = FacebookWindowDetector.detectOnScreen(
            service = service,
            ownPackageName = appContext.packageName,
            includeMessengerApp = snapshot.includeMessengerApp
        )

        if (!detection.detected) {
            FacebookUsageRepository.updatePresence(appContext, onFacebook = false)
            consecutiveBlocks = 0
            browserOverlay.dismiss()
            return
        }

        val updated = FacebookUsageRepository.recordSecondOnFacebook(appContext, detection.sourceLabel)
        if (updated.isLimitReached) {
            enforceBlock(service, detection, updated.dailyLimitMinutes)
        } else {
            browserOverlay.dismiss()
        }
    }

    private fun enforceBlock(
        service: AccessibilityService,
        detection: FacebookDetectionResult,
        limitMinutes: Int
    ) {
        if (detection.isBrowser) {
            consecutiveBlocks = 0
            overlay.dismiss()
            val bounds = detection.browserContentBounds
            if (bounds != null) browserOverlay.show(service, bounds, limitMinutes)
            else browserOverlay.dismiss()
            return
        }
        browserOverlay.dismiss()
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockActionMs < 700L) return
        lastBlockActionMs = now
        consecutiveBlocks++
        val sourceLabel = detection.sourceLabel
        if (FacebookUrlMatcher.isFacebookPackage(detection.packageName, includeMessengerApp = true) || consecutiveBlocks >= 2) {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        } else {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }

        if (Settings.canDrawOverlays(appContext)) {
            overlay.show(sourceLabel, limitMinutes) {
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            }
        } else {
            FacebookBlockedActivity.launch(appContext, sourceLabel, limitMinutes)
        }
    }

    override fun onDestroy() {
        overlay.dismiss()
        browserOverlay.dismiss()
    }
}
