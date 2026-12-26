package com.doan.studyhub.user.ui.notification

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.model.AppNotification
import com.doan.studyhub.core.data.model.NotificationSignal
import com.doan.studyhub.core.data.repository.NotificationRepository
import com.doan.studyhub.user.MainActivity
import com.doan.studyhub.user.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shows friend requests, reactions, comments and new posts as system notifications while the app
 * is in the background. Like MessageNotifier it needs the app process to be alive; it is not a
 * server push (FCM) and cannot wake a killed process.
 */
internal object ActivityNotifier {
    private const val CHANNEL_ID = "activity"
    private const val NOTIFICATION_ID = 0x5148 // Rows differ by tag (their inbox id).

    private val attached = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val repository by lazy { NotificationRepository() }
    private val tracker = NewNotificationTracker()

    fun attach(context: Context) {
        if (!attached.compareAndSet(false, true)) return
        val app = context.applicationContext
        SystemNotifications.ensureChannel(app, CHANNEL_ID, R.string.activity_notification_channel, R.string.activity_notification_channel_desc)
        scope.launch {
            NotificationSignals.shared
                .filter { it != NotificationSignal.Disconnected }
                .conflate() // Each signal only means "re-read", so a burst needs one read.
                .collect { runCatching { announceNew(app) }.onFailure { if (it is CancellationException) throw it } }
        }
    }

    /** The notification center shows every row, so the shade copies are redundant once it opens. */
    fun clearAll(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.activeNotifications.filter { it.id == NOTIFICATION_ID }.forEach { manager.cancel(it.tag, it.id) }
    }

    private suspend fun announceNew(app: Context) {
        val owner = repository.currentUserId() ?: return
        val page = (repository.list() as? ApiResponse.Success)?.data ?: return
        // Rows seen while the app is on screen count as announced: the bell already shows them.
        val fresh = tracker.accept(owner, page)
        if (SystemNotifications.isAppOnScreen() || !SystemNotifications.canPost(app)) return
        fresh.asReversed().forEach { announce(app, it) }
    }

    private fun announce(app: Context, item: AppNotification) {
        val text = notificationText(app, item)
        val open = NotificationDeepLink.write(
            Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            item.id
        )
        val pending = PendingIntent.getActivity(
            app, item.id.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notifications)
            .setContentTitle(app.getString(R.string.notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        SystemNotifications.post(app, NOTIFICATION_ID, notification, tag = item.id)
    }
}
