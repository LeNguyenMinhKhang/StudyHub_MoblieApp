package com.doan.studyhub.core.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DirectChatDetails(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("peer_user_id") val peerUserId: String,
    @SerialName("peer_display_name") val peerDisplayName: String = "",
    @SerialName("peer_avatar_url") val peerAvatarUrl: String? = null,
    @SerialName("peer_is_online") val peerIsOnline: Boolean = false,
    @SerialName("peer_last_seen_at") val peerLastSeenAt: String? = null,
    @SerialName("pinned_message") val pinnedMessage: ChatMessage? = null
)

@Serializable
data class PeerPresence(
    val id: String,
    @SerialName("is_online") val isOnline: Boolean = false,
    @SerialName("last_seen_at") val lastSeenAt: String? = null
)
