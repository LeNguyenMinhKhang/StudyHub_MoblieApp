package com.doan.studyhub.user.ui.post

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.model.Comment
import com.doan.studyhub.core.data.model.CommentReactor
import com.doan.studyhub.core.data.model.CommentWithAuthor
import com.doan.studyhub.core.data.model.PostDetail
import com.doan.studyhub.core.data.repository.CommentRepository
import com.doan.studyhub.core.data.repository.PostRepository
import com.doan.studyhub.core.data.repository.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Bình luận đang được trả lời. */
data class ReplyTarget(val commentId: String, val authorName: String)

data class PostDetailUiState(
    val detail: PostDetail? = null,
    val loading: Boolean = false,
    val currentUserId: String? = null,
    val comments: List<CommentWithAuthor> = emptyList(),
    val commentsLoading: Boolean = false,
    val commentsLoaded: Boolean = false,
    val commentsFailed: Boolean = false,
    val replyTo: ReplyTarget? = null,
    val sendingComment: Boolean = false
) {
    val isOwner: Boolean
        get() = !currentUserId.isNullOrBlank() &&
            detail?.post?.authorId?.trim().equals(currentUserId.trim(), ignoreCase = true)
}

sealed interface PostDetailEvent {
    /** Bài không còn hoặc không được xem: đóng màn hình. */
    data object Close : PostDetailEvent
    data object CommentSent : PostDetailEvent
    data class CommentReactors(val people: List<CommentReactor>) : PostDetailEvent
}

