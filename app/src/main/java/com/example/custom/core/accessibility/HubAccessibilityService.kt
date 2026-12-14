package com.example.custom.core.accessibility

import android.accessibilityservice.AccessibilityService
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import com.example.custom.core.plugin.FeatureRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Single AccessibilityService shared by all modular features.
 * Delegates events and 1-second active-screen ticks to all enabled [AccessibilityFeatureDelegate]s.
 */
class HubAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var delegates: List<AccessibilityFeatureDelegate> = emptyList()
    private var tickerJob: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isRunning.value = true
        delegates.forEach { it.onDestroy() }
        delegates = FeatureRegistry.createAccessibilityDelegates(applicationContext)
        delegates.forEach { it.onServiceConnected(this) }
        startTicker()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        delegates.forEach { delegate ->
            try {
                delegate.onAccessibilityEvent(this, event)
            } catch (_: Throwable) {
            }
        }
    }

    override fun onInterrupt() {
        tickerJob?.cancel()
        delegates.forEach { it.onInterrupt() }
    }

    override fun onDestroy() {
        _isRunning.value = false
        tickerJob?.cancel()
        delegates.forEach { it.onDestroy() }
        delegates = emptyList()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            val powerManager = getSystemService(PowerManager::class.java)
            while (isActive) {
                delay(1_000L)
                val isInteractive = powerManager?.isInteractive ?: true
                if (isInteractive) {
                    delegates.forEach { delegate ->
                        try {
                            delegate.onScreenTick(this@HubAccessibilityService)
                        } catch (_: Throwable) {
                        }
                    }
                }
            }
        }
    }

    companion object {
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
    }
}
