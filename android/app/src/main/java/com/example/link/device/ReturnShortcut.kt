package com.example.link.device

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageButton
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.link.MainActivity
import com.example.link.R
import kotlin.math.roundToInt

/** An opt-in way back after a service is launched from Guardian. All calls run on the UI thread. */
class ReturnShortcut(private val context: Context) {
    private val preferences = context.getSharedPreferences("return_shortcut", Context.MODE_PRIVATE)
    private val windows = context.getSystemService(WindowManager::class.java)
    private val notifications = NotificationManagerCompat.from(context)
    private var bubble: ImageButton? = null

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
        val params = WindowManager.LayoutParams(
            dp(58), dp(58), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = dp(8)
            title = context.getString(R.string.guardian_return_title)
        }
        runCatching { windowManager.addView(button, params) }
            .onSuccess { bubble = button }
    }

    private fun removeBubble() {
        bubble?.let { button -> runCatching { windows?.removeViewImmediate(button) } }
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
