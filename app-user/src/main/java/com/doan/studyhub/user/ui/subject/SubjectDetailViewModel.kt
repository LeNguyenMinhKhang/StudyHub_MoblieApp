package com.doan.studyhub.user.ui.subject

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.model.PostDetail
import com.doan.studyhub.core.data.model.Subject
import com.doan.studyhub.core.data.repository.PostRepository
import com.doan.studyhub.core.data.repository.SubjectRepository
import com.doan.studyhub.user.ui.post.PostActions
import com.doan.studyhub.user.ui.post.updatePost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SubjectDetailUiState(
    val subject: Subject? = null,
    val followed: Boolean = false,
    val loading: Boolean = false,
    /** Đang gửi yêu cầu theo dõi hoặc bỏ theo dõi. */
    val followBusy: Boolean = false,
    val error: String? = null,
    val posts: List<PostDetail> = emptyList(),
    val postsLoaded: Boolean = false
)

class SubjectDetailViewModel(
    private val subjects: SubjectRepository = SubjectRepository(),
    private val posts: PostRepository = PostRepository(),
    externalScope: CoroutineScope? = null
) : ViewModel() {
    private val scope = externalScope ?: viewModelScope
    private val mutable = MutableStateFlow(SubjectDetailUiState())
    val uiState: StateFlow<SubjectDetailUiState> = mutable.asStateFlow()

    val actions = PostActions(scope, posts) { postId, change ->
        mutable.update { it.copy(posts = it.posts.updatePost(postId, change)) }
    }

    private var subjectId = ""
    private var loadJob: Job? = null

    /** Gọi mỗi khi màn hình mở. Thông tin môn và bài viết của môn được tải song song. */
    fun open(id: String) {
        subjectId = id
        if (id.isBlank()) {
            mutable.update { it.copy(error = "Không tìm thấy mã môn học.") }
            return
        }

        loadJob?.cancel()
        loadJob = scope.launch {
            launch { loadSubject() }
            launch { loadPosts() }
        }
    }

    private suspend fun loadSubject() {
        mutable.update { it.copy(loading = it.subject == null, error = null) }

        when (val result = subjects.getSubjectById(subjectId)) {
            is ApiResponse.Success -> {
                val subject = result.data
                if (subject == null) {
                    mutable.update { it.copy(error = "Môn học không tồn tại hoặc đã ngừng hoạt động.") }
                } else {
                    mutable.update { it.copy(subject = subject) }
                    loadFollowed()
                }
            }

            is ApiResponse.Failure -> showLoadError(result)
        }
        mutable.update { it.copy(loading = false) }
    }

    private suspend fun loadFollowed() {
        val userId = subjects.currentUserId() ?: return

        when (val result = subjects.getFollowedSubjectIds(userId)) {
            is ApiResponse.Success -> mutable.update { it.copy(followed = subjectId in result.data) }
            is ApiResponse.Failure -> showLoadError(result)
        }
    }

    private fun showLoadError(result: ApiResponse.Failure) =
        mutable.update { it.copy(error = "Không thể tải chi tiết môn học: ${result.error.message}") }

    // Lỗi tải bài viết không che mất thông tin môn học.
    private suspend fun loadPosts() {
        val result = posts.getPosts(subjectId = subjectId)
        if (result is ApiResponse.Success) {
            mutable.update { it.copy(posts = result.data, postsLoaded = true) }
        }
    }

    fun toggleFollow() {
        val state = mutable.value
        if (state.followBusy) return
        val userId = subjects.currentUserId()
        if (userId == null) {
            actions.showMessage("Bạn cần đăng nhập để theo dõi môn học.")
            return
        }

        mutable.update { it.copy(followBusy = true) }
        scope.launch {
            val result = if (state.followed) {
                subjects.unfollowSubject(userId, subjectId)
            } else {
                subjects.followSubject(userId, subjectId)
            }

            when (result) {
                is ApiResponse.Success -> mutable.update { it.copy(followed = !state.followed) }
                is ApiResponse.Failure -> actions.showMessage("Thao tác thất bại: ${result.error.message}")
            }
            mutable.update { it.copy(followBusy = false) }
        }
    }
}
