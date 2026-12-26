package com.doan.studyhub.admin.ui.posts

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import android.view.LayoutInflater
import android.widget.ImageView
import android.widget.Toast
import androidx.core.view.isVisible
import com.bumptech.glide.Glide
import com.doan.studyhub.admin.R
import com.doan.studyhub.admin.databinding.DialogAdminPostDetailBinding
import com.doan.studyhub.admin.databinding.ItemAdminPostCommentBinding
import com.doan.studyhub.admin.databinding.ItemAdminPostFileBinding
import com.doan.studyhub.admin.ui.common.AdminDisplay
import com.doan.studyhub.core.data.model.AdminPost
import com.doan.studyhub.core.data.model.PostTypeUtils
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Chi tiết một bài viết: nội dung, ảnh, tài liệu đính kèm và bình luận. */
class PostDetailSheet(
    private val context: Context,
    private val post: AdminPost,
    private val detail: JsonObject
) {
    private val inflater = LayoutInflater.from(context)
    private val binding = DialogAdminPostDetailBinding.inflate(inflater)

    private class Attachment(val name: String, val url: String, val type: String, val size: Long?) {
        val isImage: Boolean
            get() = type.startsWith("image/") ||
                IMAGE_EXTENSIONS.any { name.endsWith(it, ignoreCase = true) }
    }

    fun show() {
        bindPost()
        bindFiles()
        bindComments()

        val dialog = BottomSheetDialog(context)
        binding.btnDetailClose.setOnClickListener { dialog.dismiss() }
        dialog.setContentView(binding.root)
        dialog.behavior.skipCollapsed = true
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.show()
    }

    private fun bindPost() = with(binding) {
        val author = detail["author"] as? JsonObject
        val username = author.text("username") ?: post.authorUsername

        AdminDisplay.loadAvatar(ivDetailAvatar, author.text("avatar_url") ?: post.authorAvatarUrl)
        tvDetailAuthor.text =
            author.text("display_name") ?: post.authorDisplayName ?: username ?: "Không rõ"
        tvDetailUsername.text = username?.let { "@$it" }.orEmpty()
        tvDetailUsername.isVisible = username != null
        tvDetailEmail.text = author.text("email") ?: post.authorEmail ?: "Không có email"

        val rawPost = detail["post"] as? JsonObject
        val (category, visibility) = PostTypeUtils.parse(rawPost.text("type") ?: post.postType)
        val date = AdminDisplay.dateTime(rawPost.text("created_at") ?: post.createdAt)
        tvDetailTypeDate.text =
            listOfNotNull(categoryLabel(category), visibilityLabel(visibility), date).joinToString(" · ")

        tvDetailTitle.text = post.title.ifBlank { "(Không có tiêu đề)" }
        tvDetailContent.text = post.content?.takeIf { it.isNotBlank() } ?: "Không có nội dung"
        tvDetailSubject.text =
            (detail["subject"] as? JsonObject).text("name") ?: post.subjectName ?: "Không phân loại"

        tvDetailLikes.text = "${detail.text("like_count") ?: post.likeCount} lượt thích"
        tvDetailCommentsCount.text = "${detail.text("comment_count") ?: post.commentCount} bình luận"
    }

    private fun bindFiles() {
        val files = (detail["files"] as? JsonArray).orEmpty().mapNotNull { element ->
            val file = element as? JsonObject
            val url = file.text("file_url") ?: return@mapNotNull null
            Attachment(
                name = file.text("file_name") ?: "Tệp đính kèm",
                url = url,
                type = file.text("file_type").orEmpty(),
                size = file.text("file_size")?.toLongOrNull()
            )
        }

        binding.tvDetailFilesCount.text = "${files.size} tệp"
        binding.tvDetailNoFiles.isVisible = files.isEmpty()

        files.filter { it.isImage }.forEach(::addImage)
        files.forEach(::addFile)
    }

    private fun addImage(file: Attachment) {
        val view = inflater.inflate(
            R.layout.item_admin_post_image, binding.layoutDetailImages, false
        ) as ImageView
        view.contentDescription = file.name
        // Vừa bề ngang, giữ nguyên tỉ lệ; chặn chiều cao để ảnh quá dài vẫn vẽ được.
        Glide.with(view)
            .load(file.url)
            .override(context.resources.displayMetrics.widthPixels, MAX_IMAGE_HEIGHT_PX)
            .fitCenter()
            .into(view)
        view.setOnClickListener { open(file.url) }
        binding.layoutDetailImages.addView(view)
    }

    private fun addFile(file: Attachment) {
        val row = ItemAdminPostFileBinding.inflate(inflater, binding.layoutDetailFiles, true)
        row.ivFileIcon.setImageResource(if (file.isImage) R.drawable.ic_image else R.drawable.ic_assignment)
        row.tvFileName.text = file.name
        row.tvFileInfo.text = listOfNotNull(
            if (file.isImage) "Ảnh" else file.name.substringAfterLast('.', "Tài liệu").uppercase(),
            file.size?.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) }
        ).joinToString(" · ")
        row.btnFileOpen.setOnClickListener { open(file.url) }
    }

    private fun bindComments() {
        val comments = (detail["comments"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        binding.tvDetailNoComments.isVisible = comments.isEmpty()

        comments.take(MAX_COMMENTS).forEach { item ->
            // Server trả về {comment, author, reaction_count}.
            val comment = item["comment"] as? JsonObject
            val author = item["author"] as? JsonObject
            val row = ItemAdminPostCommentBinding.inflate(inflater, binding.layoutDetailComments, true)
            AdminDisplay.loadAvatar(row.ivCommentAvatar, author.text("avatar_url"))
            row.tvCommentAuthor.text =
                author.text("display_name") ?: author.text("username") ?: "Người dùng"
            row.tvCommentContent.text = comment.text("content") ?: "(Không có nội dung)"
            row.tvCommentInfo.text = listOfNotNull(
                comment.text("created_at")?.let(AdminDisplay::dateTime),
                "${item.text("reaction_count") ?: "0"} cảm xúc"
            ).joinToString(" · ")
        }

        val hidden = comments.size - MAX_COMMENTS
        if (hidden > 0) {
            binding.tvDetailNoComments.isVisible = true
            binding.tvDetailNoComments.text = "Hiện $MAX_COMMENTS bình luận đầu, còn $hidden bình luận khác"
        }
    }

    private fun open(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Không có ứng dụng để mở tệp này.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun categoryLabel(category: String): String? = when (category) {
        PostTypeUtils.CATEGORY_KNOWLEDGE -> "Kiến thức"
        PostTypeUtils.CATEGORY_QUESTION -> "Hỏi đáp"
        PostTypeUtils.CATEGORY_DOCUMENT -> "Tài liệu"
        else -> null
    }

    private fun visibilityLabel(visibility: String): String = when (visibility) {
        PostTypeUtils.VISIBILITY_FRIENDS -> "Bạn bè"
        PostTypeUtils.VISIBILITY_PRIVATE -> "Chỉ mình tôi"
        else -> "Công khai"
    }

    private fun JsonObject?.text(key: String): String? =
        (this?.get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private companion object {
        const val MAX_COMMENTS = 30
        const val MAX_IMAGE_HEIGHT_PX = 4096
        val IMAGE_EXTENSIONS = listOf(".png", ".jpg", ".jpeg", ".webp", ".gif")
    }
}
