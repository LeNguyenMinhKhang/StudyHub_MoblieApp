package com.doan.studyhub.core.data.remote

import com.doan.studyhub.core.data.SupabaseClient
import com.doan.studyhub.core.data.model.ChatMessage
import com.doan.studyhub.core.data.model.ConversationSummary
import com.doan.studyhub.core.data.model.DirectChatDetails
import com.doan.studyhub.core.data.model.DirectChatRecipient
import com.doan.studyhub.core.data.model.GroupConversation
import com.doan.studyhub.core.data.model.MessageSender
import com.doan.studyhub.core.data.model.PeerPresence
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.FilterOperation
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

open class ChatRemoteDataSource(
    private val clientProvider: () -> SupabaseClient = { SupabaseClient }
) {
    private val postgrest get() = clientProvider().client.postgrest
    private val storage get() = clientProvider().client.storage
    private val realtime get() = clientProvider().client.realtime

    open suspend fun listMyConversations(): List<ConversationSummary> {
        return postgrest.rpc("list_my_conversations").decodeList<ConversationSummary>()
    }

    open suspend fun getOrCreateDirectConversation(targetUserId: String): DirectChatRecipient? {
        return postgrest.rpc(
            "get_or_create_direct_conversation",
            buildJsonObject { put("p_target_id", targetUserId) }
        ).decodeAs<DirectChatRecipient>()
    }

    open suspend fun getOrCreateStudyGroupConversation(groupId: String): GroupConversation {
        return postgrest.rpc(
            "get_or_create_study_group_conversation",
            buildJsonObject { put("p_group_id", groupId) }
        ).decodeAs<GroupConversation>()
    }

    open suspend fun getSenderProfiles(userIds: List<String>): List<MessageSender> {
        return postgrest.from("profiles").select(Columns.list("id", "display_name", "avatar_url")) {
            filter { isIn("id", userIds) }
        }.decodeList<MessageSender>()
    }

    open suspend fun getMessages(conversationId: String): List<ChatMessage> {
        return postgrest.from("messages").select {
            filter {
                eq("conversation_id", conversationId)
            }
            order("created_at", Order.ASCENDING)
        }.decodeList<ChatMessage>()
    }

    open suspend fun sendMessage(conversationId: String, content: String?, type: String, fileUrl: String?): ChatMessage {
        return postgrest.rpc(
            "send_chat_message",
            buildJsonObject {
                put("p_conversation_id", conversationId)
                content?.let { put("p_content", it) }
                put("p_type", type)
                fileUrl?.let { put("p_file_url", it) }
            }
        ).decodeAs<ChatMessage>()
    }

    open suspend fun uploadChatImage(conversationId: String, fileName: String, bytes: ByteArray): String {
        val path = "$conversationId/${System.currentTimeMillis()}_$fileName"
        storage.from("chat").upload(path = path, data = bytes) {
            upsert = false
            contentType = io.ktor.http.ContentType.Image.JPEG
        }
        return storage.from("chat").publicUrl(path)
    }

    open suspend fun uploadChatDocument(conversationId: String, fileName: String, bytes: ByteArray, mimeType: String? = null): String {
        val sanitizedName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val path = "$conversationId/docs/${System.currentTimeMillis()}_$sanitizedName"
        storage.from("chat").upload(path = path, data = bytes) {
            upsert = false
            mimeType?.let {
                contentType = io.ktor.http.ContentType.parse(it)
            }
        }
        return storage.from("chat").publicUrl(path)
    }

    open suspend fun markConversationRead(conversationId: String) {
        postgrest.rpc(
            "mark_conversation_read",
            buildJsonObject { put("p_conversation_id", conversationId) }
        )
    }

    open suspend fun getDirectChatDetails(conversationId: String): DirectChatDetails {
        return postgrest.rpc(
            "get_direct_chat_details",
            buildJsonObject { put("p_conversation_id", conversationId) }
        ).decodeAs<DirectChatDetails>()
    }

    open suspend fun editMessage(messageId: String, content: String): ChatMessage {
        return postgrest.rpc(
            "edit_direct_message",
            buildJsonObject {
                put("p_message_id", messageId)
                put("p_content", content)
            }
        ).decodeAs<ChatMessage>()
    }

    open suspend fun recallMessage(messageId: String): ChatMessage {
        return postgrest.rpc(
            "recall_direct_message",
            buildJsonObject { put("p_message_id", messageId) }
        ).decodeAs<ChatMessage>()
    }

    open suspend fun deleteMessagesForMe(messageIds: List<String>): Int {
        return postgrest.rpc(
            "delete_messages_for_me",
            buildJsonObject {
                putJsonArray("p_message_ids") { messageIds.forEach { add(JsonPrimitive(it)) } }
            }
        ).decodeAs<Int>()
    }

    open suspend fun clearDirectHistory(conversationId: String, hideConversation: Boolean = false): Int {
        return postgrest.rpc(
            "clear_direct_conversation_history",
            buildJsonObject {
                put("p_conversation_id", conversationId)
                put("p_hide_conversation", hideConversation)
            }
        ).decodeAs<Int>()
    }

    open suspend fun pinDirectMessage(conversationId: String, messageId: String?): ChatMessage? {
        val result = postgrest.rpc(
            "pin_direct_message",
            buildJsonObject {
                put("p_conversation_id", conversationId)
                if (messageId != null) put("p_message_id", messageId) else put("p_message_id", JsonNull)
            }
        )
        return if (messageId == null) null else result.decodeAs<ChatMessage>()
    }

    open suspend fun searchMessages(conversationId: String, query: String): List<ChatMessage> {
        return postgrest.rpc(
            "search_conversation_messages",
            buildJsonObject {
                put("p_conversation_id", conversationId)
                put("p_query", query)
            }
        ).decodeList<ChatMessage>()
    }

    open suspend fun updateMyPresence(isOnline: Boolean) {
        postgrest.rpc(
            "update_my_presence",
            buildJsonObject { put("p_is_online", isOnline) }
        )
    }

    open fun observeMessages(conversationId: String): Flow<ChatMessage> = flow {
        val channel = realtime.channel("chat:$conversationId")
        val changeFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "messages"
            filter(FilterOperation("conversation_id", FilterOperator.EQ, conversationId))
        }
        channel.subscribe()
        try {
            changeFlow.collect { action ->
                val message = when (action) {
                    is PostgresAction.Insert -> action.decodeRecord<ChatMessage>()
                    is PostgresAction.Update -> action.decodeRecord<ChatMessage>()
                    else -> null
                }
                if (message != null && message.conversationId == conversationId) {
                    emit(message)
                }
            }
        } finally {
            withContext(NonCancellable) { runCatching { realtime.removeChannel(channel) } }
        }
    }

    /**
     * Every message inserted into a conversation the signed-in user can read. Realtime applies the
     * table's RLS, so no client-side filter is needed; callers still skip their own messages.
     */
    open fun observeIncomingMessages(): Flow<ChatMessage> = flow {
        val channel = realtime.channel("incoming_messages:${System.nanoTime()}")
        val changeFlow = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
            table = "messages"
        }
        channel.subscribe()
        try {
            changeFlow.collect { emit(it.decodeRecord<ChatMessage>()) }
        } finally {
            withContext(NonCancellable) { runCatching { realtime.removeChannel(channel) } }
        }
    }

    open fun observePeerPresence(peerUserId: String): Flow<PeerPresence> = channelFlow {
        val channel = realtime.channel("presence:$peerUserId:${System.nanoTime()}")
        try {
            val changeFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "profiles"
                filter(FilterOperation("id", FilterOperator.EQ, peerUserId))
            }
            launch(start = CoroutineStart.UNDISPATCHED) {
                changeFlow.collect { action ->
                    if (action is PostgresAction.Update) {
                        val peer = action.decodeRecord<PeerPresence>()
                        if (peer.id == peerUserId) send(peer)
                    }
                }
            }
            yield()
            channel.subscribe(blockUntilSubscribed = false)
            awaitCancellation()
        } finally {
            withContext(NonCancellable) { runCatching { realtime.removeChannel(channel) } }
        }
    }

    open fun observeConversationChanges(conversationId: String): Flow<Unit> = channelFlow {
        val channel = realtime.channel("conv_meta:$conversationId:${System.nanoTime()}")
        try {
            val changeFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "conversations"
                filter(FilterOperation("id", FilterOperator.EQ, conversationId))
            }
            launch(start = CoroutineStart.UNDISPATCHED) {
                changeFlow.collect { action ->
                    if (action is PostgresAction.Update) send(Unit)
                }
            }
            yield()
            channel.subscribe(blockUntilSubscribed = false)
            awaitCancellation()
        } finally {
            withContext(NonCancellable) { runCatching { realtime.removeChannel(channel) } }
        }
    }
}
