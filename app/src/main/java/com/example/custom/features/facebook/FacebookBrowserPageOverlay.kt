package com.example.custom.features.facebook

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import com.example.custom.core.i18n.AppStrings
import com.example.custom.core.i18n.LanguageRepository
import androidx.core.graphics.toColorInt

/** Covers only the visible web content, keeping the browser's own controls touchable. */
internal class FacebookBrowserPageOverlay {
    private var overlay: TextView? = null
    private var manager: WindowManager? = null
    private var currentBounds: Rect? = null

    fun show(service: AccessibilityService, bounds: Rect, limitMinutes: Int) {
        if (bounds.isEmpty) return dismiss()
        val wm = manager ?: service.getSystemService(WindowManager::class.java) ?: return
        val strings = AppStrings.forContext(service)
        val message = strings.fbBrowserLimit(limitMinutes)
        val existing = overlay
        if (existing != null && currentBounds == bounds && existing.text == message) return
        val params = WindowManager.LayoutParams(
            bounds.width(), bounds.height(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE
        ).apply {
            @Suppress("RtlHardcoded")
            gravity = Gravity.TOP or Gravity.LEFT // Bounds are physical screen coordinates.
            x = bounds.left
            y = bounds.top
            title = "Custom Hub Facebook limit"
        }
        try {
            if (existing != null) {
                existing.text = message
                wm.updateViewLayout(existing, params)
            } else {
                val view = TextView(service).apply {
                    text = message
                    gravity = Gravity.CENTER
                    textSize = 18f
                    setPadding(24, 24, 24, 24)
                    setTextColor("#111111".toColorInt())
                    layoutDirection = if (LanguageRepository.isHebrew(service)) {
                        android.view.View.LAYOUT_DIRECTION_RTL
                    } else {
                        android.view.View.LAYOUT_DIRECTION_LTR
                    }
                    textDirection = if (LanguageRepository.isHebrew(service)) {
                        android.view.View.TEXT_DIRECTION_RTL
                    } else {
                        android.view.View.TEXT_DIRECTION_LTR
                    }
                    background = GradientDrawable().apply {
                        setColor("#EBEBEB".toColorInt())
                        cornerRadius = 2f
                        setStroke(2, "#18181B".toColorInt())
                    }
                    // Consume touches inside the blocked page, but never outside this window.
                    isClickable = true
                }
                wm.addView(view, params)
                overlay = view
                manager = wm
            }
            currentBounds = Rect(bounds)
        } catch (_: RuntimeException) {
            dismiss()
        }
    }

    fun dismiss() {
        overlay?.let { view -> runCatching { manager?.removeViewImmediate(view) } }
        overlay = null
        manager = null
        currentBounds = null
    }
}
