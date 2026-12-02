
package com.doan.studyhub.user.ui.chat

import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.doan.studyhub.core.data.model.ConversationSummary
import com.doan.studyhub.user.R
import com.doan.studyhub.user.databinding.ItemConversationBinding
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class ConversationAdapter(
    private val onItemClick: (ConversationSummary) -> Unit,
    private val onItemLongClick: (ConversationSummary) -> Unit = {}
) : ListAdapter<ConversationSummary, ConversationAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemConversationBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemConversationBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ConversationSummary) {
            // Tên cuộc hội thoại: cá nhân hoặc nhóm
            binding.tvDisplayName.text = item.title

            // Nội dung tin nhắn cuối
            val isRecalled = item.lastMessageType == "recalled"
            binding.tvLastMessage.text = when (item.lastMessageType) {
                "recalled" -> binding.root.context.getString(R.string.chat_recalled_text)
                "image" -> "[Hình ảnh]"
                "file", "document" -> "[Tài liệu đính kèm]"
                "link" -> "🔗 ${item.lastMessageContent?.takeIf { it.isNotBlank() } ?: binding.root.context.getString(R.string.chat_link_preview_label)}"
                else -> item.lastMessageContent ?: "Chưa có tin nhắn nào"
            }

            // Thời gian tin nhắn cuối
            binding.tvTime.text = formatRelativeTime(item.lastMessageAt)

            // Số tin nhắn chưa đọc & kiểu chữ
            val isUnread = item.unreadCount > 0
            binding.tvUnreadBadge.isVisible = isUnread

            if (isUnread) {
                binding.tvDisplayName.setTypeface(null, android.graphics.Typeface.BOLD)
                binding.tvLastMessage.setTypeface(null, android.graphics.Typeface.BOLD)
                binding.tvLastMessage.setTextColor(binding.root.context.getColor(R.color.text_primary))
                binding.tvUnreadBadge.text =
                    if (item.unreadCount > 99) "99+"
                    else item.unreadCount.toString()
            } else {
                binding.tvDisplayName.setTypeface(null, android.graphics.Typeface.NORMAL)
                binding.tvLastMessage.setTypeface(
                    null,
                    if (isRecalled) android.graphics.Typeface.ITALIC else android.graphics.Typeface.NORMAL
                )
                binding.tvLastMessage.setTextColor(
                    binding.root.context.getColor(if (isRecalled) R.color.text_muted else R.color.text_secondary)
                )
            }

            // Avatar cá nhân, hoặc chữ cái đầu của tên nhóm khi là hội thoại nhóm học tập
            val isGroup = item.studyGroupId != null
            binding.viewOnlineDot.isVisible = !isGroup && item.peerIsOnline

            val fallback = if (isGroup) InitialsAvatarDrawable(item.title) else binding.root.context.getDrawable(R.drawable.ic_person)
            Glide.with(binding.root)
                .load(item.avatarUrl)
                .circleCrop()
                .placeholder(fallback)
                .error(fallback)
                .into(binding.ivAvatar)

            binding.root.setOnClickListener {
                onItemClick(item)
            }
            binding.root.setOnLongClickListener {
                onItemLongClick(item)
                true
            }
        }

        private fun formatRelativeTime(createdAt: String?): String {
            if (createdAt.isNullOrBlank()) return ""

            return try {
                val parser = SimpleDateFormat(
                    "yyyy-MM-dd'T'HH:mm:ss",
                    Locale.US
                ).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }

                val millis = parser.parse(createdAt.take(19))?.time
                    ?: return ""

                DateUtils.getRelativeTimeSpanString(
                    millis,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS,
                    DateUtils.FORMAT_ABBREV_RELATIVE
                ).toString()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                ""
            }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<ConversationSummary>() {

        override fun areItemsTheSame(
            oldItem: ConversationSummary,
            newItem: ConversationSummary
        ): Boolean {
            return oldItem.conversationId == newItem.conversationId
        }

        override fun areContentsTheSame(
            oldItem: ConversationSummary,
            newItem: ConversationSummary
        ): Boolean {
            return oldItem == newItem
        }
    }
}
