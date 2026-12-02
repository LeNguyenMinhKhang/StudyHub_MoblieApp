package com.doan.studyhub.user.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.model.ConversationSummary
import com.doan.studyhub.core.data.repository.ChatRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatUiState(
    val isLoading: Boolean = false,
    val allConversations: List<ConversationSummary> = emptyList(),
    val conversations: List<ConversationSummary> = emptyList(),
    val searchQuery: String = "",
    val errorMessage: String? = null
)

class ChatViewModel @JvmOverloads constructor(
    private val repository: ChatRepository = ChatRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    init {
        loadConversations()
    }

    fun loadConversations(isPullToRefresh: Boolean = false) {
        viewModelScope.launch {
            if (!isPullToRefresh) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }
            when (val response = repository.getConversations()) {
                is ApiResponse.Success -> {
                    _uiState.update { current ->
                        current.copy(
                            isLoading = false,
                            allConversations = response.data,
                            conversations = filterConversations(response.data, current.searchQuery),
                            errorMessage = null
                        )
                    }
                }
                is ApiResponse.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = response.error.message
                        )
                    }
                }
            }
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { current ->
            current.copy(
                searchQuery = query,
                conversations = filterConversations(current.allConversations, query)
            )
        }
    }

    fun deleteDirectConversation(conversationId: String) {
        viewModelScope.launch {
            when (val res = repository.clearDirectHistory(conversationId, hideConversation = true)) {
                is ApiResponse.Success -> {
                    _uiState.update { current ->
                        val updatedAll = current.allConversations.filterNot { it.conversationId == conversationId }
                        current.copy(
                            allConversations = updatedAll,
                            conversations = filterConversations(updatedAll, current.searchQuery)
                        )
                    }
                }
                is ApiResponse.Failure -> {
                    _uiState.update { it.copy(errorMessage = res.error.message) }
                }
            }
        }
    }

    fun clearErrorMessage() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun filterConversations(
        items: List<ConversationSummary>,
        query: String
    ): List<ConversationSummary> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return items
        return items.filter { item ->
            item.title.contains(trimmed, ignoreCase = true) ||
                item.lastMessageContent?.contains(trimmed, ignoreCase = true) == true
        }
    }
}
