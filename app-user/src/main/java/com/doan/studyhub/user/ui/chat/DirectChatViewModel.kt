package com.doan.studyhub.user.ui.chat

import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.model.ChatMessage
import com.doan.studyhub.core.data.repository.ChatRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DirectAdvancedState(
    val peerUserId: String? = null,
    val peerDisplayName: String? = null,
    val peerAvatarUrl: String? = null,
    val peerIsOnline: Boolean = false,
    val peerLastSeenAt: String? = null,
    val presenceTick: Long = 0L,
    val pinnedMessage: ChatMessage? = null,
    val searchOpen: Boolean = false,
    val searchQuery: String = "",
    val searchMatchIds: List<String> = emptyList(),
    val activeMatchIndex: Int = -1,
    val highlightedMessageId: String? = null,
    val highlightRevision: Long = 0L,
    val selectionMode: Boolean = false,
    val selectedIds: Set<String> = emptySet(),
    val infoMessage: String? = null
)

/** One-to-one conversation with presence, links, search, pinning, and message management. */
class DirectChatViewModel @JvmOverloads constructor(
    repository: ChatRepository = ChatRepository(),
    private val externalScope: CoroutineScope? = null
) : ConversationChatViewModel(repository, externalScope, showsReadReceipts = true, tracksSenders = false) {

    private val directMutableState = MutableStateFlow(DirectAdvancedState())
    val directState: StateFlow<DirectAdvancedState> = directMutableState.asStateFlow()

    private var presenceJob: Job? = null
    private var conversationMetaJob: Job? = null
    private var presenceTickerJob: Job? = null
    private var observedPeerId: String? = null

    init {
        scope.launch {
            uiState.collect { base ->
                syncDerivedState(base.messages)
            }
        }
    }

    fun initChat(conversationId: String?, targetUserId: String?) {
        if (!targetUserId.isNullOrBlank()) {
            directMutableState.update { it.copy(peerUserId = targetUserId) }
        }
        scope.launch {
            mutableState.update { it.copy(isLoading = true, errorMessage = null) }

            val resolvedConvId = if (!conversationId.isNullOrBlank()) {
                conversationId
            } else if (!targetUserId.isNullOrBlank()) {
                when (val res = repository.getOrCreateDirectChat(targetUserId)) {
                    is ApiResponse.Success -> {
                        directMutableState.update {
                            it.copy(
                                peerUserId = res.data.targetUserId,
                                peerDisplayName = res.data.targetDisplayName,
                                peerAvatarUrl = res.data.targetAvatarUrl
                            )
                        }
                        res.data.conversationId
                    }
                    is ApiResponse.Failure -> {
                        mutableState.update { it.copy(isLoading = false, errorMessage = res.error.message) }
                        return@launch
                    }
                }
            } else {
                mutableState.update { it.copy(isLoading = false, errorMessage = "Thiếu thông tin cuộc trò chuyện") }
                return@launch
            }

            openConversation(resolvedConvId)
            launchDirectExtras(resolvedConvId)
        }
    }

    private fun launchDirectExtras(conversationId: String) {
        scope.launch { refreshDirectDetails(conversationId) }
        directMutableState.value.peerUserId?.let(::startObservingPresence)
        startObservingConversationChanges(conversationId)
        if (externalScope == null) {
            startPresenceTicker(conversationId)
        }
    }

    suspend fun refreshDirectDetails(conversationId: String? = mutableState.value.conversationId) {
        val convId = conversationId ?: return
        when (val res = repository.getDirectChatDetails(convId)) {
            is ApiResponse.Success -> {
                val details = res.data
                directMutableState.update { current ->
                    current.copy(
                        peerUserId = details.peerUserId,
                        peerDisplayName = details.peerDisplayName,
                        peerAvatarUrl = details.peerAvatarUrl,
                        peerIsOnline = details.peerIsOnline,
                        peerLastSeenAt = details.peerLastSeenAt,
                        pinnedMessage = details.pinnedMessage
                    )
                }
                startObservingPresence(details.peerUserId)
            }
            is ApiResponse.Failure -> Unit // Best-effort; keeps base chat working even if migration/network is offline.
        }
    }

    private fun startObservingPresence(peerUserId: String) {
        if (peerUserId.isBlank() || observedPeerId == peerUserId) return
        observedPeerId = peerUserId
        presenceJob?.cancel()
        presenceJob = scope.launch {
            repository.observePeerPresence(peerUserId)
                .catch { cause -> if (cause is CancellationException) throw cause }
                .collect { peer ->
                    directMutableState.update { current ->
                        current.copy(
                            peerIsOnline = peer.isOnline,
                            peerLastSeenAt = peer.lastSeenAt,
                            presenceTick = current.presenceTick + 1
                        )
                    }
                }
        }
    }

    private fun startObservingConversationChanges(conversationId: String) {
        conversationMetaJob?.cancel()
        conversationMetaJob = scope.launch {
            repository.observeConversationChanges(conversationId)
                .catch { cause -> if (cause is CancellationException) throw cause }
                .collect {
                    refreshDirectDetails(conversationId)
                }
        }
    }

    private fun startPresenceTicker(conversationId: String) {
        presenceTickerJob?.cancel()
        presenceTickerJob = scope.launch {
            while (isActive) {
                delay(PRESENCE_POLL_MS)
                refreshDirectDetails(conversationId)
                directMutableState.update { it.copy(presenceTick = it.presenceTick + 1) }
            }
        }
    }

    // -----------------------------------------------------------------
    // Message Management: Edit, Recall, Delete, Clear History, Pin
    // -----------------------------------------------------------------
    fun editMessage(message: ChatMessage, newContent: String) {
        val id = message.id ?: return
        val trimmed = newContent.trim()
        if (trimmed.isBlank()) {
            mutableState.update { it.copy(errorMessage = "Nội dung tin nhắn không được để trống") }
            return
        }
        scope.launch {
            when (val res = repository.editMessage(id, trimmed)) {
                is ApiResponse.Success -> {
                    val updatedMsg = res.data
                    replaceMessageInState(updatedMsg)
                    directMutableState.update { current ->
                        val updatedPin = if (current.pinnedMessage?.id == updatedMsg.id) updatedMsg else current.pinnedMessage
                        current.copy(pinnedMessage = updatedPin)
                    }
                }
                is ApiResponse.Failure -> {
                    mutableState.update { it.copy(errorMessage = res.error.message) }
                }
            }
        }
    }

    fun recallMessage(message: ChatMessage) {
        val id = message.id ?: return
        scope.launch {
            when (val res = repository.recallMessage(id)) {
                is ApiResponse.Success -> {
                    val updatedMsg = res.data
                    replaceMessageInState(updatedMsg)
                    directMutableState.update { current ->
                        val updatedPin = if (current.pinnedMessage?.id == id) null else current.pinnedMessage
                        current.copy(pinnedMessage = updatedPin)
                    }
                }
                is ApiResponse.Failure -> {
                    mutableState.update { it.copy(errorMessage = res.error.message) }
                }
            }
        }
    }

    fun deleteMessageForMe(message: ChatMessage) {
        val id = message.id ?: return
        deleteMessageIdsForMe(listOf(id))
    }

    fun deleteSelectedMessages() {
        val ids = directMutableState.value.selectedIds.toList()
        if (ids.isEmpty()) return
        deleteMessageIdsForMe(ids)
    }

    private fun deleteMessageIdsForMe(ids: List<String>) {
        scope.launch {
            when (val res = repository.deleteMessagesForMe(ids)) {
                is ApiResponse.Success -> {
                    val idSet = ids.toSet()
                    mutableState.update { state ->
                        val remaining = state.messages.filterNot { it.id in idSet }
                        state.copy(messages = computeEffectiveMessages(remaining, state.currentUserId))
                    }
                    directMutableState.update { current ->
                        val updatedPin = if (current.pinnedMessage?.id in idSet) null else current.pinnedMessage
                        current.copy(
                            pinnedMessage = updatedPin,
                            selectionMode = false,
                            selectedIds = emptySet(),
                            infoMessage = "Đã xóa ${ids.size} tin nhắn"
                        )
                    }
                }
                is ApiResponse.Failure -> {
                    mutableState.update { it.copy(errorMessage = res.error.message) }
                }
            }
        }
    }

    fun clearHistory(onCleared: () -> Unit = {}) {
        val convId = mutableState.value.conversationId ?: return
        scope.launch {
            when (val res = repository.clearDirectHistory(convId, hideConversation = false)) {
                is ApiResponse.Success -> {
                    mutableState.update { it.copy(messages = emptyList()) }
                    directMutableState.update { current ->
                        current.copy(
                            pinnedMessage = null,
                            searchOpen = false,
                            searchQuery = "",
                            searchMatchIds = emptyList(),
                            activeMatchIndex = -1,
                            highlightedMessageId = null,
                            selectionMode = false,
                            selectedIds = emptySet(),
                            infoMessage = "Đã xóa lịch sử trò chuyện"
                        )
                    }
                    onCleared()
                }
                is ApiResponse.Failure -> {
                    mutableState.update { it.copy(errorMessage = res.error.message) }
                }
            }
        }
    }

    fun togglePinMessage(message: ChatMessage) {
        val convId = mutableState.value.conversationId ?: return
        val id = message.id ?: return
        val currentlyPinned = directMutableState.value.pinnedMessage?.id == id
        val targetPinId = if (currentlyPinned) null else id
        scope.launch {
            when (val res = repository.pinDirectMessage(convId, targetPinId)) {
                is ApiResponse.Success -> {
                    directMutableState.update {
                        it.copy(
                            pinnedMessage = res.data,
                            infoMessage = if (res.data != null) "Đã ghim tin nhắn" else "Đã bỏ ghim tin nhắn"
                        )
                    }
                }
                is ApiResponse.Failure -> {
                    mutableState.update { it.copy(errorMessage = res.error.message) }
                }
            }
        }
    }

    fun unpinMessage() {
        val convId = mutableState.value.conversationId ?: return
        scope.launch {
            when (val res = repository.pinDirectMessage(convId, null)) {
                is ApiResponse.Success -> {
                    directMutableState.update { it.copy(pinnedMessage = null, infoMessage = "Đã bỏ ghim tin nhắn") }
                }
                is ApiResponse.Failure -> {
                    mutableState.update { it.copy(errorMessage = res.error.message) }
                }
            }
        }
    }

    // -----------------------------------------------------------------
    // Search & Jump to Message
    // -----------------------------------------------------------------
    fun openSearch() {
        directMutableState.update { it.copy(searchOpen = true, selectionMode = false, selectedIds = emptySet()) }
    }

    fun closeSearch() {
        directMutableState.update {
            it.copy(
                searchOpen = false,
                searchQuery = "",
                searchMatchIds = emptyList(),
                activeMatchIndex = -1,
                highlightedMessageId = null
            )
        }
    }

    fun setSearchQuery(query: String) {
        val matches = findMatchingIds(mutableState.value.messages, query)
        val activeIndex = if (matches.isNotEmpty()) matches.lastIndex else -1
        directMutableState.update { current ->
            current.copy(
                searchQuery = query,
                searchMatchIds = matches,
                activeMatchIndex = activeIndex,
                highlightedMessageId = matches.getOrNull(activeIndex),
                highlightRevision = current.highlightRevision + 1
            )
        }
    }

    fun prevSearchMatch() {
        val matches = directMutableState.value.searchMatchIds
        if (matches.isEmpty()) return
        val currentIdx = directMutableState.value.activeMatchIndex
        val nextIdx = if (currentIdx <= 0) matches.lastIndex else currentIdx - 1
        directMutableState.update {
            it.copy(
                activeMatchIndex = nextIdx,
                highlightedMessageId = matches[nextIdx],
                highlightRevision = it.highlightRevision + 1
            )
        }
    }

    fun nextSearchMatch() {
        val matches = directMutableState.value.searchMatchIds
        if (matches.isEmpty()) return
        val currentIdx = directMutableState.value.activeMatchIndex
        val nextIdx = if (currentIdx >= matches.lastIndex || currentIdx < 0) 0 else currentIdx + 1
        directMutableState.update {
            it.copy(
                activeMatchIndex = nextIdx,
                highlightedMessageId = matches[nextIdx],
                highlightRevision = it.highlightRevision + 1
            )
        }
    }

    fun jumpToMessage(messageId: String) {
        directMutableState.update {
            it.copy(
                highlightedMessageId = messageId,
                highlightRevision = it.highlightRevision + 1
            )
        }
    }

    // -----------------------------------------------------------------
    // Multi-Select Mode
    // -----------------------------------------------------------------
    fun enterSelectionMode(initialMessageId: String? = null) {
        val initialSet = if (initialMessageId != null && !initialMessageId.startsWith("temp_")) {
            setOf(initialMessageId)
        } else {
            emptySet()
        }
        directMutableState.update {
            it.copy(
                selectionMode = true,
                selectedIds = initialSet,
                searchOpen = false
            )
        }
    }

    fun toggleMessageSelection(message: ChatMessage) {
        val id = message.id ?: return
        if (id.startsWith("temp_")) return
        directMutableState.update { current ->
            val updated = if (id in current.selectedIds) current.selectedIds - id else current.selectedIds + id
            current.copy(
                selectionMode = updated.isNotEmpty() && current.selectionMode,
                selectedIds = updated
            )
        }
    }

    fun exitSelectionMode() {
        directMutableState.update { it.copy(selectionMode = false, selectedIds = emptySet()) }
    }

    fun clearInfoMessage() {
        directMutableState.update { it.copy(infoMessage = null) }
    }

    private fun replaceMessageInState(updatedMsg: ChatMessage) {
        mutableState.update { state ->
            val idx = state.messages.indexOfFirst { it.id == updatedMsg.id }
            val updatedList = if (idx != -1) {
                state.messages.toMutableList().apply { set(idx, updatedMsg) }
            } else {
                state.messages
            }
            state.copy(messages = computeEffectiveMessages(updatedList, state.currentUserId))
        }
    }

    private fun syncDerivedState(messages: List<ChatMessage>) {
        directMutableState.update { current ->
            val pinned = current.pinnedMessage
            val updatedPinned = if (pinned != null) {
                messages.firstOrNull { it.id == pinned.id }?.takeUnless { it.isRecalled } ?: pinned.takeIf { messages.isEmpty() }
            } else null

            if (!current.searchOpen || current.searchQuery.isBlank()) {
                return@update current.copy(pinnedMessage = updatedPinned)
            }

            val matches = findMatchingIds(messages, current.searchQuery)
            val preservedIdx = current.highlightedMessageId?.let { matches.indexOf(it) } ?: -1
            val nextIdx = when {
                matches.isEmpty() -> -1
                preservedIdx != -1 -> preservedIdx
                else -> matches.lastIndex
            }
            current.copy(
                pinnedMessage = updatedPinned,
                searchMatchIds = matches,
                activeMatchIndex = nextIdx,
                highlightedMessageId = matches.getOrNull(nextIdx)
            )
        }
    }

    private fun findMatchingIds(messages: List<ChatMessage>, query: String): List<String> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        return messages.mapNotNull { msg ->
            val id = msg.id
            if (id == null || msg.isRecalled) return@mapNotNull null
            val matchesContent = msg.content?.contains(trimmed, ignoreCase = true) == true
            val matchesUrl = msg.fileUrl?.contains(trimmed, ignoreCase = true) == true
            if (matchesContent || matchesUrl) id else null
        }
    }

    override fun onCleared() {
        super.onCleared()
        presenceJob?.cancel()
        conversationMetaJob?.cancel()
        presenceTickerJob?.cancel()
    }

    private companion object {
        const val PRESENCE_POLL_MS = 45_000L
    }
}
