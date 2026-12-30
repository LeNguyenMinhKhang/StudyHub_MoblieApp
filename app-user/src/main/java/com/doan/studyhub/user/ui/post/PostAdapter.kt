
package com.doan.studyhub.user.ui.post

import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.doan.studyhub.core.data.local.AvatarMode
import com.doan.studyhub.core.data.local.AvatarSelection
import com.doan.studyhub.core.data.model.PostDetail
import com.doan.studyhub.core.data.model.Profile
import com.doan.studyhub.user.R
import com.doan.studyhub.user.databinding.ItemPostBinding
import com.doan.studyhub.user.ui.common.TimeText
import com.doan.studyhub.user.ui.profile.AvatarImageLoader

class PostAdapter(
    private val fragment: Fragment,
    private val onPostClick: (PostDetail) -> Unit,
    private val onSubjectClick: (String) -> Unit,
    private val onEditClick: (PostDetail) -> Unit,
    private val onDeleteClick: (PostDetail) -> Unit,
    private val onAuthorClick: ((String) -> Unit)? = null,
    private val onReportClick: ((PostDetail) -> Unit)? = null,

    // Callback khi chọn một cảm xúc
    private val onReactionClick: (postId: String, reactionType: String) -> Unit,

    // Callback khi muốn xem ai đã thả cảm xúc (null là tất cả cảm xúc)
    private val onReactorsClick: (postId: String, reactionType: String?) -> Unit,

    // Callback khi lưu hoặc bỏ lưu bài viết
    private val onBookmarkClick: (PostDetail) -> Unit,

    // Callback khi click vào Hashtag chip
    private val onHashtagClick: ((String) -> Unit)? = null

) : ListAdapter<PostDetail, PostAdapter.ViewHolder>(DiffCallback) {

    private var currentUserId: String? = null
    private var currentUserProfile: Profile? = null

    // Những bài viết đang gửi cảm xúc lên máy chủ
    private var reactingPostIds: Set<String> = emptySet()

    init {
        // Có bài viết rồi mới khôi phục vị trí cuộn cũ
        stateRestorationPolicy = StateRestorationPolicy.PREVENT_WHEN_EMPTY
    }

    fun updateCurrentUser(userId: String?, profile: Profile?) {
        if (userId == currentUserId && (profile == null || profile == currentUserProfile)) return

        currentUserId = userId

        if (profile != null) {
            currentUserProfile = profile
        }

        notifyDataSetChanged()
    }

    // Khóa hoặc mở lại nút cảm xúc của những bài vừa đổi trạng thái
    fun updateReacting(postIds: Set<String>) {
        val changedIds = (reactingPostIds - postIds) + (postIds - reactingPostIds)
        reactingPostIds = postIds

        currentList.forEachIndexed { index, item ->
            if (item.post.id in changedIds) notifyItemChanged(index)
        }
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ViewHolder {
        val binding = ItemPostBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )

        return ViewHolder(binding)
    }

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int
    ) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemPostBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: PostDetail) {
            val post = item.post

            val author = item.author
                ?: if (
                    !currentUserId.isNullOrBlank() &&
                    post.authorId == currentUserId
                ) {
                    currentUserProfile
                } else {
                    null
                }

            val subject = item.subject

            val authorName = when {
                !author?.displayName.isNullOrBlank() ->
                    author.displayName

                !author?.username.isNullOrBlank() ->
                    "@${author.username}"

                !currentUserId.isNullOrBlank() &&
                        post.authorId == currentUserId -> {
                    currentUserProfile?.displayName
                        ?.takeIf { it.isNotBlank() }
                        ?: currentUserProfile?.username
                            ?.takeIf { it.isNotBlank() }
                        ?: "Người dùng"
                }

                else -> author?.displayName
                    ?.takeIf { it.isNotBlank() }
                    ?: author?.username
                        ?.takeIf { it.isNotBlank() }
                        ?.let { "@$it" }
                    ?: "Người dùng"
            }

            binding.tvPostAuthorName.text = authorName
            binding.tvPostTime.text = TimeText.date(post.createdAt)

            // Visibility Icon
            val (category, visibility) =
                com.doan.studyhub.core.data.model.PostTypeUtils.parse(post.type)

            when (visibility) {
                com.doan.studyhub.core.data.model.PostTypeUtils.VISIBILITY_PRIVATE -> {
                    binding.imgPostVisibility.setImageResource(R.drawable.ic_lock)
                    binding.imgPostVisibility.contentDescription = "Chỉ mình tôi"
                }

                com.doan.studyhub.core.data.model.PostTypeUtils.VISIBILITY_FRIENDS -> {
                    binding.imgPostVisibility.setImageResource(R.drawable.ic_group)
                    binding.imgPostVisibility.contentDescription = "Bạn bè"
                }

                else -> {
                    binding.imgPostVisibility.setImageResource(R.drawable.ic_public)
                    binding.imgPostVisibility.contentDescription = "Công khai"
                }
            }

            // Type badge
            when (category) {
                com.doan.studyhub.core.data.model.PostTypeUtils.CATEGORY_QUESTION -> {
                    binding.tvPostTypeBadge.isVisible = true
                    binding.tvPostTypeBadge.text = "Hỏi đáp"
                    binding.tvPostTypeBadge.setBackgroundResource(
                        R.drawable.bg_post_type_question
                    )
                    binding.tvPostTypeBadge.setTextColor(
                        ContextCompat.getColor(binding.root.context, R.color.error)
                    )
                }

                com.doan.studyhub.core.data.model.PostTypeUtils.CATEGORY_DOCUMENT -> {
                    binding.tvPostTypeBadge.isVisible = true
                    binding.tvPostTypeBadge.text = "Tài liệu"
                    binding.tvPostTypeBadge.setBackgroundResource(
                        R.drawable.bg_post_type_document
                    )
                    binding.tvPostTypeBadge.setTextColor(
                        ContextCompat.getColor(binding.root.context, R.color.on_secondary_container)
                    )
                }

                com.doan.studyhub.core.data.model.PostTypeUtils.CATEGORY_KNOWLEDGE -> {
                    binding.tvPostTypeBadge.isVisible = true
                    binding.tvPostTypeBadge.text = "Kiến thức"
                    binding.tvPostTypeBadge.setBackgroundResource(
                        R.drawable.bg_post_type_knowledge
                    )
                    binding.tvPostTypeBadge.setTextColor(
                        ContextCompat.getColor(binding.root.context, R.color.on_accent)
                    )
                }

                else -> {
                    binding.tvPostTypeBadge.isVisible = false
                }
            }

            // Subject tag
            val isDefaultSubject =
                subject == null ||
                        subject.name.contains("Chung", ignoreCase = true)

            if (!isDefaultSubject) {
                binding.tvPostSubjectTag.isVisible = true
                binding.tvPostSubjectTag.text = "📚 ${subject!!.name}"

                binding.tvPostSubjectTag.setOnClickListener {
                    onSubjectClick(subject.id)
                }
            } else {
                binding.tvPostSubjectTag.isVisible = false
                binding.tvPostSubjectTag.setOnClickListener(null)
            }

            // Title & Content
            binding.tvPostTitle.text = post.title
            binding.tvPostContent.text = post.content ?: ""
            binding.tvPostContent.isVisible = !post.content.isNullOrBlank()

            // Hashtags
            if (item.hashtags.isNotEmpty()) {
                binding.chipGroupPostHashtags.isVisible = true
                binding.chipGroupPostHashtags.removeAllViews()
                val context = binding.root.context
                val density = context.resources.displayMetrics.density
                item.hashtags.forEach { tag ->
                    val chip = com.google.android.material.chip.Chip(context).apply {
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
                            onHashtagClick?.invoke(tag)
                        }
                    }
                    binding.chipGroupPostHashtags.addView(chip)
                }
            } else {
                binding.chipGroupPostHashtags.isVisible = false
                binding.chipGroupPostHashtags.removeAllViews()
            }

            // Image Preview
            val imageFile = item.files.firstOrNull { file ->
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
                binding.cardPostImagePreview.isVisible = true

                PostImageLoader.show(
                    fragment = fragment,
                    view = binding.imgPostImagePreview,
                    url = imageFile.fileUrl
                )
            } else {
                binding.cardPostImagePreview.isVisible = false
            }

            // Attachments indicator
            if (item.files.isNotEmpty()) {
                binding.layoutPostFileBadge.isVisible = true
                binding.tvPostFileCount.text =
                    "${item.files.size} file / tài liệu đính kèm"
            } else {
                binding.layoutPostFileBadge.isVisible = false
            }

            // Avatar
            val avatarUrl = author?.avatarUrl
                ?: if (
                    !currentUserId.isNullOrBlank() &&
                    post.authorId == currentUserId
                ) {
                    currentUserProfile?.avatarUrl
                } else {
                    null
                }

            AvatarImageLoader.show(
                fragment = fragment,
                view = binding.imgPostAuthorAvatar,
                selection = AvatarSelection(AvatarMode.REMOTE),
                remoteUrl = avatarUrl
            )

            val authorClickListener = View.OnClickListener {
                val authorId = post.authorId.trim()

                if (authorId.isNotBlank()) {
                    onAuthorClick?.invoke(authorId)
                }
            }

            binding.tvPostAuthorName.setOnClickListener(authorClickListener)
            binding.imgPostAuthorAvatar.setOnClickListener(authorClickListener)

            // Owner options
            val activeUserId = currentUserId

            val isOwner = !activeUserId.isNullOrBlank() &&
                    !post.authorId.isNullOrBlank() &&
                    post.authorId.trim().equals(
                        activeUserId.trim(),
                        ignoreCase = true
                    )

            binding.btnPostMore.isVisible =
                isOwner || (!isOwner && onReportClick != null)

            binding.btnPostMore.setOnClickListener { view ->
                showPopupMenu(view, item, isOwner)
            }

            // Like: sử dụng dữ liệu thật từ PostDetail
            // Reactions: 5 cảm xúc
            val postId = post.id.orEmpty()

            binding.tvPostLikeCount.text = item.likeCount.toString()
            binding.tvPostCommentCount.text = item.commentCount.toString()

            updateReactionUi(item.currentUserReaction)

            binding.btnPostLike.isEnabled =
                postId.isNotBlank() && postId !in reactingPostIds

            binding.btnPostLike.setOnClickListener {
                if (postId.isNotBlank()) {
                    onReactionClick(postId, "like")
                }
            }

            binding.btnPostLike.setOnLongClickListener {
                if (postId.isNotBlank()) {
                    showReactionPicker(it, postId)
                }
                true
            }

