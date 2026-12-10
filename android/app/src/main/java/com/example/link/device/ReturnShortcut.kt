package com.example.link.device

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.ImageButton
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.ViewCompat
import com.example.link.MainActivity
import com.example.link.R
import kotlin.math.abs
import kotlin.math.roundToInt

/** An opt-in way back after a service is launched from Guardian. All calls run on the UI thread. */
class ReturnShortcut(private val context: Context) {
    private val preferences = context.getSharedPreferences("return_shortcut", Context.MODE_PRIVATE)
    private val windows = context.getSystemService(WindowManager::class.java)
    private val notifications = NotificationManagerCompat.from(context)
    private var bubble: ImageButton? = null
    private var hideOnPress: Runnable? = null

    var enabled: Boolean
        get() = preferences.getBoolean("enabled", false)
        set(value) {
            preferences.edit().putBoolean("enabled", value).apply()
            if (!value) clear()
        }

    val supportsBubble: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
    val canShowBubble: Boolean get() = supportsBubble && Settings.canDrawOverlays(context)
    val canNotify: Boolean
        get() = notifications.areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                notifications.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE)

    fun launchExternal(open: () -> Unit) {
        open()
        if (!enabled) return
        if (canShowBubble) showBubble()
        if (canNotify) showNotification()
    }

    fun clear() {
        removeBubble()
        notifications.cancel(NOTIFICATION_ID)
    }

    private fun backIntent() = Intent(context, MainActivity::class.java).addFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
    )

    @SuppressLint("RtlHardcoded") // Dragging uses physical screen coordinates.
    private fun showBubble() {
        val windowManager = windows ?: return
        if (bubble != null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val button = ImageButton(context).apply {
            contentDescription = context.getString(R.string.guardian_return_title)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(147, 67, 44))
                setStroke(dp(2), Color.WHITE)
            }
            setImageResource(R.drawable.ic_guardian_return)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            elevation = dp(4).toFloat()
            setOnClickListener {
                runCatching { context.startActivity(backIntent()) }
            }
            setOnLongClickListener {
                removeBubble()
                true
            }
        }
        val diameter = dp(54)
        val bounds = bubbleBounds(windowManager, diameter)
        val params = WindowManager.LayoutParams(
            diameter, diameter, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.LEFT or Gravity.TOP
            x = bounds.edgeX(preferences.getBoolean("bubble_right", true))
            y = bounds.restoreY(preferences.getFloat("bubble_height", .5f))
            title = context.getString(R.string.guardian_return_title)
        }
        runCatching { windowManager.addView(button, params) }
            .onSuccess {
                bubble = button
                enableDragging(button, windowManager, params)
            }
    }

    @SuppressLint("ClickableViewAccessibility") // A tap calls performClick and TalkBack has move actions.
    private fun enableDragging(button: ImageButton, manager: WindowManager, params: WindowManager.LayoutParams) {
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var rawX = 0f
        var rawY = 0f
        var startX = 0
        var startY = 0
        var dragging = false
        val longPress = Runnable { if (bubble == button) button.performLongClick() }
        hideOnPress = longPress

        fun move(x: Int, y: Int) {
            val bounds = bubbleBounds(manager, params.width)
            params.x = bounds.clampX(x)
            params.y = bounds.clampY(y)
            if (bubble == button) runCatching { manager.updateViewLayout(button, params) }
        }

        fun dock(rightSide: Boolean) {
            val bounds = bubbleBounds(manager, params.width)
            move(bounds.edgeX(rightSide), params.y)
            preferences.edit().putBoolean("bubble_right", rightSide)
                .putFloat("bubble_height", bounds.heightRatio(params.y)).apply()
        }

        ViewCompat.addAccessibilityAction(button, "Mover el escudo a la izquierda") { _, _ -> dock(false); true }
        ViewCompat.addAccessibilityAction(button, "Mover el escudo a la derecha") { _, _ -> dock(true); true }
        button.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    rawX = event.rawX
                    rawY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragging = false
                    button.isPressed = true
                    button.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - rawX
                    val dy = event.rawY - rawY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) {
                        dragging = true
                        button.isPressed = false
                        button.removeCallbacks(longPress)
                    }
                    if (dragging) move(startX + dx.roundToInt(), startY + dy.roundToInt())
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    button.removeCallbacks(longPress)
                    button.isPressed = false
                    if (bubble == button) {
                        if (dragging) dock(bubbleBounds(manager, params.width).isRightSide(params.x))
                        else if (event.actionMasked == MotionEvent.ACTION_UP) button.performClick()
                    }
                }
            }
            true
        }
    }

    @Suppress("DEPRECATION")
    private fun bubbleBounds(manager: WindowManager, diameter: Int): BubbleBounds {
        val pad = dp(8)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = manager.maximumWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
            )
            return BubbleBounds(metrics.bounds.width() - insets.left - insets.right,
                metrics.bounds.height() - insets.top - insets.bottom, diameter, pad)
        }
        val size = Point().also { manager.defaultDisplay.getSize(it) }
        return BubbleBounds(size.x, size.y, diameter, pad)
    }

    private fun removeBubble() {
        bubble?.let { button ->
            hideOnPress?.let(button::removeCallbacks)
            runCatching { windows?.removeViewImmediate(button) }
        }
        hideOnPress = null
        bubble = null
    }

    @SuppressLint("MissingPermission") // launchExternal checks whether notifications are enabled.
    private fun showNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notifications.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.guardian_return_title), NotificationManager.IMPORTANCE_LOW),
            )
        }
        val pending = PendingIntent.getActivity(context, 0, backIntent(), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_guardian_return)
            .setContentTitle(context.getString(R.string.guardian_return_title))
            .setContentText(context.getString(R.string.guardian_return_notification))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setSilent(true)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        runCatching { notifications.notify(NOTIFICATION_ID, notification) }
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).roundToInt()

    private companion object {
        const val CHANNEL = "guardian_return"
        const val NOTIFICATION_ID = 6001
    }
}
