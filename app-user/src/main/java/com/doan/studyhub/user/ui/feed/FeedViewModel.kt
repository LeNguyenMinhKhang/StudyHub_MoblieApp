package com.doan.studyhub.user.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.model.PostDetail
import com.doan.studyhub.core.data.repository.PostRepository
import com.doan.studyhub.user.ui.post.PostActions
import com.doan.studyhub.user.ui.post.updatePost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FeedUiState(
    val posts: List<PostDetail> = emptyList(),
    /** Loại bài đang lọc; null là tất cả. */
    val filter: String? = null,
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false
) {
    val isEmpty: Boolean get() = posts.isEmpty() && !loading
}

class FeedViewModel(
    private val repository: PostRepository = PostRepository(),
    externalScope: CoroutineScope? = null
) : ViewModel() {
    private val scope = externalScope ?: viewModelScope
    private val mutable = MutableStateFlow(FeedUiState())
    val uiState: StateFlow<FeedUiState> = mutable.asStateFlow()

    val actions = PostActions(scope, repository) { postId, change ->
        mutable.update { it.copy(posts = it.posts.updatePost(postId, change)) }
    }

    private var loadJob: Job? = null
    private var hasMore = true

    /** Gọi mỗi khi màn hình mở. Đã có bài thì giữ nguyên trên màn hình và cập nhật ngầm. */
    fun open() {
        val shown = mutable.value.posts.size
        if (shown == 0) {
            mutable.update { it.copy(loading = true) }
            load(PAGE_SIZE)
        } else {
            val pages = (shown + PAGE_SIZE - 1) / PAGE_SIZE
            load(pages * PAGE_SIZE)
        }
    }

    fun refresh() {
        mutable.update { it.copy(refreshing = true) }
        load(PAGE_SIZE)
    }

    fun selectFilter(type: String?) {
        if (mutable.value.filter == type) return
        mutable.value = FeedUiState(filter = type, loading = true)
        load(PAGE_SIZE)
    }

    fun loadMore() {
        if (!hasMore || loadJob?.isActive == true) return
        val state = mutable.value
        mutable.update { it.copy(loadingMore = true) }

        loadJob = scope.launch {
            val result = repository.getPosts(
                type = state.filter,
                limit = PAGE_SIZE,
                offset = state.posts.size.toLong()
            )

            when (result) {
                is ApiResponse.Success -> {
                    hasMore = result.data.size.toLong() == PAGE_SIZE
                    mutable.update { current ->
                        current.copy(posts = (current.posts + result.data).distinctBy { it.post.id })
                    }
                }

                is ApiResponse.Failure -> actions.showMessage("Không thể tải thêm bài viết")
            }
            mutable.update { it.copy(loadingMore = false) }
        }
    }

    // Tải lại từ bài mới nhất, lấy đúng [limit] bài.
    private fun load(limit: Long) {
        loadJob?.cancel()
        mutable.update { it.copy(loadingMore = false) }

        loadJob = scope.launch {
            when (val result = repository.getPosts(type = mutable.value.filter, limit = limit, offset = 0)) {
                is ApiResponse.Success -> {
                    hasMore = result.data.size.toLong() == limit
                    mutable.update { it.copy(posts = result.data) }
                }

                is ApiResponse.Failure ->
                    actions.showMessage("Không thể tải bảng tin: ${result.error.message}")
            }
            mutable.update { it.copy(loading = false, refreshing = false) }
        }
    }

    private companion object {
        const val PAGE_SIZE = 15L
    }
}
