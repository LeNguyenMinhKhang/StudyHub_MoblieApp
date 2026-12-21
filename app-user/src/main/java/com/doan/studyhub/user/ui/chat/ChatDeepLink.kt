package com.doan.studyhub.user.ui.chat

import android.content.Intent
import androidx.fragment.app.Fragment
import com.doan.studyhub.user.ui.group.GroupChatFragment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A chat screen requested from outside the app (a message notification tap). */
data class ChatTarget(
    val conversationId: String,
    val groupId: String?,
    val title: String,
    val peerUserId: String?,
    val avatarUrl: String?
) {
    fun toFragment(): Fragment =
        if (groupId != null) GroupChatFragment.newInstance(groupId, title)
        else DirectChatFragment.newInstance(conversationId, peerUserId, title, avatarUrl)

    fun writeTo(intent: Intent): Intent = intent
        .putExtra(EXTRA_CONVERSATION_ID, conversationId)
        .putExtra(EXTRA_GROUP_ID, groupId)
        .putExtra(EXTRA_TITLE, title)
        .putExtra(EXTRA_PEER_ID, peerUserId)
        .putExtra(EXTRA_AVATAR, avatarUrl)

    companion object {
        private const val EXTRA_CONVERSATION_ID = "chat_target_conversation_id"
        private const val EXTRA_GROUP_ID = "chat_target_group_id"
        private const val EXTRA_TITLE = "chat_target_title"
        private const val EXTRA_PEER_ID = "chat_target_peer_id"
        private const val EXTRA_AVATAR = "chat_target_avatar"

        fun from(intent: Intent?): ChatTarget? {
            val id = intent?.getStringExtra(EXTRA_CONVERSATION_ID) ?: return null
            return ChatTarget(
                conversationId = id,
                groupId = intent.getStringExtra(EXTRA_GROUP_ID),
                title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                peerUserId = intent.getStringExtra(EXTRA_PEER_ID),
                avatarUrl = intent.getStringExtra(EXTRA_AVATAR)
            )
        }
    }
}

/**
 * Hand-off between MainActivity (receives the tap) and Home (can open the screen once the user is
 * signed in and Home is showing). Consumed exactly once.
 */
object ChatDeepLink {
    private val _pending = MutableStateFlow<ChatTarget?>(null)
    val pending: StateFlow<ChatTarget?> = _pending

    fun post(target: ChatTarget) { _pending.value = target }

    fun consume(target: ChatTarget) { _pending.compareAndSet(target, null) }
}
