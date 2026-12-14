package com.example.custom.core.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Allows any [com.example.custom.core.plugin.FeaturePlugin] to react to foreground window changes
 * and periodic 1-second screen ticks without modifying [HubAccessibilityService].
 */
interface AccessibilityFeatureDelegate {
    val featureId: String

    fun onServiceConnected(service: AccessibilityService) {}

    fun onAccessibilityEvent(service: AccessibilityService, event: AccessibilityEvent)

    fun onScreenTick(service: AccessibilityService) {}

    fun onInterrupt() {}

    fun onDestroy() {}
}
