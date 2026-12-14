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
    private var lastReelFeed = false
    private var currentMessengerFeedCounted = false
    private var messengerLinkDetectedMs = 0L
    private var messengerSharedReelActive = false
    private var messengerReelBlocked = false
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
            ownPackageName = appContext.packageName
        )

        if (detection.isMessengerContext && detection.hasMessengerSharedReelLink) {
            messengerLinkDetectedMs = now
        }
        val isMessengerApp = detection.isMessengerContext ||
            detection.packageName in FacebookUrlMatcher.messengerPackages
        val shouldEnforceForContent = MessengerReelLimitRule.shouldInspectWindow(
            detected = detection.detected,
            isMessengerApp = isMessengerApp,
            isReelFeed = detection.isReelFeed
        )

        handleMessengerReelRule(
            service,
            detection,
            FacebookUsageRepository.load(appContext),
            event.eventType,
            now
        )

        FacebookUsageRepository.updatePresence(appContext, shouldEnforceForContent, detection.sourceLabel)
        if (shouldEnforceForContent &&
            MessengerReelLimitRule.shouldBlockDailyLimit(snapshot.isLimitReached)
        ) {
            enforceBlock(service, detection, snapshot.dailyLimitMinutes)
        } else {
            consecutiveBlocks = 0
            if (!messengerReelBlocked) overlay.dismiss()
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
            ownPackageName = appContext.packageName
        )

        val now = SystemClock.elapsedRealtime()
        if (detection.isMessengerContext && detection.hasMessengerSharedReelLink) {
            messengerLinkDetectedMs = now
        }
        val isMessengerApp = detection.isMessengerContext ||
            detection.packageName in FacebookUrlMatcher.messengerPackages
        val shouldEnforceForContent = MessengerReelLimitRule.shouldInspectWindow(
            detected = detection.detected,
            isMessengerApp = isMessengerApp,
            isReelFeed = detection.isReelFeed
        )
        val updated = if (shouldEnforceForContent) {
            FacebookUsageRepository.recordSecondOnFacebook(appContext, detection.sourceLabel)
        } else {
            FacebookUsageRepository.load(appContext)
        }

        handleMessengerReelRule(
            service,
            detection,
            updated,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            now
        )

        if (!shouldEnforceForContent) {
            FacebookUsageRepository.updatePresence(appContext, onFacebook = false)
            consecutiveBlocks = 0
            if (!messengerReelBlocked) overlay.dismiss()
            browserOverlay.dismiss()
            return
        }

        if (MessengerReelLimitRule.shouldBlockDailyLimit(updated.isLimitReached)) {
            enforceBlock(service, detection, updated.dailyLimitMinutes)
        } else {
            if (!messengerReelBlocked) overlay.dismiss()
            browserOverlay.dismiss()
        }
    }

    private fun handleMessengerReelRule(
        service: AccessibilityService,
        detection: FacebookDetectionResult,
        snapshot: com.example.custom.features.facebook.FacebookUsageSnapshot,
        eventType: Int,
        nowMs: Long
    ) {
        val isAllowedSharedReel = MessengerReelLimitRule.isAllowedSharedReel(
            isReelFeed = detection.isReelFeed,
            linkedRecently = MessengerReelLimitRule.isRecentMessengerLink(
                nowMs,
                messengerLinkDetectedMs
            ),
            alreadyActive = messengerSharedReelActive
        )
        if (!isAllowedSharedReel) {
            lastReelFeed = false
            currentMessengerFeedCounted = false
            messengerSharedReelActive = false
            messengerReelBlocked = false
            return
        }

        messengerSharedReelActive = true

        if (!lastReelFeed) {
            lastReelFeed = true
            currentMessengerFeedCounted = false
            messengerReelBlocked = false
        }

        val reelLimitEnabled = MessengerReelLimitRule.shouldEnforceLimit(
            settingEnabled = snapshot.limitMessengerSentReels,
            dailyLimitReached = snapshot.isLimitReached
        )
        if (reelLimitEnabled && !currentMessengerFeedCounted) {
            FacebookUsageRepository.recordMessengerReelViewed(appContext)
            currentMessengerFeedCounted = true
        } else if (reelLimitEnabled && eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            val updatedBeforeScroll = FacebookUsageRepository.load(appContext)
            val viewedCount = MessengerReelLimitRule.scrolled(
                updatedBeforeScroll.messengerReelsViewedToday
            )
            repeat(viewedCount - updatedBeforeScroll.messengerReelsViewedToday) {
                FacebookUsageRepository.recordMessengerReelViewed(appContext)
            }
        }

        val updated = FacebookUsageRepository.load(appContext)
        if (reelLimitEnabled && MessengerReelLimitRule.shouldBlock(updated.messengerReelsViewedToday)) {
            messengerReelBlocked = true
            val now = SystemClock.elapsedRealtime()
            if (now - lastBlockActionMs >= 700L) {
                lastBlockActionMs = now
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                if (Settings.canDrawOverlays(appContext)) {
                    val isHebrew = com.example.custom.core.i18n.LanguageRepository.isHebrew(appContext)
                    val message = if (isHebrew) {
                        "ניתן לצפות רק ברילס שנשלח לך ב-Messenger. נא לעצור את הגלילה."
                    } else {
                        "You can view only the Reel sent to you in Messenger. Stop scrolling."
                    }
                    overlay.show(
                        sourceLabel = "Messenger Reels",
                        limitMinutes = 1,
                        onDismissToHome = {
                            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                        },
                        customSubtitle = message
                    )
                } else {
                    FacebookBlockedActivity.launch(appContext, "Messenger Reels", 1)
                }
            }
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
        val isMessengerApp = detection.isMessengerContext ||
            detection.packageName in FacebookUrlMatcher.messengerPackages
        if (FacebookUrlMatcher.isFacebookPackage(detection.packageName) ||
            consecutiveBlocks >= 2 && !isMessengerApp
        ) {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        } else {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }

        if (Settings.canDrawOverlays(appContext)) {
            overlay.show(
                sourceLabel = sourceLabel,
                limitMinutes = limitMinutes,
                onDismissToHome = {
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                }
            )
        } else {
            FacebookBlockedActivity.launch(appContext, sourceLabel, limitMinutes)
        }
    }

    override fun onDestroy() {
        overlay.dismiss()
        browserOverlay.dismiss()
    }
}
