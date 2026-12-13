package com.example.custom.features.night

import android.content.Context
import android.graphics.Color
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

class NightBlockerOverlay(private val appContext: Context) {
    private var overlayView: View? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun show(appName: String, reason: String, endTimeFormatted: String, onDismissToHome: () -> Unit) {
        if (!Settings.canDrawOverlays(appContext)) return
        mainHandler.post {
            if (overlayView != null) return@post
            val wm = appContext.getSystemService(WindowManager::class.java) ?: return@post
            val strings = AppStrings.forContext(appContext)
            val isRtl = LanguageRepository.isHebrew(appContext)

            val container = LinearLayout(appContext).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(Color.parseColor("#F20B1020"))
                setPadding(64, 64, 64, 64)
                layoutDirection = if (isRtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            }

            val card = LinearLayout(appContext).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(56, 56, 56, 56)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#182032"))
                    cornerRadius = 48f
                }
            }

            val title = TextView(appContext).apply {
                text = strings.nightOverlayTitle
                textSize = 22f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            }

            val subtitle = TextView(appContext).apply {
                text = strings.nightOverlayBody(appName, reason, endTimeFormatted)
                textSize = 15f
                setTextColor(Color.parseColor("#CBD5E1"))
                gravity = Gravity.CENTER
                setPadding(0, 24, 0, 40)
            }

            val button = Button(appContext).apply {
                text = strings.fbReturnHomeBtn
                setTextColor(Color.WHITE)
                textSize = 15f
                setPadding(48, 24, 48, 24)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#6366F1"))
                    cornerRadius = 28f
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
