package com.doan.studyhub.user.ui.chat

import android.graphics.Color
import android.graphics.Typeface
import android.text.util.Linkify
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.text.util.LinkifyCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.doan.studyhub.core.data.model.ChatMessage
import com.doan.studyhub.core.data.model.MessageSender
import com.doan.studyhub.user.R
import com.doan.studyhub.user.databinding.ItemChatTimeSeparatorBinding
import com.doan.studyhub.user.databinding.ItemMessageReceivedBinding
import com.doan.studyhub.user.databinding.ItemMessageSentBinding
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DocumentInfo(
    val name: String,
    val sizeText: String,
    val extension: String
)

/**
 * Messenger-style list: bubbles grouped in runs plus time separators ([buildChatItems]).
 * Supports image, document, link previews, edit/recall indicators, search highlights, and multi-select.
 */
class MessageAdapter(
    private val onImageClick: (String) -> Unit = {},
    private val onDocumentClick: (url: String, fileName: String) -> Unit = { _, _ -> },
    private val onLinkClick: (String) -> Unit = {},
    private val onRetryClick: (ChatMessage) -> Unit = {},
    private val onMessageLongClick: (ChatMessage) -> Unit = {},
    private val onMessageSelectToggle: (ChatMessage) -> Unit = {}
) : ListAdapter<ChatItem, RecyclerView.ViewHolder>(DiffCallback) {

    private var senders: Map<String, MessageSender> = emptyMap()
    private var fallbackSender: MessageSender? = null
    private var selectionMode: Boolean = false
    private var selectedIds: Set<String> = emptySet()
    private var searchMatchIds: Set<String> = emptySet()
    private var activeSearchId: String? = null

    fun updateSenders(senders: Map<String, MessageSender>, fallback: MessageSender?) {
        if (this.senders == senders && this.fallbackSender == fallback) return
        this.senders = senders
        this.fallbackSender = fallback
        if (itemCount > 0) notifyItemRangeChanged(0, itemCount)
    }

    fun updateUiHighlights(
        selectionMode: Boolean,
        selectedIds: Set<String>,
        searchMatchIds: Set<String>,
        activeSearchId: String?
    ) {
        if (this.selectionMode == selectionMode &&
            this.selectedIds == selectedIds &&
            this.searchMatchIds == searchMatchIds &&
            this.activeSearchId == activeSearchId
        ) return
        this.selectionMode = selectionMode
        this.selectedIds = selectedIds
        this.searchMatchIds = searchMatchIds
        this.activeSearchId = activeSearchId
        if (itemCount > 0) notifyItemRangeChanged(0, itemCount)
    }

    fun indexOfMessage(messageId: String): Int {
        for (i in 0 until itemCount) {
            val item = getItem(i)
            if (item is ChatItem.Bubble && item.message.id == messageId) return i
        }
        return -1
    }

    override fun getItemViewType(position: Int): Int = when (val item = getItem(position)) {
        is ChatItem.TimeSeparator -> VIEW_TIME
        is ChatItem.Bubble -> if (item.isMine) VIEW_SENT else VIEW_RECEIVED
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_SENT -> SentViewHolder(ItemMessageSentBinding.inflate(inflater, parent, false))
            VIEW_RECEIVED -> ReceivedViewHolder(ItemMessageReceivedBinding.inflate(inflater, parent, false))
            else -> SeparatorViewHolder(ItemChatTimeSeparatorBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is ChatItem.TimeSeparator -> (holder as SeparatorViewHolder).bind(item)
            is ChatItem.Bubble -> if (holder is SentViewHolder) holder.bind(item) else (holder as ReceivedViewHolder).bind(item)
        }
    }

    inner class SeparatorViewHolder(private val binding: ItemChatTimeSeparatorBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: ChatItem.TimeSeparator) {
            binding.tvSeparator.text = formatSeparator(item.epochMillis)
        }
    }

    inner class SentViewHolder(private val binding: ItemMessageSentBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: ChatItem.Bubble) {
            val message = item.message
            bindContent(
                message = message,
                isMine = true,
                tvMessage = binding.tvMessage,
                ivImage = binding.ivMessageImage,
                layoutDocument = binding.layoutDocument,
                tvDocName = binding.tvDocName,
                tvDocSize = binding.tvDocSize,
                layoutLinkCard = binding.layoutLinkCard,
                tvLinkTitle = binding.tvLinkTitle,
                tvLinkUrl = binding.tvLinkUrl
            )
            styleBubble(binding.bubbleContainer, binding.tvTime, item)
            binding.root.updatePadding(top = topPadding(binding.root, item.position))

            bindTimeAndHighlights(
                root = binding.root,
                bubble = binding.bubbleContainer,
                tvTime = binding.tvTime,
                ivSelect = binding.ivSelectIndicator,
                item = item
            )

            val status = binding.ivStatus
            status.visibility = if (item.showStatus && !message.isRecalled) View.VISIBLE else View.INVISIBLE
            status.setOnClickListener(null)
            status.isClickable = false
            when (message.status) {
                "sending" -> {
                    status.setImageResource(R.drawable.ic_message_sending)
                    status.contentDescription = status.context.getString(R.string.chat_status_sending)
                }
                "failed" -> {
                    status.setImageResource(R.drawable.ic_message_failed)
                    status.contentDescription = status.context.getString(R.string.chat_status_failed)
                    status.setOnClickListener { onRetryClick(message) }
                }
                "read", "seen" -> {
                    status.setImageResource(R.drawable.ic_message_read_circle)
                    status.contentDescription = status.context.getString(R.string.chat_status_read)
                }
                else -> {
                    status.setImageResource(R.drawable.ic_message_sent_circle)
                    status.contentDescription = status.context.getString(R.string.chat_status_sent)
                }
            }
        }
    }

    inner class ReceivedViewHolder(private val binding: ItemMessageReceivedBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: ChatItem.Bubble) {
            val message = item.message
            val sender = senders[message.senderId] ?: fallbackSender
            val context = binding.root.context
            val name = sender?.displayName?.takeIf { it.isNotBlank() } ?: context.getString(R.string.chat_sender_fallback)

            bindContent(
                message = message,
                isMine = false,
                tvMessage = binding.tvMessage,
                ivImage = binding.ivMessageImage,
                layoutDocument = binding.layoutDocument,
                tvDocName = binding.tvDocName,
                tvDocSize = binding.tvDocSize,
                layoutLinkCard = binding.layoutLinkCard,
                tvLinkTitle = binding.tvLinkTitle,
                tvLinkUrl = binding.tvLinkUrl
            )
            styleBubble(binding.bubbleContainer, binding.tvTime, item)
            binding.root.updatePadding(top = topPadding(binding.root, item.position))

            bindTimeAndHighlights(
                root = binding.root,
                bubble = binding.bubbleContainer,
                tvTime = binding.tvTime,
                ivSelect = binding.ivSelectIndicator,
                item = item
            )

            binding.tvSenderName.isVisible = item.showSenderName
            binding.tvSenderName.text = name

            binding.ivAvatar.visibility = if (item.showAvatar) View.VISIBLE else View.INVISIBLE
            if (item.showAvatar) {
                binding.ivAvatar.contentDescription = context.getString(R.string.chat_avatar_of, name)
                val initials = InitialsAvatarDrawable(name)
                if (sender?.avatarUrl.isNullOrBlank()) {
                    Glide.with(binding.ivAvatar).clear(binding.ivAvatar)
                    binding.ivAvatar.setImageDrawable(initials)
                } else {
                    Glide.with(binding.ivAvatar).load(sender?.avatarUrl).circleCrop()
                        .placeholder(initials).error(initials).into(binding.ivAvatar)
                }
            } else {
                binding.ivAvatar.contentDescription = null
            }
        }
    }

    /** Images stand on their own; every other message sits inside a filled bubble. */
    private fun styleBubble(bubble: View, tvTime: TextView, item: ChatItem.Bubble) {
        val context = bubble.context
        val density = context.resources.displayMetrics.density
        val bare = isImageMessage(item.message)
        bubble.background = if (bare) null else BubbleShapes.background(context, item.isMine, item.position)
        val horizontal = if (bare) 0 else (13 * density).toInt()
        val vertical = if (bare) 0 else (9 * density).toInt()
        bubble.setPadding(horizontal, vertical, horizontal, vertical)
        tvTime.setTextColor(
            if (item.isMine && !bare) SENT_TIME_COLOR else ContextCompat.getColor(context, R.color.text_muted)
        )
    }

    private fun isImageMessage(message: ChatMessage): Boolean =
        !message.isRecalled && message.type == "image" && !message.fileUrl.isNullOrBlank()

    /** Scales the whole picture into the box, so tall and wide images are never cropped. */
    private fun loadImage(view: ImageView, url: String?) {
        val density = view.resources.displayMetrics.density
        Glide.with(view)
            .load(url)
            .override((MAX_IMAGE_WIDTH_DP * density).toInt(), (MAX_IMAGE_HEIGHT_DP * density).toInt())
            .fitCenter()
            .placeholder(R.drawable.bg_chat_image_placeholder)
            .error(R.drawable.bg_chat_image_placeholder)
            .into(view)
    }

    private fun bindTimeAndHighlights(
        root: View,
        bubble: View,
        tvTime: TextView,
        ivSelect: ImageView,
        item: ChatItem.Bubble
    ) {
        val message = item.message
        val context = root.context
        val showEdited = message.isEdited && !message.isRecalled
        tvTime.isVisible = item.showTime || showEdited
        val timeText = formatTime(message.createdAt)
        tvTime.text = if (showEdited) {
            listOf(timeText, context.getString(R.string.chat_edited_tag)).filter { it.isNotBlank() }.joinToString(" · ")
        } else {
            timeText
        }

        val id = message.id
        val selectable = id != null && !id.startsWith("temp_")
        ivSelect.isVisible = selectionMode && selectable
        val isSelected = id != null && id in selectedIds
        ivSelect.setImageResource(
            if (isSelected) R.drawable.ic_check_circle else R.drawable.ic_message_sent_circle
        )

        val bgColor = when {
            id != null && id == activeSearchId -> 0x33F6C453
            id != null && id in searchMatchIds -> 0x1AF6C453
            selectionMode && isSelected -> 0x1A1F4D43
            else -> Color.TRANSPARENT
        }
        root.setBackgroundColor(bgColor)

        val clickHandler = View.OnClickListener {
            if (selectionMode) {
                onMessageSelectToggle(message)
            }
        }
        val longClickHandler = View.OnLongClickListener {
            if (!selectionMode) {
                onMessageLongClick(message)
            } else {
                onMessageSelectToggle(message)
            }
            true
        }
        root.setOnClickListener(clickHandler)
        bubble.setOnClickListener(clickHandler)
        root.setOnLongClickListener(longClickHandler)
        bubble.setOnLongClickListener(longClickHandler)
    }

    private fun topPadding(root: View, position: RunPosition): Int {
        val dp = root.resources.displayMetrics.density
        return ((if (position == RunPosition.FIRST || position == RunPosition.SINGLE) 6 else 1) * dp).toInt()
    }

    private fun bindContent(
        message: ChatMessage,
        isMine: Boolean,
        tvMessage: TextView,
        ivImage: ImageView,
        layoutDocument: View,
        tvDocName: TextView,
        tvDocSize: TextView,
        layoutLinkCard: View,
        tvLinkTitle: TextView,
        tvLinkUrl: TextView
    ) {
        val context = tvMessage.context

        // Recalled message overrides all attachments cleanly.
        if (message.isRecalled) {
            tvMessage.isVisible = true
            ivImage.isVisible = false
            layoutDocument.isVisible = false
            layoutLinkCard.isVisible = false
            tvMessage.movementMethod = null
            tvMessage.text = context.getString(R.string.chat_recalled_text)
            tvMessage.setTypeface(null, Typeface.ITALIC)
            tvMessage.setTextColor(
                ContextCompat.getColor(context, if (isMine) R.color.on_primary else R.color.text_muted)
            )
            tvMessage.alpha = if (isMine) 0.78f else 1f
            return
        }

        tvMessage.setTypeface(null, Typeface.NORMAL)
        tvMessage.alpha = 1f
        tvMessage.setTextColor(
            ContextCompat.getColor(context, if (isMine) R.color.on_primary else R.color.text_primary)
        )

        val isImage = isImageMessage(message)
        val isDocument = (message.type == "document" || message.type == "file") && !message.fileUrl.isNullOrBlank()
        val isLinkMessage = message.type == "link" && !message.fileUrl.isNullOrBlank()
        val embeddedUrl = if (!isImage && !isDocument && !isLinkMessage) extractFirstUrl(message.content) else null
        val linkUrl = when {
            isLinkMessage -> normalizeChatUrl(message.fileUrl) ?: message.fileUrl!!
            embeddedUrl != null -> embeddedUrl
            else -> null
        }

        val showText = isLinkMessage.not() && !isImage && !isDocument
        tvMessage.isVisible = showText
        ivImage.isVisible = isImage
        layoutDocument.isVisible = isDocument
        layoutLinkCard.isVisible = linkUrl != null

        if (showText) {
            tvMessage.text = message.content ?: ""
            if (!selectionMode) {
                LinkifyCompat.addLinks(tvMessage, Linkify.WEB_URLS)
                tvMessage.linksClickable = true
            } else {
                tvMessage.movementMethod = null
            }
            tvMessage.setOnLongClickListener {
                if (!selectionMode) onMessageLongClick(message) else onMessageSelectToggle(message)
                true
            }
        }

        if (isImage) {
            loadImage(ivImage, message.fileUrl)
            ivImage.setOnClickListener {
                if (selectionMode) onMessageSelectToggle(message) else message.fileUrl?.let(onImageClick)
            }
            ivImage.setOnLongClickListener {
                if (!selectionMode) onMessageLongClick(message) else onMessageSelectToggle(message)
                true
            }
        }

        if (isDocument) {
            val doc = parseDocumentInfo(message.content)
            tvDocName.text = doc.name
            tvDocSize.text = doc.sizeText
            layoutDocument.setOnClickListener {
                if (selectionMode) onMessageSelectToggle(message) else message.fileUrl?.let { url -> onDocumentClick(url, doc.name) }
            }
            layoutDocument.setOnLongClickListener {
                if (!selectionMode) onMessageLongClick(message) else onMessageSelectToggle(message)
                true
            }
        }

        if (linkUrl != null) {
            val customTitle = if (isLinkMessage) message.content?.takeIf { it.isNotBlank() } else null
            tvLinkTitle.text = customTitle ?: extractDomain(linkUrl)
            tvLinkUrl.text = linkUrl
            layoutLinkCard.setOnClickListener {
                if (selectionMode) onMessageSelectToggle(message) else onLinkClick(linkUrl)
            }
            layoutLinkCard.setOnLongClickListener {
                if (!selectionMode) onMessageLongClick(message) else onMessageSelectToggle(message)
                true
            }
        }
    }

    private companion object {
        const val VIEW_SENT = 1
        const val VIEW_RECEIVED = 2
        const val VIEW_TIME = 3
        const val MAX_IMAGE_WIDTH_DP = 240
        const val MAX_IMAGE_HEIGHT_DP = 320
        const val SENT_TIME_COLOR = 0xD0FFFFFF.toInt()
    }

    private object DiffCallback : DiffUtil.ItemCallback<ChatItem>() {
        override fun areItemsTheSame(oldItem: ChatItem, newItem: ChatItem): Boolean = oldItem.key == newItem.key
        override fun areContentsTheSame(oldItem: ChatItem, newItem: ChatItem): Boolean = oldItem == newItem
    }
}

fun parseDocumentInfo(content: String?): DocumentInfo {
    if (content.isNullOrBlank()) {
        return DocumentInfo("Tài liệu đính kèm", "Tệp tài liệu", "FILE")
    }
    return if (content.contains("|")) {
        val parts = content.split("|", limit = 2)
        val name = parts.getOrNull(0)?.trim() ?: "Tài liệu"
        val size = parts.getOrNull(1)?.trim() ?: ""
        val ext = name.substringAfterLast(".", "").uppercase(Locale.ROOT)
        DocumentInfo(name, if (size.isNotBlank()) "$size • $ext" else ext, ext)
    } else {
        val ext = content.substringAfterLast(".", "").uppercase(Locale.ROOT)
        DocumentInfo(content, if (ext.isNotBlank()) ext else "FILE", ext)
    }
}

private fun formatTime(createdAt: String?): String {
    val millis = parseChatTime(createdAt) ?: return ""
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
}

/** Today shows only the time; other days also show the date. */
private fun formatSeparator(epochMillis: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = epochMillis }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) "HH:mm" else "HH:mm dd/MM/yyyy"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(epochMillis))
}
