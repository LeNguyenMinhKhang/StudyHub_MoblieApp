package com.doan.studyhub.user.ui.post

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.model.PostDetail
import com.doan.studyhub.core.data.repository.PostRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SavedPostsUiState(
    val posts: List<PostDetail> = emptyList(),
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    /** Lỗi tải khi chưa có bài nào để hiện. */
    val error: String? = null
) {
    val isEmpty: Boolean get() = posts.isEmpty() && !loading && error == null
}

class SavedPostsViewModel(
    private val repository: PostRepository = PostRepository(),
    externalScope: CoroutineScope? = null
) : ViewModel() {
    private val scope = externalScope ?: viewModelScope
    private val mutable = MutableStateFlow(SavedPostsUiState())
    val uiState: StateFlow<SavedPostsUiState> = mutable.asStateFlow()

    val actions = PostActions(scope, repository, ::onSaveChanged) { postId, change ->
        mutable.update { it.copy(posts = it.posts.updatePost(postId, change)) }
    }

    private var loadJob: Job? = null

    /** Gọi mỗi khi màn hình mở. Đã có bài thì giữ nguyên trên màn hình và cập nhật ngầm. */
    fun open() {
        if (mutable.value.posts.isEmpty()) mutable.update { it.copy(loading = true, error = null) }
        load()
    }

    fun refresh() {
        mutable.update { it.copy(refreshing = true) }
        load()
    }

    private fun load() {
        loadJob?.cancel()
        loadJob = scope.launch {
            when (val result = repository.getSavedPosts()) {
                is ApiResponse.Success -> mutable.update { it.copy(posts = result.data, error = null) }
                is ApiResponse.Failure ->
                    if (mutable.value.posts.isEmpty()) mutable.update { it.copy(error = result.error.message) }
                    else actions.showMessage(result.error.message)
            }
            mutable.update { it.copy(loading = false, refreshing = false) }
        }
    }

    // Bỏ lưu xong thì bài rời khỏi danh sách.
    private fun onSaveChanged(postId: String, saved: Boolean) {
        if (!saved) mutable.update { it.copy(posts = it.posts.updatePost(postId) { null }) }
    }
}
