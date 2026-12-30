package com.doan.studyhub.user.ui.profile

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

data class ProfilePostsUiState(
    val posts: List<PostDetail> = emptyList(),
    /** true: đang xem thẻ "Đã lưu"; false: bài viết của chủ trang. */
    val savedTab: Boolean = false,
    val loaded: Boolean = false
)

/** Bài viết ở cuối trang cá nhân: bài của chủ trang, và bài đã lưu nếu là trang của mình. */
class ProfilePostsViewModel(
    private val repository: PostRepository = PostRepository(),
    externalScope: CoroutineScope? = null
) : ViewModel() {
    private val scope = externalScope ?: viewModelScope
    private val mutable = MutableStateFlow(ProfilePostsUiState())
    val uiState: StateFlow<ProfilePostsUiState> = mutable.asStateFlow()

    val actions = PostActions(scope, repository, ::onSaveChanged) { postId, change ->
        mutable.update { it.copy(posts = it.posts.updatePost(postId, change)) }
    }

    /** Chủ trang đang hiện bài viết. */
    var ownerId: String? = null
        private set
    private var loadJob: Job? = null

    /** Tải bài của [userId]; gọi lại với cùng người thì cập nhật ngầm thẻ đang xem. */
    fun show(userId: String) {
        ownerId = userId
        load()
    }

    fun selectTab(saved: Boolean) {
        if (saved != mutable.value.savedTab) {
            mutable.update { it.copy(savedTab = saved, loaded = false) }
        }
        load()
    }

    private fun load() {
        val userId = ownerId ?: return
        val saved = mutable.value.savedTab

        loadJob?.cancel()
        loadJob = scope.launch {
            val result = if (saved) repository.getSavedPosts() else repository.getPosts(authorId = userId)
            if (result is ApiResponse.Success) {
                mutable.update { it.copy(posts = result.data, loaded = true) }
            }
        }
    }

    // Đang xem thẻ "Đã lưu" thì bài vừa bỏ lưu rời khỏi danh sách.
    private fun onSaveChanged(postId: String, saved: Boolean) {
        if (!saved && mutable.value.savedTab) {
            mutable.update { it.copy(posts = it.posts.updatePost(postId) { null }) }
        }
    }
}
