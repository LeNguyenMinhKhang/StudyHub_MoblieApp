package com.doan.studyhub.user.ui.subject

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.model.Subject
import com.doan.studyhub.core.data.repository.SubjectRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SubjectUiState(
    val subjects: List<Subject> = emptyList(),
    val followedIds: Set<String> = emptySet(),
    val query: String = "",
    val loading: Boolean = false,
    val error: String? = null
) {
    /** Các môn có tên hoặc mô tả chứa từ khóa đang tìm. */
    val shown: List<Subject>
        get() {
            val keyword = query.trim()
            return subjects.filter {
                it.name.contains(keyword, ignoreCase = true) ||
                    it.description.orEmpty().contains(keyword, ignoreCase = true)
            }
        }
}

class SubjectViewModel(
    private val repository: SubjectRepository = SubjectRepository(),
    externalScope: CoroutineScope? = null
) : ViewModel() {
    private val scope = externalScope ?: viewModelScope
    private val mutable = MutableStateFlow(SubjectUiState())
    val uiState: StateFlow<SubjectUiState> = mutable.asStateFlow()

    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    private var loadJob: Job? = null
    private var followJob: Job? = null

    /** Gọi mỗi khi màn hình mở và khi bấm thử lại. Đã có danh sách thì cập nhật ngầm. */
    fun load() {
        loadJob?.cancel()
        mutable.update { it.copy(loading = it.subjects.isEmpty(), error = null) }

        loadJob = scope.launch {
            val userId = repository.currentUserId()
            val subjects = repository.getActiveSubjects()
            val followed = if (userId == null) null else repository.getFollowedSubjectIds(userId)

            mutable.update {
                when {
                    subjects is ApiResponse.Failure -> it.failed(subjects)
                    followed is ApiResponse.Failure -> it.failed(followed)
                    else -> it.copy(
                        subjects = (subjects as ApiResponse.Success).data,
                        followedIds = (followed as? ApiResponse.Success)?.data.orEmpty().toSet(),
                        loading = false
                    )
                }
            }
        }
    }

    private fun SubjectUiState.failed(result: ApiResponse.Failure) = copy(
        loading = false,
        error = "Không tải được môn học: ${result.error.message}"
    )

    fun search(query: String) = mutable.update { it.copy(query = query) }

    fun toggleFollow(subject: Subject) {
        if (followJob?.isActive == true) return
        val userId = repository.currentUserId()
        if (userId.isNullOrBlank()) {
            messageChannel.trySend("Vui lòng đăng nhập để theo dõi môn học")
            return
        }

        followJob = scope.launch {
            val following = subject.id in mutable.value.followedIds
            val result = if (following) {
                repository.unfollowSubject(userId, subject.id)
            } else {
                repository.followSubject(userId, subject.id)
            }

            // Chỉ đổi nút sau khi máy chủ báo thành công.
            when (result) {
                is ApiResponse.Success -> {
                    mutable.update {
                        it.copy(followedIds = if (following) it.followedIds - subject.id else it.followedIds + subject.id)
                    }
                    messageChannel.send(if (following) "Đã bỏ theo dõi ${subject.name}" else "Đã theo dõi ${subject.name}")
                }

                is ApiResponse.Failure ->
                    messageChannel.send("Không thể cập nhật theo dõi: ${result.error.message}")
            }
        }
    }
}