// Hiển thị thống kê các cảm xúc
            val reactionEmojis = listOf(
                "like" to "👍",
                "love" to "❤️",
                "haha" to "😂",
                "sad" to "😢",
                "angry" to "😡"
            )

            val summaryText = reactionEmojis.mapNotNull { (type, emoji) ->
                val count = item.reactionCounts[type] ?: 0
                if (count > 0) "$emoji $count" else null
            }.joinToString("   ")

            binding.tvPostReactionSummary.isVisible =
                item.likeCount > 0 && summaryText.isNotBlank()

            binding.tvPostReactionSummary.text = summaryText

            binding.tvPostReactionSummary.setOnClickListener {
                if (postId.isNotBlank() && item.likeCount > 0) {
                    showReactionFilter(it, postId)
                }
            }

            binding.tvPostReactionSummary.setOnLongClickListener {
                if (postId.isNotBlank() && item.likeCount > 0) {
                    showReactionFilter(it, postId)
                }
                true
            }

            // Comment
            binding.btnPostComment.setOnClickListener {
                onPostClick(item)
            }

            // Bookmark
            val isSaved = item.isSavedByCurrentUser
            updateBookmarkUi(isSaved)

            binding.btnPostBookmark.setOnClickListener {
                onBookmarkClick(item)
            }

            // Share
            binding.btnPostShare.setOnClickListener {
                fragment.sharePost(item, authorName, currentUserId)
            }

            itemView.setOnClickListener {
                onPostClick(item)
            }
        }

        private fun showReactionPicker(
            anchor: View,
            postId: String
        ) {
            val popup = PopupMenu(anchor.context, anchor)

            popup.menu.add(0, 1, 0, "👍 Thích")
            popup.menu.add(0, 2, 1, "❤️ Yêu thích")
            popup.menu.add(0, 3, 2, "😂 Haha")
            popup.menu.add(0, 4, 3, "😢 Buồn")
            popup.menu.add(0, 5, 4, "😡 Phẫn nộ")

            popup.setOnMenuItemClickListener { menuItem ->
                val reactionType = when (menuItem.itemId) {
                    1 -> "like"
                    2 -> "love"
                    3 -> "haha"
                    4 -> "sad"
                    5 -> "angry"
                    else -> return@setOnMenuItemClickListener false
                }

                onReactionClick(postId, reactionType)
                true
            }

            popup.show()
        }


        private fun updateReactionUi(reactionType: String?) {
            val context = binding.root.context

            val (emoji, label) = when (reactionType) {
                "love" -> "❤️" to "Yêu thích"
                "haha" -> "😂" to "Haha"
                "sad" -> "😢" to "Buồn"
                "angry" -> "😡" to "Phẫn nộ"
                else -> "👍" to "Thích"
            }

            val isReacted = reactionType != null

            // Hiển thị emoji tương ứng với cảm xúc đã chọn.
            binding.imgPostLikeIcon.visibility = View.GONE
            binding.tvPostLikeLabel.text = "$emoji $label"

            val color = ContextCompat.getColor(
                context,
                if (isReacted) R.color.primary else R.color.text_secondary
            )

            binding.tvPostLikeLabel.setTextColor(color)
            binding.tvPostLikeCount.setTextColor(color)

            binding.tvPostLikeLabel.setTypeface(
                null,
                if (isReacted) Typeface.BOLD else Typeface.NORMAL
            )

            binding.tvPostLikeCount.setTypeface(
                null,
                if (isReacted) Typeface.BOLD else Typeface.NORMAL
            )
        }


        private fun showReactionFilter(
            anchor: View,
            postId: String
        ) {
            val popup = PopupMenu(anchor.context, anchor)

            popup.menu.add(0, 0, 0, "Tất cả cảm xúc")
            popup.menu.add(0, 1, 1, "👍 Thích")
            popup.menu.add(0, 2, 2, "❤️ Yêu thích")
            popup.menu.add(0, 3, 3, "😂 Haha")
            popup.menu.add(0, 4, 4, "😢 Buồn")
            popup.menu.add(0, 5, 5, "😡 Phẫn nộ")

            popup.setOnMenuItemClickListener { menuItem ->
                val reactionType = when (menuItem.itemId) {
                    0 -> null
                    1 -> "like"
                    2 -> "love"
                    3 -> "haha"
                    4 -> "sad"
                    5 -> "angry"
                    else -> return@setOnMenuItemClickListener false
                }

                onReactorsClick(postId, reactionType)
                true
            }

            popup.show()
        }

        private fun updateBookmarkUi(isSaved: Boolean) {
            val context = fragment.requireContext()
            if (isSaved) {
                binding.imgPostBookmarkIcon.setImageResource(R.drawable.ic_bookmark_filled)
                binding.imgPostBookmarkIcon.setColorFilter(
                    ContextCompat.getColor(context, R.color.primary)
                )
                binding.tvPostBookmarkLabel.setTextColor(
                    ContextCompat.getColor(context, R.color.primary)
                )
                binding.tvPostBookmarkLabel.text = "Đã lưu"
            } else {
                binding.imgPostBookmarkIcon.setImageResource(R.drawable.ic_bookmark_outline)
                binding.imgPostBookmarkIcon.setColorFilter(
                    ContextCompat.getColor(context, R.color.text_secondary)
                )
                binding.tvPostBookmarkLabel.setTextColor(
                    ContextCompat.getColor(context, R.color.text_secondary)
                )
                binding.tvPostBookmarkLabel.text = "Lưu"
            }
        }

        private fun updateLikeUi(isLiked: Boolean) {
            val context = fragment.requireContext()

            if (isLiked) {
                binding.imgPostLikeIcon.setImageResource(
                    R.drawable.ic_thumb_up
                )

                binding.imgPostLikeIcon.setColorFilter(
                    ContextCompat.getColor(
                        context,
                        R.color.primary
                    )
                )

                binding.tvPostLikeLabel.setTextColor(
                    ContextCompat.getColor(
                        context,
                        R.color.primary
                    )
                )

                binding.tvPostLikeCount.setTextColor(
                    ContextCompat.getColor(
                        context,
                        R.color.primary
                    )
                )

                binding.tvPostLikeLabel.setTypeface(
                    null,
                    Typeface.BOLD
                )

                binding.tvPostLikeCount.setTypeface(
                    null,
                    Typeface.BOLD
                )
            } else {
                binding.imgPostLikeIcon.setImageResource(
                    R.drawable.ic_thumb_up_outline
                )

                binding.imgPostLikeIcon.setColorFilter(
                    ContextCompat.getColor(
                        context,
                        R.color.text_secondary
                    )
                )

                binding.tvPostLikeLabel.setTextColor(
                    ContextCompat.getColor(
                        context,
                        R.color.text_secondary
                    )
                )

                binding.tvPostLikeCount.setTextColor(
                    ContextCompat.getColor(
                        context,
                        R.color.text_secondary
                    )
                )

                binding.tvPostLikeLabel.setTypeface(
                    null,
                    Typeface.NORMAL
                )

                binding.tvPostLikeCount.setTypeface(
                    null,
                    Typeface.NORMAL
                )
            }
        }

        private fun showPopupMenu(
            view: View,
            item: PostDetail,
            isOwner: Boolean
        ) {
            val popup = PopupMenu(view.context, view)

            if (isOwner) {
                popup.menu.add(0, 1, 0, "Chỉnh sửa bài viết")
                popup.menu.add(0, 2, 1, "Xóa bài viết")
            } else {
                if (onReportClick != null) {
                    popup.menu.add(0, 3, 0, "Báo cáo bài viết")
                }
            }

            popup.setOnMenuItemClickListener { menuItem ->
                when (menuItem.itemId) {
                    1 -> {
                        onEditClick(item)
                        true
                    }
                    2 -> {
                        onDeleteClick(item)
                        true
                    }
                    3 -> {
                        onReportClick?.invoke(item)
                        true
                    }
                    else -> false
                }
            }

            popup.show()
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<PostDetail>() {
        override fun areItemsTheSame(oldItem: PostDetail, newItem: PostDetail) =
            oldItem.post.id == newItem.post.id

        override fun areContentsTheSame(oldItem: PostDetail, newItem: PostDetail) =
            oldItem == newItem
    }
}
