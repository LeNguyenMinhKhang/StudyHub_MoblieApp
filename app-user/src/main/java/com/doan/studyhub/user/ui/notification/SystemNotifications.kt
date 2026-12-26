package com.doan.studyhub.user.ui.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner

/** Rules shared by everything that posts to the Android notification shade. */
internal object SystemNotifications {
    /** While a screen of the app is showing, its own badges and lists already tell the user. */
    fun isAppOnScreen(): Boolean =
        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // Callers check canPost() before building the notification.
    fun post(context: Context, id: Int, notification: Notification, tag: String? = null) {
        NotificationManagerCompat.from(context).notify(tag, id, notification)
    }

    fun ensureChannel(context: Context, id: String, @StringRes name: Int, @StringRes description: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(id) != null) return
        manager.createNotificationChannel(
            NotificationChannel(id, context.getString(name), NotificationManager.IMPORTANCE_HIGH)
                .apply { this.description = context.getString(description) }
        )
    }
}
