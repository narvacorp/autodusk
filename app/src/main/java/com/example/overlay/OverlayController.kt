package com.example.overlay

import com.example.R
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class OverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var dimmerView: View? = null
    private var dimmerParams: WindowManager.LayoutParams? = null
    private var fadeStartBrightness: Float? = null
    private var preFadeContainer: LinearLayout? = null
    private var preFadeSubtitleView: TextView? = null

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun updateFadeProgress(progress: Float) {
        val clampedProgress = progress.coerceIn(0f, 1f)
        val clampedAlpha = (clampedProgress * 0.92f).coerceIn(0f, 0.92f)

        mainHandler.post {
            if (!canDrawOverlays() || windowManager == null) return@post

            val startBrightness = fadeStartBrightness ?: readNormalizedSystemBrightness().also {
                fadeStartBrightness = it
            }
            val targetBrightness = if (startBrightness < 0f) {
                startBrightness
            } else {
                (startBrightness * (1f - clampedProgress)).coerceIn(0.005f, startBrightness)
            }

            val existing = dimmerView
            val existingParams = dimmerParams
            if (existing == null || existingParams == null) {
                val overlay = View(context).apply {
                    setBackgroundColor(Color.BLACK)
                    this.alpha = clampedAlpha
                }
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    overlayWindowType(),
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    screenBrightness = targetBrightness
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                try {
                    windowManager.addView(overlay, params)
                    dimmerView = overlay
                    dimmerParams = params
                } catch (_: Exception) {
                    dimmerView = null
                    dimmerParams = null
                }
            } else {
                existing.alpha = clampedAlpha
                existingParams.screenBrightness = targetBrightness
                try {
                    windowManager.updateViewLayout(existing, existingParams)
                } catch (_: Exception) {
                }
            }
        }
    }

    fun removeDimmerOverlay() {
        mainHandler.post {
            fadeStartBrightness = null
            val view = dimmerView ?: return@post
            val params = dimmerParams
            dimmerView = null
            dimmerParams = null
            if (params != null) {
                params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                try {
                    windowManager?.updateViewLayout(view, params)
                } catch (_: Exception) {
                }
            }
            try {
                windowManager?.removeViewImmediate(view)
            } catch (_: Exception) {
                try {
                    windowManager?.removeView(view)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun readNormalizedSystemBrightness(): Float {
        return try {
            val raw = Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                100
            )
            if (raw > 255) return WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            (raw.coerceAtLeast(5) / 255f)
        } catch (_: Exception) {
            0.4f
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun showOrUpdatePreFadeBanner(
        remainingSeconds: Int,
        snoozeMinutes: Int,
        onUserStillWatching: () -> Unit
    ) {
        mainHandler.post {
            if (!canDrawOverlays() || windowManager == null) return@post

            val subtitleText = context.getString(R.string.fade_in_tap, remainingSeconds)
            val existingSubtitle = preFadeSubtitleView
            if (preFadeContainer != null && existingSubtitle != null) {
                existingSubtitle.text = subtitleText
                return@post
            }

            val dp = context.resources.displayMetrics.density
            fun Int.dpPx(): Int = (this * dp).toInt()

            val background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 24f * dp
                setColor(Color.parseColor("#EE0E1424"))
                setStroke((1f * dp).toInt().coerceAtLeast(1), Color.parseColor("#668EA8FF"))
            }

            val container = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                this.background = background
                setPadding(18.dpPx(), 12.dpPx(), 14.dpPx(), 12.dpPx())
                elevation = 8f * dp
            }

            val textColumn = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply {
                    marginEnd = 12.dpPx()
                }
            }

            val titleView = TextView(context).apply {
                text = context.getString(R.string.still_watching)
                setTextColor(Color.parseColor("#F1F5FF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(Typeface.DEFAULT_BOLD)
            }

            val subtitleView = TextView(context).apply {
                text = subtitleText
                setTextColor(Color.parseColor("#A7B5D9"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            }

            val actionBadgeBackground = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 16f * dp
                setColor(Color.parseColor("#2A3B66"))
            }

            val actionButton = TextView(context).apply {
                text = context.getString(R.string.snooze_for, snoozeMinutes)
                setTextColor(Color.parseColor("#B6C8FF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(Typeface.DEFAULT_BOLD)
                this.background = actionBadgeBackground
                setPadding(12.dpPx(), 8.dpPx(), 12.dpPx(), 8.dpPx())
            }

            textColumn.addView(titleView)
            textColumn.addView(subtitleView)
            container.addView(textColumn)
            container.addView(actionButton)

            container.setOnClickListener {
                onUserStillWatching()
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = 36.dpPx()
                horizontalMargin = 0.04f
            }

            try {
                windowManager.addView(container, params)
                preFadeContainer = container
                preFadeSubtitleView = subtitleView
            } catch (_: Exception) {
                preFadeContainer = null
                preFadeSubtitleView = null
            }
        }
    }

    fun removePreFadeBanner() {
        mainHandler.post {
            val view = preFadeContainer ?: return@post
            preFadeContainer = null
            preFadeSubtitleView = null
            try {
                windowManager?.removeViewImmediate(view)
            } catch (_: Exception) {
                try {
                    windowManager?.removeView(view)
                } catch (_: Exception) {
                }
            }
        }
    }

    private var sentinelView: View? = null

    /**
     * Finestra di 1 pixel che riceve ACTION_OUTSIDE a ogni tocco fatto altrove:
     * rileva i tocchi semplici senza leggere nulla e senza l'accessibilità.
     */
    @SuppressLint("ClickableViewAccessibility")
    fun ensureTouchSentinel(onTouch: () -> Unit) {
        mainHandler.post {
            if (sentinelView != null || !canDrawOverlays() || windowManager == null) return@post
            val view = View(context)
            view.setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_OUTSIDE) onTouch()
                false
            }
            val params = WindowManager.LayoutParams(
                1,
                1,
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.START }
            try {
                windowManager.addView(view, params)
                sentinelView = view
            } catch (_: Exception) {
            }
        }
    }

    fun removeTouchSentinel() {
        mainHandler.post {
            val view = sentinelView ?: return@post
            sentinelView = null
            try {
                windowManager?.removeViewImmediate(view)
            } catch (_: Exception) {
            }
        }
    }

    fun removeAllOverlays() {
        removePreFadeBanner()
        removeDimmerOverlay()
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }
}