class PostDetailViewModel(
    private val posts: PostRepository = PostRepository(),
    private val comments: CommentRepository = CommentRepository(),
    private val profiles: ProfileRepository = ProfileRepository(),
    externalScope: CoroutineScope? = null
) : ViewModel() {
    private val scope = externalScope ?: viewModelScope
    private val mutable = MutableStateFlow(PostDetailUiState())
    val uiState: StateFlow<PostDetailUiState> = mutable.asStateFlow()

    private val eventChannel = Channel<PostDetailEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    /** Cảm xúc, lưu và xóa của chính bài viết này. Xóa xong thì màn hình tự đóng nên không cần sửa trạng thái. */
    val actions = PostActions(scope, posts) { _, change ->
        mutable.update { it.copy(detail = it.detail?.let(change) ?: it.detail) }
    }

    private var postId = ""
    private var loadJob: Job? = null

    /** Gọi mỗi khi màn hình mở, kể cả lúc quay lại sau khi sửa bài. */
    fun open(id: String) {
        postId = id
        loadJob?.cancel()
        loadJob = scope.launch {
            mutable.update { it.copy(loading = it.detail == null) }

            when (val result = posts.getPostDetail(id)) {
                is ApiResponse.Success -> {
                    val detail = result.data
                    if (detail == null) {
                        actions.showMessage("Bài viết không tồn tại")
                        eventChannel.send(PostDetailEvent.Close)
                    } else {
                        // Biết người đang đăng nhập trước khi hiện bình luận để đặt đúng quyền.
                        mutable.update {
                            it.copy(detail = detail, currentUserId = posts.currentUserId(), loading = false)
                        }
                        loadComments()
                    }
                }

                is ApiResponse.Failure ->
                    actions.showMessage("Không thể tải chi tiết bài viết: ${result.error.message}")
            }
            mutable.update { it.copy(loading = false) }
        }
    }

    fun retryComments() {
        scope.launch { loadComments() }
    }

    private suspend fun loadComments() {
        mutable.update { it.copy(commentsLoading = true, commentsFailed = false) }
        val loaded = fetchComments()
        mutable.update {
            it.copy(
                comments = loaded ?: it.comments,
                commentsLoading = false,
                commentsLoaded = loaded != null,
                commentsFailed = loaded == null
            )
        }
    }

    /** Lấy bình luận kèm người viết và cảm xúc; null nghĩa là tải lỗi. */
    private suspend fun fetchComments(): List<CommentWithAuthor>? {
        val rows = (comments.getComments(postId) as? ApiResponse.Success)?.data ?: return null

        // Không lấy được hồ sơ của ai thì vẫn hiện bình luận, chỉ thiếu tên người viết.
        val authors = rows.map { it.userId }.distinct().associateWith { userId ->
            (profiles.getPublic(userId) as? ApiResponse.Success)?.data
        }

        val reactions = comments.getCommentReactionSummaries(rows.mapNotNull { it.id })
        val summaries = (reactions as? ApiResponse.Success)?.data ?: return null

        return arrangeComments(
            rows.map { row ->
                val summary = summaries[row.id]
                CommentWithAuthor(
                    comment = row,
                    author = authors[row.userId],
                    reactionCount = summary?.totalCount ?: 0,
                    reactionCounts = summary?.countsByType ?: emptyMap(),
                    currentUserReaction = summary?.currentUserReaction
                )
            }
        )
    }

    fun startReply(item: CommentWithAuthor) {
        val rootId = rootOf(item.comment).id ?: return
        mutable.update { it.copy(replyTo = ReplyTarget(rootId, item.authorName)) }
    }

    // Câu trả lời luôn gắn vào bình luận gốc, nên phải đi ngược lên bình luận đầu tiên.
    private fun rootOf(comment: Comment): Comment {
        val parentId = comment.parentId ?: return comment
        val parent = mutable.value.comments.firstOrNull { it.comment.id == parentId } ?: return comment
        return rootOf(parent.comment)
    }

    fun cancelReply() = mutable.update { it.copy(replyTo = null) }

    fun sendComment(content: String) {
        if (mutable.value.sendingComment) return
        mutable.update { it.copy(sendingComment = true) }

        scope.launch {
            val parentId = mutable.value.replyTo?.commentId
            when (val result = comments.createComment(postId, content, parentId)) {
                is ApiResponse.Success -> {
                    mutable.update { it.copy(replyTo = null) }
                    eventChannel.send(PostDetailEvent.CommentSent)
                    actions.showMessage("Đã gửi bình luận")
                    loadComments()
                }

                is ApiResponse.Failure ->
                    actions.showMessage("Không thể gửi bình luận: ${result.error.message}")
            }
            mutable.update { it.copy(sendingComment = false) }
        }
    }

    fun editComment(commentId: String, content: String) =
        changeComment("Đã cập nhật bình luận", "Không thể sửa bình luận") {
            comments.updateComment(commentId, content)
        }

    fun deleteComment(commentId: String) =
        changeComment("Đã xóa bình luận", "Không thể xóa bình luận") {
            comments.deleteComment(commentId)
        }

    /** Chọn bình luận làm câu trả lời hay nhất, hoặc bỏ chọn nếu nó đang là hay nhất. */
    fun toggleBestAnswer(comment: Comment) {
        val removing = comment.isBestAnswer
        changeComment(
            if (removing) "Đã bỏ câu trả lời hay nhất" else "Đã chọn câu trả lời hay nhất",
            "Không thể cập nhật câu trả lời hay nhất"
        ) {
            comments.markBestAnswer(postId, if (removing) null else comment.id)
        }
    }

    fun reactToComment(commentId: String, reactionType: String) =
        changeComment(null, "Không thể gửi cảm xúc") {
            comments.setCommentReaction(commentId, reactionType)
        }

    // Máy chủ nhận thay đổi rồi mới tải lại bình luận.
    private fun changeComment(
        successText: String?,
        failureText: String,
        change: suspend () -> ApiResponse<*>
    ) {
        scope.launch {
            when (val result = change()) {
                is ApiResponse.Success -> {
                    loadComments()
                    successText?.let(actions::showMessage)
                }

                is ApiResponse.Failure -> actions.showMessage("$failureText: ${result.error.message}")
            }
        }
    }

    fun loadCommentReactors(commentId: String, reactionType: String?) {
        scope.launch {
            when (val result = comments.getCommentReactors(commentId, reactionType)) {
                is ApiResponse.Success -> eventChannel.send(PostDetailEvent.CommentReactors(result.data))
                is ApiResponse.Failure -> actions.showMessage("Không thể tải danh sách: ${result.error.message}")
            }
        }
    }
}

private val CommentWithAuthor.authorName: String
    get() = author?.displayName?.takeIf { it.isNotBlank() }
        ?: author?.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
        ?: "Người dùng"

/** Xếp bình luận theo cây: hết một bình luận gốc và các câu trả lời của nó mới tới bình luận gốc kế tiếp. */
internal fun arrangeComments(items: List<CommentWithAuthor>): List<CommentWithAuthor> {
    val sorted = items.sortedBy { it.comment.createdAt.orEmpty() }
    val repliesByParent = sorted.groupBy { it.comment.parentId }
    val arranged = LinkedHashMap<String, CommentWithAuthor>()

    fun add(item: CommentWithAuthor) {
        val id = item.comment.id ?: return
        if (id in arranged) return
        arranged[id] = item
        repliesByParent[id].orEmpty().forEach { add(it) }
    }

    repliesByParent[null].orEmpty().forEach { add(it) }
    // Còn lại là câu trả lời có bình luận gốc đã bị xóa.
    sorted.forEach { add(it) }
    return arranged.values.toList()
}
