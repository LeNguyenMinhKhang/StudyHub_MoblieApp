package com.doan.studyhub.user.ui.post

import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.model.PostDetail
import com.doan.studyhub.core.data.model.PostReactionSummary
import com.doan.studyhub.core.data.model.PostReactor
import com.doan.studyhub.core.data.repository.PostRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Việc chỉ xảy ra một lần sau khi thao tác với bài viết. */
sealed interface PostEvent {
    data class Message(val text: String) : PostEvent
    data class Saved(val saved: Boolean) : PostEvent
    data object Deleted : PostEvent
    data class Reactors(val reactionType: String?, val people: List<PostReactor>) : PostEvent
}

/**
 * Thao tác với bài viết dùng chung cho các màn có bài viết: thả cảm xúc, lưu, xóa,
 * xem ai đã thả cảm xúc. ViewModel của mỗi màn giữ một đối tượng này.
 *
 * [updatePost] sửa bài viết trong trạng thái của ViewModel, trả về null nghĩa là bỏ bài đó khỏi danh sách.
 * [onSaveChanged] chạy sau khi máy chủ đã lưu hoặc bỏ lưu xong.
 */
class PostActions(
    private val scope: CoroutineScope,
    private val repository: PostRepository,
    private val onSaveChanged: (postId: String, saved: Boolean) -> Unit = { _, _ -> },
    private val updatePost: (postId: String, change: (PostDetail) -> PostDetail?) -> Unit
) {
    val currentUserId: String? get() = repository.currentUserId()

    private val reactingIds = MutableStateFlow<Set<String>>(emptySet())

    /** ID những bài đang gửi cảm xúc; nút cảm xúc của các bài này bị khóa. */
    val reacting = reactingIds.asStateFlow()

    private val eventChannel = Channel<PostEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    private val savingIds = mutableSetOf<String>()

    fun react(postId: String, reactionType: String) {
        if (postId in reactingIds.value) return
        reactingIds.update { it + postId }

        scope.launch {
            when (val result = repository.setPostReaction(postId, reactionType)) {
                is ApiResponse.Success -> updatePost(postId) { it.withReaction(result.data) }
                is ApiResponse.Failure -> showMessage(result.error.message)
            }
            reactingIds.update { it - postId }
        }
    }

    // Đổi nút ngay khi bấm; nếu máy chủ báo lỗi thì trả lại như cũ.
    fun toggleSaved(post: PostDetail) {
        val postId = post.post.id ?: return
        if (!savingIds.add(postId)) return
        setSaved(postId, !post.isSavedByCurrentUser)

        scope.launch {
            when (val result = repository.toggleSavePost(postId)) {
                is ApiResponse.Success -> {
                    setSaved(postId, result.data)
                    onSaveChanged(postId, result.data)
                    eventChannel.send(PostEvent.Saved(result.data))
                }

                is ApiResponse.Failure -> {
                    setSaved(postId, post.isSavedByCurrentUser)
                    showMessage(result.error.message)
                }
            }
            savingIds.remove(postId)
        }
    }

    fun delete(postId: String) {
        scope.launch {
            when (val result = repository.deletePost(postId)) {
                is ApiResponse.Success -> {
                    updatePost(postId) { null }
                    eventChannel.send(PostEvent.Deleted)
                }

                is ApiResponse.Failure -> showMessage("Không thể xóa bài viết: ${result.error.message}")
            }
        }
    }

    /** [reactionType] là null khi muốn xem tất cả cảm xúc. */
    fun loadReactors(postId: String, reactionType: String?) {
        scope.launch {
            when (val result = repository.getPostReactors(postId, reactionType, limit = 100)) {
                is ApiResponse.Success ->
                    if (result.data.isEmpty()) showMessage("Chưa có người dùng nào.")
                    else eventChannel.send(PostEvent.Reactors(reactionType, result.data))

                is ApiResponse.Failure -> showMessage(result.error.message)
            }
        }
    }

    fun showMessage(text: String) {
        eventChannel.trySend(PostEvent.Message(text))
    }

    private fun setSaved(postId: String, saved: Boolean) =
        updatePost(postId) { it.copy(isSavedByCurrentUser = saved) }

    private fun PostDetail.withReaction(summary: PostReactionSummary) = copy(
        likeCount = summary.totalCount,
        isLikedByCurrentUser = summary.currentUserReaction == "like",
        reactionCounts = summary.countsByType,
        currentUserReaction = summary.currentUserReaction
    )
}

/** Áp [change] vào bài có ID [postId]; bài nào [change] trả về null thì bị bỏ khỏi danh sách. */
fun List<PostDetail>.updatePost(postId: String, change: (PostDetail) -> PostDetail?): List<PostDetail> =
    mapNotNull { if (it.post.id == postId) change(it) else it }
