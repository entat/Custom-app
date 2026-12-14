package com.example.custom.features.facebook

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.custom.core.i18n.AppStrings
import com.example.custom.core.i18n.LanguageRepository
import com.example.custom.ui.theme.ThemePrefs
import com.example.custom.ui.theme.TransitPalette
import androidx.compose.ui.graphics.toArgb

class FacebookBlockerOverlay(private val appContext: Context) {
    private var overlayView: View? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun show(
        sourceLabel: String,
        limitMinutes: Int,
        onDismissToHome: () -> Unit,
        customSubtitle: String? = null
    ) {
        if (!Settings.canDrawOverlays(appContext)) return
        mainHandler.post {
            if (overlayView != null) return@post
            val wm = appContext.getSystemService(WindowManager::class.java) ?: return@post
            val strings = AppStrings.forContext(appContext)
            val isRtl = LanguageRepository.isHebrew(appContext)
            val colors = if (ThemePrefs.isDarkTheme(appContext)) TransitPalette.dark else TransitPalette.light

            val container = LinearLayout(appContext).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(colors.screen.toArgb())
                setPadding(32, 32, 32, 32)
                layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            }

            val card = LinearLayout(appContext).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(28, 28, 28, 28)
                background = GradientDrawable().apply {
                    setColor(colors.surface.toArgb())
                    cornerRadius = 2f
                    setStroke(2, colors.line.toArgb())
                }
            }

            val title = TextView(appContext).apply {
                text = strings.fbBlockedOverlayTitle
                textSize = 22f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colors.ink.toArgb())
                gravity = Gravity.CENTER
            }

            val subtitle = TextView(appContext).apply {
                text = customSubtitle ?: strings.fbBlockedOverlayBody(limitMinutes, sourceLabel)
                textSize = 15f
                setTextColor(colors.muted.toArgb())
                gravity = Gravity.CENTER
                setPadding(0, 24, 0, 40)
            }

            val button = Button(appContext).apply {
                text = strings.fbReturnHomeBtn
                setTextColor(colors.white.toArgb())
                textSize = 15f
                setPadding(24, 14, 24, 14)
                background = GradientDrawable().apply {
                    setColor(colors.accent.toArgb())
                    cornerRadius = 2f
                    setStroke(2, colors.line.toArgb())
                }
                setOnClickListener {
                    dismiss()
                    onDismissToHome()
                }
            }

            card.addView(title)
            card.addView(subtitle)
            card.addView(button)
            container.addView(card)

            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.TRANSLUCENT
            )

            runCatching {
                wm.addView(container, params)
                overlayView = container
            }
        }
    }

    fun dismiss() {
        mainHandler.post {
            val view = overlayView ?: return@post
            val wm = appContext.getSystemService(WindowManager::class.java)
            runCatching { wm?.removeViewImmediate(view) }
            overlayView = null
        }
    }
}
