package com.doan.studyhub.user.ui.chat

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.model.ChatMessage
import com.doan.studyhub.core.data.model.ConversationSummary
import com.doan.studyhub.core.data.repository.ChatRepository
import com.doan.studyhub.user.MainActivity
import com.doan.studyhub.user.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shows a system notification for a chat message that arrives while the app is in the background.
 * It listens through the same authorized realtime channel the chat screens use, so it works while
 * the app process is alive; it is not a server push (FCM) and cannot wake a killed process.
 */
object MessageNotifier {
    private const val CHANNEL_ID = "chat_messages"
    private const val SUMMARY_PREVIEW_MAX = 200

    private val attached = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val repository by lazy { ChatRepository() }
    private val conversations = HashMap<String, ConversationSummary>()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun attach(context: Context) {
        if (!attached.compareAndSet(false, true)) return
        val app = context.applicationContext
        ensureChannel(app)
        scope.launch {
            repository.observeSignedIn()
                .flatMapLatest { signedIn -> if (signedIn) repository.observeIncomingMessages() else emptyFlow() }
                .catch { /* Realtime is best-effort; the next sign-in/attach restarts it. */ }
                .collectLatest { message -> runCatching { handle(app, message) }.onFailure { if (it is CancellationException) throw it } }
        }
    }

    /** Cancels notifications of a conversation the user just opened. */
    fun clear(context: Context, conversationId: String) {
        NotificationManagerCompat.from(context).cancel(conversationId.hashCode())
    }

    private suspend fun handle(app: Context, message: ChatMessage) {
        if (message.isRecalled) return
        val me = repository.getCurrentUserId() ?: return
        if (message.senderId == me) return
        // The app is on screen: the open chat or the conversation list already shows it.
        if (ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        if (!canPost(app)) return

        val summary = conversation(message.conversationId) ?: return
        val isGroup = summary.studyGroupId != null
        val preview = messagePreviewSnippet(app, message).take(SUMMARY_PREVIEW_MAX)
        val text = if (isGroup) {
            val sender = (repository.getSenderProfiles(listOf(message.senderId)) as? ApiResponse.Success)
                ?.data?.get(message.senderId)?.displayName
            if (sender.isNullOrBlank()) preview else "$sender: $preview"
        } else preview

        val target = ChatTarget(
            conversationId = summary.conversationId,
            groupId = summary.studyGroupId,
            title = summary.title,
            peerUserId = summary.peerUserId,
            avatarUrl = summary.avatarUrl
        )
        val notificationId = summary.conversationId.hashCode()
        val open = target.writeTo(
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
        val pending = PendingIntent.getActivity(
            app, notificationId, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.logo3)
            .setContentTitle(summary.title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        post(app, notificationId, notification)
    }

    private suspend fun conversation(id: String): ConversationSummary? {
        synchronized(conversations) { conversations[id] }?.let { return it }
        val list = (repository.getConversations() as? ApiResponse.Success)?.data ?: return null
        synchronized(conversations) {
            conversations.clear()
            list.forEach { conversations[it.conversationId] = it }
            return conversations[id]
        }
    }

    private fun canPost(app: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // Checked by canPost() before building the notification.
    private fun post(app: Context, id: Int, notification: android.app.Notification) {
        NotificationManagerCompat.from(app).notify(id, notification)
    }

    private fun ensureChannel(app: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = app.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, app.getString(R.string.chat_notification_channel), NotificationManager.IMPORTANCE_HIGH)
                .apply { description = app.getString(R.string.chat_notification_channel_desc) }
        )
    }
}
