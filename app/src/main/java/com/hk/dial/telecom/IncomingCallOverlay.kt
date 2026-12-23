package com.hk.dial.telecom

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.hk.dial.MainActivity
import com.hk.dial.R
import kotlin.math.roundToInt

object IncomingCallOverlay {
    private var windowManager: WindowManager? = null
    private var rootView: FrameLayout? = null
    private var contentView: View? = null

    fun canShow(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun show(context: Context, number: String, name: String?) {
        if (!canShow(context)) return
        val app = context.applicationContext
        dismissImmediate()
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = app.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).roundToInt()
        fun dpF(v: Float): Float = v * density

        val root = FrameLayout(app).apply {
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(160))
            clipChildren = false
            clipToPadding = false
            // keep window tall enough so animation isn't clipped
            setPadding(dp(16), dp(0), dp(16), dp(40))
        }

        val pill = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(84))
            minimumHeight = dp(84)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#F2141416"), Color.parseColor("#F22A2A30"))
            ).apply {
                cornerRadius = dpF(32f)
                setStroke(dp(1).coerceAtLeast(1), Color.parseColor("#26FFFFFF"))
            }
            elevation = dpF(10f)
            isClickable = true
            isFocusable = false
        }

        val avatar = TextView(app).apply {
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
            gravity = Gravity.CENTER
            text = initials(name ?: number)
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#4A4A50"))
            }
        }

        val textCol = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10)
                marginEnd = dp(14)
            }
        }
        val nameView = TextView(app).apply {
            text = name?.takeIf { it.isNotBlank() } ?: number.ifBlank { "Unknown" }
            setTextColor(Color.WHITE)
            textSize = 22f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val subView = TextView(app).apply {
            text = if (name.isNullOrBlank()) "Incoming call" else number
            setTextColor(Color.parseColor("#9A9A9E"))
            textSize = 15f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        textCol.addView(nameView)
        textCol.addView(subView)

        fun actionButton(bg: Int, iconRes: Int, desc: String, onClick: () -> Unit): FrameLayout {
            val touch = FrameLayout(app).apply {
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
                isClickable = true
                isFocusable = true
                contentDescription = desc
            }
            val circle = FrameLayout(app).apply {
                layoutParams = FrameLayout.LayoutParams(dp(42), dp(42), Gravity.CENTER)
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(bg) }
            }
            val icon = ImageView(app).apply {
                layoutParams = FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER)
                setImageResource(iconRes)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            circle.addView(icon)
            touch.addView(circle)
            touch.setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> animateScale(v, 0.92f)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> animateScale(v, 1f)
                }
                false
            }
            touch.setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            }
            return touch
        }

        val decline = actionButton(Color.parseColor("#C94A3F"), R.drawable.ic_call_decline, "Decline") {
            val call = CallRegistry.calls.firstOrNull { it.incoming && it.state == android.telecom.Call.STATE_RINGING }?.call
            // Keep the banner if the decline did not go through, so it can be retried.
            if (call == null || CallRegistry.decline(call)) {
                CallNotifications.cancelIncomingNotification(app)
                dismiss(app)
            }
        }
        val answer = actionButton(Color.parseColor("#5FCB48"), R.drawable.ic_call_answer, "Answer") {
            val call = CallRegistry.calls.firstOrNull { it.incoming && it.state == android.telecom.Call.STATE_RINGING }?.call
            // Only leave the ringing UI once Telecom accepted the answer.
            if (call != null && CallRegistry.answer(call)) {
                runCatching {
                    app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                }.onFailure { Log.e("DialCalls", "Could not open the in-call UI", it) }
                CallNotifications.cancelIncomingNotification(app)
                dismiss(app)
            }
        }
        val spacer = View(app).apply { layoutParams = LinearLayout.LayoutParams(dp(14), 1) }

        pill.addView(avatar)
        pill.addView(textCol)
        pill.addView(decline)
        pill.addView(spacer)
        pill.addView(answer)
        root.addView(pill)

        pill.setOnClickListener {
            try {
                app.startActivity(
                    Intent(app, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                )
            } catch (t: Throwable) {
                Log.e("DialCalls", "Could not open Dial from the incoming-call banner", t)
            }
            dismiss(app)
        }

        // Swipe up to collapse the banner. Taps still fall through to the click listener
        // because the listener only consumes the gesture once it becomes a drag.
        var downY = 0f
        var dragging = false
        pill.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = event.rawY
                    dragging = false
                    view.animate().cancel()
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = event.rawY - downY
                    if (!dragging && dy < -dpF(12f)) dragging = true
                    if (dragging) {
                        val offset = dy.coerceIn(-dpF(170f), 0f)
                        view.translationY = offset
                        view.alpha = (1f + offset / dpF(240f)).coerceIn(0.2f, 1f)
                        true
                    } else {
                        false
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!dragging) {
                        false
                    } else {
                        dragging = false
                        if (view.translationY < -dpF(56f)) {
                            dismiss(app)
                        } else {
                            view.animate().translationY(0f).alpha(1f).setDuration(150).start()
                        }
                        true
                    }
                }
                else -> false
            }
        }

        val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(56)
            title = "Dial incoming call"
            windowAnimations = 0
        }

        try {
            wm.addView(root, params)
            windowManager = wm
            rootView = root
            contentView = pill

            // Enter: slide down from above with fade, spring-ish bounce.
            pill.translationY = -dpF(140f)
            pill.alpha = 0f
            val ty = ObjectAnimator.ofFloat(pill, View.TRANSLATION_Y, -dpF(140f), 0f).apply {
                duration = 350
                interpolator = OvershootInterpolator(0.9f)
            }
            val a = ObjectAnimator.ofFloat(pill, View.ALPHA, 0f, 1f).apply { duration = 220 }
            AnimatorSet().apply {
                playTogether(ty, a)
                start()
            }
        } catch (t: Throwable) {
            Log.e("DialCalls", "Could not show the incoming-call banner", t)
            windowManager = null
            rootView = null
            contentView = null
        }
    }

    fun dismiss(context: Context) {
        val root = rootView
        val content = contentView
        val wm = windowManager ?: (context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
        if (root == null || content == null || wm == null) {
            dismissImmediate()
            return
        }
        // Prevent duplicate dismiss/remove.
        rootView = null
        contentView = null
        windowManager = null

        // If already animating/detached, just remove safely.
        if (!root.isAttachedToWindow) {
            runCatching { wm.removeViewImmediate(root) }
            return
        }

        val animator = AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(content, View.TRANSLATION_Y, content.translationY, -content.height.toFloat() - 40f),
                ObjectAnimator.ofFloat(content, View.ALPHA, content.alpha, 0f),
            )
            duration = 200
            interpolator = DecelerateInterpolator()
            addListener(object : AnimatorListenerAdapter() {
                // The view being dismissed is captured above; a new banner shown while
                // this animation runs has its own view, so removing this one is always safe.
                override fun onAnimationEnd(animation: Animator) {
                    runCatching { if (root.isAttachedToWindow) wm.removeViewImmediate(root) }
                }
                override fun onAnimationCancel(animation: Animator) {
                    runCatching { if (root.isAttachedToWindow) wm.removeViewImmediate(root) }
                }
            })
        }
        // Handle hang-up mid enter animation: cancel and run exit.
        content.animate().cancel()
        animator.start()
    }

    private fun dismissImmediate() {
        val root = rootView
        val wm = windowManager
        if (root != null && wm != null) {
            runCatching { if (root.isAttachedToWindow) wm.removeViewImmediate(root) else wm.removeView(root) }
        }
        rootView = null
        contentView = null
        windowManager = null
    }

    private fun animateScale(view: View, scale: Float) {
        view.animate().cancel()
        view.animate().scaleX(scale).scaleY(scale).setDuration(90).start()
    }

    private fun initials(source: String): String {
        val parts = source.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (parts.isEmpty()) return "?"
        if (parts.size == 1) return parts[0].take(1).uppercase()
        return (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}
