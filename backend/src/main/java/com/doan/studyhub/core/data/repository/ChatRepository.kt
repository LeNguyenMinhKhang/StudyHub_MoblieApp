package com.doan.studyhub.core.data.repository

import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.common.DomainException
import com.doan.studyhub.common.ErrorType
import com.doan.studyhub.common.Operation
import com.doan.studyhub.common.SafeApiCall
import com.doan.studyhub.core.data.SupabaseClient
import com.doan.studyhub.core.data.model.ChatMessage
import com.doan.studyhub.core.data.model.ConversationSummary
import com.doan.studyhub.core.data.model.DirectChatDetails
import com.doan.studyhub.core.data.model.DirectChatRecipient
import com.doan.studyhub.core.data.model.GroupConversation
import com.doan.studyhub.core.data.model.MessageSender
import com.doan.studyhub.core.data.model.PeerPresence
import com.doan.studyhub.core.data.remote.ChatRemoteDataSource
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

open class ChatRepository(
    private val remoteDataSource: ChatRemoteDataSource = ChatRemoteDataSource(),
    private val api: SafeApiCall = SafeApiCall()
) {
    open fun getCurrentUserId(): String? {
        return SupabaseClient.client.auth.currentUserOrNull()?.id
    }

    /** Emits true while a user session is active; used to start/stop app-wide message listening. */
    open fun observeSignedIn(): Flow<Boolean> =
        SupabaseClient.client.auth.sessionStatus
            .map { it is SessionStatus.Authenticated }
            .distinctUntilChanged()

    /** Messages arriving in the user's conversations, including their own (callers filter). */
    open fun observeIncomingMessages(): Flow<ChatMessage> = remoteDataSource.observeIncomingMessages()

    open suspend fun getConversations(): ApiResponse<List<ConversationSummary>> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_LIST) {
            remoteDataSource.listMyConversations()
        }
    }

    open suspend fun getOrCreateDirectChat(targetUserId: String): ApiResponse<DirectChatRecipient> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_CREATE) {
            remoteDataSource.getOrCreateDirectConversation(targetUserId)
                ?: throw DomainException(ErrorType.PROFILE_NOT_FOUND)
        }
    }

    open suspend fun getOrCreateStudyGroupConversation(groupId: String): ApiResponse<GroupConversation> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_CREATE) {
            getCurrentUserId() ?: throw DomainException(ErrorType.UNAUTHENTICATED)
            remoteDataSource.getOrCreateStudyGroupConversation(groupId)
        }
    }

    /** Resolves display names/avatars in batches of [SENDER_BATCH]; ids are de-duplicated. */
    open suspend fun getSenderProfiles(userIds: Collection<String>): ApiResponse<Map<String, MessageSender>> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_MESSAGES) {
            userIds.filter { it.isNotBlank() }.distinct().chunked(SENDER_BATCH)
                .flatMap { remoteDataSource.getSenderProfiles(it) }
                .associateBy { it.id }
        }
    }

    open suspend fun getMessages(conversationId: String): ApiResponse<List<ChatMessage>> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_MESSAGES) {
            remoteDataSource.getMessages(conversationId)
        }
    }

    open suspend fun sendTextMessage(conversationId: String, content: String): ApiResponse<ChatMessage> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_SEND) {
            getCurrentUserId() ?: throw DomainException(ErrorType.UNAUTHENTICATED)
            remoteDataSource.sendMessage(
                conversationId = conversationId,
                content = content.trim(),
                type = "text",
                fileUrl = null
            )
        }
    }

    open suspend fun sendImageMessage(conversationId: String, fileName: String, bytes: ByteArray): ApiResponse<ChatMessage> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_UPLOAD) {
            getCurrentUserId() ?: throw DomainException(ErrorType.UNAUTHENTICATED)
            val publicUrl = remoteDataSource.uploadChatImage(conversationId, fileName, bytes)
            remoteDataSource.sendMessage(
                conversationId = conversationId,
                content = null,
                type = "image",
                fileUrl = publicUrl
            )
        }
    }

    open suspend fun sendDocumentMessage(
        conversationId: String,
        fileName: String,
        bytes: ByteArray,
        fileMetadata: String,
        mimeType: String? = null
    ): ApiResponse<ChatMessage> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_UPLOAD) {
            getCurrentUserId() ?: throw DomainException(ErrorType.UNAUTHENTICATED)
            val publicUrl = remoteDataSource.uploadChatDocument(conversationId, fileName, bytes, mimeType)
            remoteDataSource.sendMessage(
                conversationId = conversationId,
                content = fileMetadata,
                type = "document",
                fileUrl = publicUrl
            )
        }
    }

    open suspend fun markRead(conversationId: String): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_MARK_READ) {
            remoteDataSource.markConversationRead(conversationId)
        }
    }

    open suspend fun sendLinkMessage(
        conversationId: String,
        url: String,
        title: String?
    ): ApiResponse<ChatMessage> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_SEND) {
            getCurrentUserId() ?: throw DomainException(ErrorType.UNAUTHENTICATED)
            remoteDataSource.sendMessage(
                conversationId = conversationId,
                content = title?.trim()?.takeIf { it.isNotBlank() },
                type = "link",
                fileUrl = url.trim()
            )
        }
    }

    open suspend fun getDirectChatDetails(conversationId: String): ApiResponse<DirectChatDetails> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_MESSAGES) {
            remoteDataSource.getDirectChatDetails(conversationId)
        }
    }

    open suspend fun editMessage(messageId: String, content: String): ApiResponse<ChatMessage> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_MANAGE) {
            getCurrentUserId() ?: throw DomainException(ErrorType.UNAUTHENTICATED)
            remoteDataSource.editMessage(messageId, content.trim())
        }
    }

    open suspend fun recallMessage(messageId: String): ApiResponse<ChatMessage> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_MANAGE) {
            getCurrentUserId() ?: throw DomainException(ErrorType.UNAUTHENTICATED)
            remoteDataSource.recallMessage(messageId)
        }
    }

    open suspend fun deleteMessagesForMe(messageIds: List<String>): ApiResponse<Int> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_MANAGE) {
            getCurrentUserId() ?: throw DomainException(ErrorType.UNAUTHENTICATED)
            if (messageIds.isEmpty()) return@execute 0
            remoteDataSource.deleteMessagesForMe(messageIds)
        }
    }

    open suspend fun clearDirectHistory(
        conversationId: String,
        hideConversation: Boolean = false
    ): ApiResponse<Int> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_MANAGE) {
            getCurrentUserId() ?: throw DomainException(ErrorType.UNAUTHENTICATED)
            remoteDataSource.clearDirectHistory(conversationId, hideConversation)
        }
    }

    open suspend fun pinDirectMessage(conversationId: String, messageId: String?): ApiResponse<ChatMessage?> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_MANAGE) {
            getCurrentUserId() ?: throw DomainException(ErrorType.UNAUTHENTICATED)
            remoteDataSource.pinDirectMessage(conversationId, messageId)
        }
    }

    open suspend fun searchMessages(conversationId: String, query: String): ApiResponse<List<ChatMessage>> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_MESSAGES) {
            remoteDataSource.searchMessages(conversationId, query.trim())
        }
    }

    open suspend fun updateMyPresence(isOnline: Boolean): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.CHAT_PRESENCE) {
            if (getCurrentUserId() != null) {
                remoteDataSource.updateMyPresence(isOnline)
            }
        }
    }

    open fun observeMessages(conversationId: String): Flow<ChatMessage> {
        return remoteDataSource.observeMessages(conversationId)
    }

    open fun observePeerPresence(peerUserId: String): Flow<PeerPresence> {
        return remoteDataSource.observePeerPresence(peerUserId)
    }

    open fun observeConversationChanges(conversationId: String): Flow<Unit> {
        return remoteDataSource.observeConversationChanges(conversationId)
    }

    companion object {
        const val SENDER_BATCH = 100
    }
}

