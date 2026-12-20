package com.example.custom.core.plugin

import android.content.Context
import com.example.custom.core.accessibility.AccessibilityFeatureDelegate
import com.example.custom.features.facebook.FacebookLimiterFeature
import com.example.custom.features.night.NightSleepModeFeature
import com.example.custom.features.shabbat.ShabbatModeFeature
import com.example.custom.features.yerushamim.YerushamimLimiterFeature
import com.example.custom.features.night.NightModeController
import com.example.custom.features.shabbat.ShabbatDeviceController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Central registry of all modular features in Custom Hub.
 *
 * Adding a new feature only requires registering its [FeaturePlugin] object here.
 */
object FeatureRegistry {

    val plugins: List<FeaturePlugin> = listOf(
        FacebookLimiterFeature,
        NightSleepModeFeature,
        ShabbatModeFeature,
        YerushamimLimiterFeature
    )

    fun findById(id: String): FeaturePlugin? = plugins.firstOrNull { it.metadata.id == id }

    fun onAppStart(context: Context) {
        plugins.forEach { it.onAppStart(context) }
        reconcileScheduledModes(context)
    }

    fun onSystemReschedule(context: Context) {
        // Deliberately not filtered by isEnabled: a feature disabled while
        // its session was active still has device settings to restore after
        // boot or a clock change.
        plugins.forEach { it.onSystemReschedule(context) }
        reconcileScheduledModes(context)
    }

    /**
     * Converges Shabbat/night sessions with the current time window, so a
     * device that was off at a window boundary does not stay stuck in (or
     * out of) the mode until the next scheduled alarm.
     */
    private fun reconcileScheduledModes(context: Context) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { ShabbatDeviceController.reconcile(appContext) }
            runCatching { NightModeController.reconcile(appContext) }
        }
    }

    fun createAccessibilityDelegates(context: Context): List<AccessibilityFeatureDelegate> {
        return plugins.mapNotNull { it.createAccessibilityDelegate(context) }
    }
}
