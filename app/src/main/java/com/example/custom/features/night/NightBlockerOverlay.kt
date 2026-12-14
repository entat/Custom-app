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
import androidx.compose.ui.graphics.toArgb
import com.example.custom.ui.theme.ThemePrefs
import com.example.custom.ui.theme.TransitPalette

/** Blocks one verified app window without launching an Activity or taking system input focus. */
internal class NightBlockerOverlay {
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var expiry: Runnable? = null
    private var lastDeadline: Long? = null
    private var view: LinearLayout? = null
    private var manager: WindowManager? = null
    private var lastBounds: Rect? = null
    private var lastText: String? = null

    fun show(service: AccessibilityService, bounds: Rect, label: String, reason: String, end: String,
             testDeadline: Long?, onRelease: () -> Unit) {
        val strings = AppStrings.forContext(service)
        val colors = if (ThemePrefs.isDarkTheme(service)) TransitPalette.dark else TransitPalette.light
        val message = if (testDeadline != null) strings.nightTestStatus else strings.nightOverlayBody(label, reason, end)
        if (view != null && lastBounds == bounds && lastText == message && lastDeadline == testDeadline) return
        val originalBounds = Rect(bounds)
        dismiss()
        if (view != null) return
        val wm = service.getSystemService(WindowManager::class.java) ?: return
        val content = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = if (LanguageRepository.isHebrew(service)) android.view.View.LAYOUT_DIRECTION_RTL else android.view.View.LAYOUT_DIRECTION_LTR
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(colors.surface.toArgb())
                cornerRadius = 2f
                setStroke(2, colors.line.toArgb())
            }
            setPadding(20, 20, 20, 20)
            isClickable = true
            addView(TextView(service).apply {
                text = message
                gravity = Gravity.CENTER
                textSize = 17f
                setTextColor(colors.ink.toArgb())
            })
            addView(Button(service).apply {
                text = strings.nightTestExitBtn
                setTextColor(colors.white.toArgb())
                setPadding(24, 14, 24, 14)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(colors.accent.toArgb())
                    cornerRadius = 2f
                    setStroke(2, colors.line.toArgb())
                }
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
        if (testDeadline != null) {
            val remaining = testDeadline - android.os.SystemClock.elapsedRealtime()
            if (remaining <= 0L) return
            val cleanup = Runnable { dismiss() }
            if (!handler.postDelayed(cleanup, remaining)) return
            expiry = cleanup
        }
        manager = wm
        view = content
        try {
            wm.addView(content, params)
            lastBounds = originalBounds
            lastText = message
            lastDeadline = testDeadline
        } catch (_: RuntimeException) {
            dismiss() // Never launch a fallback Activity.
        }
    }

    fun dismiss() {
        val current = view
        if (current != null &&
            runCatching { manager?.removeViewImmediate(current) }.isFailure && current.isAttachedToWindow) {
            // Keep the reference for another removal attempt; never attach a second overlay.
            expiry?.let(handler::removeCallbacks)
            val retry = Runnable { dismiss() }
            expiry = retry
            handler.postDelayed(retry, 250L)
            return
        }
        expiry?.let(handler::removeCallbacks)
        expiry = null
        lastDeadline = null
        view = null
        manager = null
        lastBounds = null
        lastText = null
    }
}
