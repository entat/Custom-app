package com.example.custom.features.night

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.custom.core.i18n.AppStrings
import com.example.custom.core.i18n.LanguageRepository

/** Blocks one verified app window without launching an Activity or taking system input focus. */
internal class NightBlockerOverlay {
    private var view: LinearLayout? = null
    private var manager: WindowManager? = null
    private var lastBounds: Rect? = null
    private var lastText: String? = null

    fun show(service: AccessibilityService, bounds: Rect, label: String, reason: String, end: String,
             testing: Boolean, onRelease: () -> Unit) {
        val strings = AppStrings.forContext(service)
        val message = if (testing) strings.nightTestStatus else strings.nightOverlayBody(label, reason, end)
        if (view != null && lastBounds == bounds && lastText == message) return
        val originalBounds = Rect(bounds)
        dismiss()
        val wm = service.getSystemService(WindowManager::class.java) ?: return
        val content = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = if (LanguageRepository.isHebrew(service)) android.view.View.LAYOUT_DIRECTION_RTL else android.view.View.LAYOUT_DIRECTION_LTR
            setBackgroundColor(0xFF121A2B.toInt())
            setPadding(24, 24, 24, 24)
            isClickable = true
            addView(TextView(service).apply {
                text = message
                gravity = Gravity.CENTER
                textSize = 17f
                setTextColor(0xFFFFFFFF.toInt())
            })
            addView(Button(service).apply {
                text = strings.nightTestExitBtn
                setOnClickListener { onRelease() }
            })
        }
        val params = WindowManager.LayoutParams(
            bounds.width(), bounds.height(), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.OPAQUE
        ).apply {
            // Translate screen coordinates into the inset-safe overlay frame.
            @Suppress("DEPRECATION")
            val frame = if (android.os.Build.VERSION.SDK_INT >= 30) {
                val metrics = wm.currentWindowMetrics
                val insets = metrics.windowInsets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemBars())
                Rect(metrics.bounds).apply { left += insets.left; top += insets.top; right -= insets.right; bottom -= insets.bottom }
            } else {
                val visible = Rect()
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getRectSize(visible)
                visible
            }
            val clipped = Rect(bounds)
            if (!clipped.intersect(frame)) return
            width = clipped.width()
            height = clipped.height()
            @Suppress("RtlHardcoded")
            gravity = Gravity.TOP or Gravity.LEFT
            x = clipped.left - frame.left
            y = clipped.top - frame.top
            title = "Custom Hub Night Mode"
        }
        try {
            wm.addView(content, params)
            view = content
            manager = wm
            lastBounds = originalBounds
            lastText = message
        } catch (_: RuntimeException) {
            // Fail open. Never launch a replacement screen if the overlay cannot be attached.
        }
    }

    fun dismiss() {
        view?.let { runCatching { manager?.removeViewImmediate(it) } }
        view = null
        manager = null
        lastBounds = null
        lastText = null
    }
}
