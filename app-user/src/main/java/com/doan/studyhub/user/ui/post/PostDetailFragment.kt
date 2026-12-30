package com.doan.studyhub.user.ui.post

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.PopupMenu
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.doan.studyhub.core.data.local.AvatarMode
import com.doan.studyhub.core.data.local.AvatarSelection
import com.doan.studyhub.core.data.model.CommentWithAuthor
import com.doan.studyhub.core.data.model.PostDetail
import com.doan.studyhub.core.data.model.PostTypeUtils
import com.doan.studyhub.core.data.model.SearchTab
import com.doan.studyhub.user.R
import com.doan.studyhub.user.databinding.FragmentPostDetailBinding
import com.doan.studyhub.user.ui.common.TimeText
import com.doan.studyhub.user.ui.home.Home
import com.doan.studyhub.user.ui.profile.AvatarImageLoader
import com.doan.studyhub.user.ui.profile.ProfileFragment
import com.doan.studyhub.user.ui.report.ReportDialogFragment
import com.google.android.material.chip.Chip
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class PostDetailFragment : Fragment() {

    private var _binding: FragmentPostDetailBinding? = null
    private val binding get() = requireNotNull(_binding)

    private val viewModel: PostDetailViewModel by viewModels()

    private var postId: String = ""

    private lateinit var fileAdapter: DetailFileAdapter
    private lateinit var commentAdapter: CommentAdapter

    companion object {
        private const val ARG_POST_ID = "post_id"

        fun newInstance(postId: String) = PostDetailFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_POST_ID, postId)
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPostDetailBinding.inflate(
            inflater,
            container,
            false
        )
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        postId = arguments?.getString(ARG_POST_ID).orEmpty()

        setupLists()
        setupListeners()
        observeViewModel()

        if (postId.isBlank()) {
            showToast("Bài viết không hợp lệ")
            parentFragmentManager.popBackStack()
        } else {
            viewModel.open(postId)
        }
    }

    private fun setupLists() {
        fileAdapter = DetailFileAdapter()
        binding.rvDetailFiles.layoutManager =
            LinearLayoutManager(requireContext())
        binding.rvDetailFiles.adapter = fileAdapter

        commentAdapter = CommentAdapter(
            fragment = this,
            onReplyClick = { item ->
                viewModel.startReply(item)
                binding.edtDetailComment.requestFocus()
            },
            onEditClick = ::showEditCommentDialog,
            onDeleteClick = ::confirmDeleteComment,
            onMarkBestAnswerClick = ::confirmMarkBestAnswer,
            onReactionClick = { item, reactionType ->
                item.comment.id?.let { viewModel.reactToComment(it, reactionType) }
            },
            onReactionSummaryClick = { item ->
                item.comment.id?.let { commentId ->
                    showReactionFilter { viewModel.loadCommentReactors(commentId, it) }
                }
            },
            onReportClick = { item ->
                item.comment.id?.let { commentId ->
                    ReportDialogFragment.show(
                        fragment = this,
                        targetType = "comment",
                        targetId = commentId,
                        title = "Báo cáo bình luận"
                    )
                }
            }
        )

        binding.rvDetailComments.layoutManager =
            LinearLayoutManager(requireContext())
        binding.rvDetailComments.adapter = commentAdapter
    }

    private fun setupListeners() {
        binding.btnBackPostDetail.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        // Bài viết
        binding.btnDetailPostReaction.setOnClickListener {
            viewModel.actions.react(postId, "like")
        }

        binding.btnDetailPostReaction.setOnLongClickListener {
            showPostReactionPicker()
            true
        }

        binding.tvDetailPostReactionSummary.setOnClickListener {
            showReactionFilter { viewModel.actions.loadReactors(postId, it) }
        }

        binding.btnBookmarkPostDetail.setOnClickListener {
            viewModel.uiState.value.detail?.let(viewModel.actions::toggleSaved)
        }

        binding.btnReportPostDetail.setOnClickListener {
            ReportDialogFragment.show(
                fragment = this,
                targetType = "post",
                targetId = postId,
                title = "Báo cáo bài viết"
            )
        }

        binding.btnEditPostDetail.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(
                    R.id.containerMain,
                    PostCreateFragment.newInstance(postId)
                )
                .addToBackStack(null)
                .commit()
        }

        binding.btnDeletePostDetail.setOnClickListener {
            confirmDeletePost()
        }

        // Bình luận
        binding.btnSendDetailComment.setOnClickListener {
            sendComment()
        }

        binding.btnCancelReply.setOnClickListener {
            viewModel.cancelReply()
        }

        binding.btnRetryDetailComments.setOnClickListener {
            viewModel.retryComments()
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                val state = viewModel.uiState

                // Tách riêng từng phần để đổi cảm xúc hay gửi bình luận không phải vẽ lại cả màn.
                launch { state.map { it.detail }.filterNotNull().distinctUntilChanged().collect(::renderPost) }
                launch {
                    state.map { it.currentUserId to it.detail?.post?.authorId }.distinctUntilChanged()
                        .collect { (userId, ownerId) -> commentAdapter.setPermissions(userId, ownerId) }
                }
                launch { state.map { it.comments }.distinctUntilChanged().collect(commentAdapter::submitList) }
                launch { state.collect(::renderStatus) }

                launch { viewModel.actions.events.collect(::handlePostEvent) }
                launch { viewModel.events.collect(::handleEvent) }
            }
        }
    }

    private fun handlePostEvent(event: PostEvent) {
        when (event) {
            is PostEvent.Message -> showToast(event.text)
            is PostEvent.Saved -> showToast(if (event.saved) "Đã lưu bài viết" else "Đã bỏ lưu bài viết")
            is PostEvent.Reactors -> showReactors(
                event.people.map { person ->
                    val name = person.displayName.ifBlank { "@${person.username}" }
                    "${emojiOf(person.reactionType)}  $name (@${person.username})"
                }
            )

            PostEvent.Deleted -> {
                showToast("Đã xóa bài viết")
                parentFragmentManager.popBackStack()
            }
        }
    }

    private fun handleEvent(event: PostDetailEvent) {
        when (event) {
            PostDetailEvent.Close -> parentFragmentManager.popBackStack()
            PostDetailEvent.CommentSent -> binding.edtDetailComment.text?.clear()
            is PostDetailEvent.CommentReactors -> showReactors(
                event.people.map { person ->
                    val name = person.displayName.ifBlank { "@${person.username}" }
                    "${emojiOf(person.reactionType)}  $name"
                }
            )
        }
    }

    // Vòng xoay, trạng thái bình luận và ô nhập.
    private fun renderStatus(state: PostDetailUiState) {
        binding.progressPostDetail.isVisible = state.loading

        binding.progressDetailComments.isVisible = state.commentsLoading
        binding.tvDetailCommentsError.isVisible = state.commentsFailed
        binding.tvDetailCommentsError.text =
            "Không thể tải bình luận. Vui lòng kiểm tra kết nối và thử lại."
        binding.btnRetryDetailComments.isVisible = state.commentsFailed
        binding.tvDetailCommentsEmpty.isVisible =
            state.commentsLoaded && !state.commentsLoading && state.comments.isEmpty()
        binding.rvDetailComments.isVisible =
            state.comments.isNotEmpty() && !state.commentsFailed
        binding.tvDetailCommentCount.text = "${state.comments.size} bình luận"

        val replyTo = state.replyTo
        binding.edtDetailComment.hint =
            if (replyTo != null) "Đang trả lời ${replyTo.authorName}..." else "Viết bình luận..."
        binding.btnCancelReply.isVisible = replyTo != null

        binding.btnSendDetailComment.isEnabled = !state.sendingComment
        binding.btnSendDetailComment.text = if (state.sendingComment) "" else "Gửi"
        binding.progressSendComment.isVisible = state.sendingComment
    }

    // Hiển thị thông tin bài viết.
    private fun renderPost(detail: PostDetail) {
        val post = detail.post
        val author = detail.author
        val subject = detail.subject

        val authorName = when {
            !author?.displayName.isNullOrBlank() ->
                author.displayName

            !author?.username.isNullOrBlank() ->
                "@${author.username}"

            else -> "Người dùng"
        }

        binding.tvDetailAuthorName.text = authorName
        binding.tvDetailPostTime.text = TimeText.date(post.createdAt)

        val (category, visibility) = PostTypeUtils.parse(post.type)
        renderVisibility(visibility)
        renderTypeBadge(category)

        val isDefaultSubject =
            subject == null || subject.name.contains("Chung", ignoreCase = true)

        if (!isDefaultSubject) {
            binding.tvDetailSubjectTag.isVisible = true
            binding.tvDetailSubjectTag.text = "📚 Môn học: ${subject!!.name}"
        } else {
            binding.tvDetailSubjectTag.isVisible = false
        }

        binding.tvDetailTitle.text = post.title
        binding.tvDetailContent.text = post.content ?: ""

        renderReaction(detail)
        renderHashtags(detail.hashtags)
        renderBookmark(detail.isSavedByCurrentUser)

        AvatarImageLoader.show(
            fragment = this,
            view = binding.imgDetailAuthorAvatar,
            selection = AvatarSelection(AvatarMode.REMOTE),
            remoteUrl = author?.avatarUrl
        )

        // Mở trang cá nhân của tác giả.
        val authorId = post.authorId.trim()

        val authorClickListener = View.OnClickListener {
            if (authorId.isNotBlank()) {
                (parentFragment as? Home)?.openDetail(
                    ProfileFragment.forUser(authorId)
                )
            }
        }

        binding.tvDetailAuthorName.setOnClickListener(authorClickListener)
        binding.imgDetailAuthorAvatar.setOnClickListener(authorClickListener)

        renderFiles(detail)

        // Chủ bài được sửa và xóa, người khác được báo cáo.
        val isOwner = viewModel.uiState.value.isOwner
        binding.btnEditPostDetail.isVisible = isOwner
        binding.btnDeletePostDetail.isVisible = isOwner
        binding.btnReportPostDetail.isVisible = !isOwner
    }

    private fun renderVisibility(visibility: String) {
        when (visibility) {
            PostTypeUtils.VISIBILITY_PRIVATE -> {
                binding.imgDetailVisibility.setImageResource(R.drawable.ic_lock)
                binding.imgDetailVisibility.contentDescription = "Chỉ mình tôi"
            }

            PostTypeUtils.VISIBILITY_FRIENDS -> {
                binding.imgDetailVisibility.setImageResource(R.drawable.ic_group)
                binding.imgDetailVisibility.contentDescription = "Bạn bè"
            }

            else -> {
                binding.imgDetailVisibility.setImageResource(R.drawable.ic_public)
                binding.imgDetailVisibility.contentDescription = "Công khai"
            }
        }
    }

    private fun renderTypeBadge(category: String) {
        when (category) {
            PostTypeUtils.CATEGORY_QUESTION -> {
                binding.tvDetailTypeBadge.isVisible = true
                binding.tvDetailTypeBadge.text = "Hỏi đáp"
                binding.tvDetailTypeBadge.setBackgroundResource(R.drawable.bg_post_type_question)
                binding.tvDetailTypeBadge.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.error)
                )
            }

            PostTypeUtils.CATEGORY_DOCUMENT -> {
                binding.tvDetailTypeBadge.isVisible = true
                binding.tvDetailTypeBadge.text = "Tài liệu"
                binding.tvDetailTypeBadge.setBackgroundResource(R.drawable.bg_post_type_document)
                binding.tvDetailTypeBadge.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.on_secondary_container)
                )
            }

            PostTypeUtils.CATEGORY_KNOWLEDGE -> {
                binding.tvDetailTypeBadge.isVisible = true
                binding.tvDetailTypeBadge.text = "Kiến thức"
                binding.tvDetailTypeBadge.setBackgroundResource(R.drawable.bg_post_type_knowledge)
                binding.tvDetailTypeBadge.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.on_accent)
                )
            }

            else -> {
                binding.tvDetailTypeBadge.isVisible = false
            }
        }
    }

    // Nút cảm xúc và dòng thống kê cảm xúc của bài viết.
    private fun renderReaction(detail: PostDetail) {
        val current = reactionOption(detail.currentUserReaction)

        binding.btnDetailPostReaction.text =
            current?.let { "${it.emoji} ${it.label}" } ?: "👍 Thích"

        binding.btnDetailPostReaction.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (current != null) R.color.primary else R.color.text_secondary
            )
        )

        val counts = reactionOptions.mapNotNull { option ->
            val count = detail.reactionCounts[option.type] ?: 0
            if (count > 0) "${option.emoji} $count" else null
        }

        binding.tvDetailPostReactionSummary.isVisible = detail.likeCount > 0
        binding.tvDetailPostReactionSummary.text =
            "${detail.likeCount} cảm xúc  ·  ${counts.joinToString("   ")}"
    }

    private fun renderHashtags(hashtags: List<String>) {
        binding.chipGroupDetailHashtags.isVisible = hashtags.isNotEmpty()
        binding.chipGroupDetailHashtags.removeAllViews()

        val density = resources.displayMetrics.density
        hashtags.forEach { tag ->
            val chip = Chip(requireContext()).apply {
                text = "#$tag"
                isClickable = true
                isCheckable = false
                textSize = 12f
                setEnsureMinTouchTargetSize(false)
                chipMinHeight = 28f * density
                chipCornerRadius = 50f * density
                chipStrokeWidth = 1f * density
                setChipStrokeColorResource(R.color.border_subtle)
                setChipBackgroundColorResource(R.color.primary_container)
                setTextColor(ContextCompat.getColor(context, R.color.primary))
                setOnClickListener {
                    (parentFragment as? Home)?.openSearch(
                        query = "#$tag",
                        tab = SearchTab.POSTS
                    )
                }
            }
            binding.chipGroupDetailHashtags.addView(chip)
        }
    }

    private fun renderBookmark(isSaved: Boolean) {
        if (isSaved) {
            binding.btnBookmarkPostDetail.setImageResource(R.drawable.ic_bookmark_filled)
            binding.btnBookmarkPostDetail.setColorFilter(
                ContextCompat.getColor(requireContext(), R.color.primary)
            )
        } else {
            binding.btnBookmarkPostDetail.setImageResource(R.drawable.ic_bookmark_outline)
            binding.btnBookmarkPostDetail.setColorFilter(
                ContextCompat.getColor(requireContext(), R.color.text_secondary)
            )
        }
    }

    // Ảnh xem trước và danh sách file đính kèm.
    private fun renderFiles(detail: PostDetail) {
        val imageFile = detail.files.firstOrNull { file ->
            file.fileType?.startsWith("image/") == true ||
                    file.fileName.endsWith(".png", true) ||
                    file.fileName.endsWith(".jpg", true) ||
                    file.fileName.endsWith(".jpeg", true) ||
                    file.fileName.endsWith(".webp", true) ||
                    file.fileUrl.contains(".png", true) ||
                    file.fileUrl.contains(".jpg", true) ||
                    file.fileUrl.contains(".jpeg", true) ||
                    file.fileUrl.contains(".webp", true)
        }

        if (imageFile != null && imageFile.fileUrl.isNotBlank()) {
            binding.cardDetailImagePreview.isVisible = true

            PostImageLoader.show(
                fragment = this,
                view = binding.imgDetailImagePreview,
                url = imageFile.fileUrl
            )
        } else {
            binding.cardDetailImagePreview.isVisible = false
        }

        binding.tvDetailFilesHeader.isVisible = detail.files.isNotEmpty()
        fileAdapter.submitList(detail.files)
    }

    // Menu chọn 5 loại cảm xúc cho bài viết.
    private fun showPostReactionPicker() {
        val popup = PopupMenu(
            requireContext(),
            binding.btnDetailPostReaction
        )

        reactionOptions.forEachIndexed { index, option ->
            popup.menu.add(0, index, index, "${option.emoji} ${option.label}")
        }

        popup.setOnMenuItemClickListener { item ->
            viewModel.actions.react(postId, reactionOptions[item.itemId].type)
            true
        }

        popup.show()
    }

    // Chọn loại cảm xúc muốn xem; null là tất cả.
    private fun showReactionFilter(onSelected: (reactionType: String?) -> Unit) {
        val filters = listOf("Tất cả cảm xúc") + reactionOptions.map { "${it.emoji} ${it.label}" }

        AlertDialog.Builder(requireContext())
            .setTitle("Lọc người đã cảm xúc")
            .setItems(filters.toTypedArray()) { _, index ->
                onSelected(reactionOptions.getOrNull(index - 1)?.type)
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun showReactors(rows: List<String>) {
        AlertDialog.Builder(requireContext())
            .setTitle("Người đã cảm xúc (${rows.size})")
            .setItems(rows.toTypedArray(), null)
            .setPositiveButton("Đóng", null)
            .show()
    }

    private fun emojiOf(reactionType: String) = reactionOption(reactionType)?.emoji ?: "👍"

    // Gửi bình luận hoặc câu trả lời.
    private fun sendComment() {
        val content = binding.edtDetailComment.text
            ?.toString()
            ?.trim()
            .orEmpty()

        if (content.isBlank()) {
            binding.edtDetailComment.error =
                "Vui lòng nhập nội dung bình luận"
            return
        }

        viewModel.sendComment(content)
    }

    // Hiển thị hộp thoại sửa bình luận.
    private fun showEditCommentDialog(item: CommentWithAuthor) {
        val commentId = item.comment.id ?: return

        val editText = EditText(requireContext()).apply {
            setText(item.comment.content)
            setSelection(text.length)
            hint = "Nhập nội dung bình luận"
            setPadding(48, 24, 48, 24)
        }

        AlertDialog.Builder(requireContext())
            .setTitle("Sửa bình luận")
            .setView(editText)
            .setPositiveButton("Lưu", null)
            .setNegativeButton("Hủy", null)
            .create()
            .also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener {
                            val content = editText.text.toString().trim()

                            if (content.isBlank()) {
                                editText.error = "Nội dung không được để trống"
                                return@setOnClickListener
                            }

                            dialog.dismiss()
                            viewModel.editComment(commentId, content)
                        }
                }

                dialog.show()
            }
    }

    // Xác nhận xóa bình luận.
    private fun confirmDeleteComment(item: CommentWithAuthor) {
        val commentId = item.comment.id ?: return

        AlertDialog.Builder(requireContext())
            .setTitle("Xóa bình luận")
            .setMessage(
                "Bạn có chắc chắn muốn xóa bình luận này không?"
            )
            .setPositiveButton("Xóa") { _, _ -> viewModel.deleteComment(commentId) }
            .setNegativeButton("Hủy", null)
            .show()
    }

    // Xác nhận chọn câu trả lời hay nhất.
    private fun confirmMarkBestAnswer(item: CommentWithAuthor) {
        if (!viewModel.uiState.value.isOwner) {
            showToast("Chỉ chủ bài viết mới có quyền chọn câu trả lời hay nhất")
            return
        }

        val isRemoving = item.comment.isBestAnswer

        AlertDialog.Builder(requireContext())
            .setTitle(
                if (isRemoving) "Bỏ câu trả lời hay nhất"
                else "Chọn câu trả lời hay nhất"
            )
            .setMessage(
                if (isRemoving) {
                    "Bạn có chắc muốn bỏ đánh dấu câu trả lời hay nhất này không?"
                } else {
                    "Bạn có chắc muốn chọn bình luận này làm câu trả lời hay nhất không? Lựa chọn cũ (nếu có) sẽ được thay thế."
                }
            )
            .setPositiveButton("Xác nhận") { _, _ -> viewModel.toggleBestAnswer(item.comment) }
            .setNegativeButton("Hủy", null)
            .show()
    }

    // Xác nhận xóa bài viết.
    private fun confirmDeletePost() {
        AlertDialog.Builder(requireContext())
            .setTitle("Xóa bài viết")
            .setMessage("Bạn có chắc chắn muốn xóa bài viết này không?")
            .setPositiveButton("Xóa") { _, _ -> viewModel.actions.delete(postId) }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showToast(text: String) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
