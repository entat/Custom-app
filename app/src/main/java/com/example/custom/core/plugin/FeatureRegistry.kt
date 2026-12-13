package com.example.custom.core.plugin

import android.content.Context
import com.example.custom.core.accessibility.AccessibilityFeatureDelegate
import com.example.custom.features.facebook.FacebookLimiterFeature
import com.example.custom.features.night.NightSleepModeFeature
import com.example.custom.features.shabbat.ShabbatModeFeature
import com.example.custom.features.yerushamim.YerushamimLimiterFeature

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
    }

    fun onSystemReschedule(context: Context) {
        plugins.forEach { plugin ->
            if (plugin.isEnabled(context)) {
                plugin.onSystemReschedule(context)
            }
        }
    }

    fun createAccessibilityDelegates(context: Context): List<AccessibilityFeatureDelegate> {
        return plugins.mapNotNull { it.createAccessibilityDelegate(context) }
    }
}
