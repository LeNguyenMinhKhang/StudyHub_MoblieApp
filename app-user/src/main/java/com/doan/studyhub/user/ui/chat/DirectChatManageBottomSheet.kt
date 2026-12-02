package com.doan.studyhub.user.ui.chat

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.doan.studyhub.core.data.model.ChatMessage
import com.doan.studyhub.user.R
import com.doan.studyhub.user.databinding.BottomSheetDirectChatManagerBinding
import com.doan.studyhub.user.databinding.ItemManageMessageBinding
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ManageFilter { ALL, IMAGES, DOCUMENTS, LINKS }

/**
 * Bottom-sheet manager for direct conversations: browse/search/filter all messages,
 * images, documents, and links, jump to or delete messages, or clear chat history.
 */
class DirectChatManageBottomSheet(
    private val context: Context,
    private val peerName: String,
    private val peerAvatar: String?,
    private val peerUserId: String?,
    private val isOnline: Boolean,
    private val lastSeenAt: String?,
    private val messagesProvider: () -> List<ChatMessage>,
    private val onOpenProfile: (String) -> Unit,
    private val onJumpToMessage: (ChatMessage) -> Unit,
    private val onOpenUrl: (String) -> Unit,
    private val onDeleteMessage: (ChatMessage) -> Unit,
    private val onClearHistory: () -> Unit
) {
    private var dialog: BottomSheetDialog? = null
    private var filter = ManageFilter.ALL
    private var searchQuery = ""
    private var adapter: ManageMessageAdapter? = null
    private var sheetBinding: BottomSheetDirectChatManagerBinding? = null

    fun show() {
        val b = BottomSheetDirectChatManagerBinding.inflate(LayoutInflater.from(context))
        sheetBinding = b
        val bs = BottomSheetDialog(context)
        dialog = bs
        bs.setContentView(b.root)

        b.tvManageName.text = peerName.ifBlank { context.getString(R.string.chat_default_title) }
        b.tvManageStatus.text = formatPresenceText(context, isOnline, lastSeenAt)
        b.viewManageOnlineDot.isVisible = isOnline
        val initials = InitialsAvatarDrawable(peerName)
        Glide.with(context).load(peerAvatar).circleCrop().placeholder(initials).error(initials).into(b.ivManageAvatar)

        b.btnViewProfile.isVisible = !peerUserId.isNullOrBlank()
        b.btnViewProfile.setOnClickListener {
            peerUserId?.let {
                bs.dismiss()
                onOpenProfile(it)
            }
        }

        adapter = ManageMessageAdapter(
            onItemClick = { msg ->
                bs.dismiss()
                val link = resolveMessageUrl(msg)
                when {
                    msg.type == "image" && !msg.fileUrl.isNullOrBlank() -> onOpenUrl(msg.fileUrl!!)
                    (msg.type == "document" || msg.type == "file") && !msg.fileUrl.isNullOrBlank() -> onOpenUrl(msg.fileUrl!!)
                    msg.type == "link" && link != null -> onOpenUrl(link)
                    else -> onJumpToMessage(msg)
                }
            },
            onDeleteClick = { msg ->
                onDeleteMessage(msg)
            }
        )
        b.rvManageMessages.layoutManager = LinearLayoutManager(context)
        b.rvManageMessages.adapter = adapter

        b.etManageSearch.doAfterTextChanged { text ->
            searchQuery = text?.toString().orEmpty()
            renderList()
        }

        b.chipGroupManageFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            filter = when (checkedIds.firstOrNull()) {
                R.id.chipImages -> ManageFilter.IMAGES
                R.id.chipDocuments -> ManageFilter.DOCUMENTS
                R.id.chipLinks -> ManageFilter.LINKS
                else -> ManageFilter.ALL
            }
            renderList()
        }

        b.btnClearHistory.setOnClickListener {
            bs.dismiss()
            onClearHistory()
        }

        bs.setOnDismissListener {
            sheetBinding = null
            adapter = null
            dialog = null
        }

        renderList()
        bs.show()
    }

    fun dismiss() {
        dialog?.dismiss()
    }

    fun renderList() {
        val b = sheetBinding ?: return
        val trimmed = searchQuery.trim()
        val filtered = messagesProvider()
            .asReversed()
            .filter { msg ->
                val id = msg.id
                if (id == null || id.startsWith("temp_") || msg.isRecalled) return@filter false
                val matchesCategory = when (filter) {
                    ManageFilter.ALL -> true
                    ManageFilter.IMAGES -> msg.type == "image" && !msg.fileUrl.isNullOrBlank()
                    ManageFilter.DOCUMENTS -> (msg.type == "document" || msg.type == "file") && !msg.fileUrl.isNullOrBlank()
                    ManageFilter.LINKS -> resolveMessageUrl(msg) != null
                }
                if (!matchesCategory) return@filter false
                if (trimmed.isBlank()) return@filter true
                msg.content?.contains(trimmed, ignoreCase = true) == true ||
                    msg.fileUrl?.contains(trimmed, ignoreCase = true) == true
            }

        adapter?.submitList(filtered)
        b.rvManageMessages.isVisible = filtered.isNotEmpty()
        b.tvManageEmpty.isVisible = filtered.isEmpty()
    }

    private class ManageMessageAdapter(
        private val onItemClick: (ChatMessage) -> Unit,
        private val onDeleteClick: (ChatMessage) -> Unit
    ) : ListAdapter<ChatMessage, ManageMessageAdapter.VH>(Diff) {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val binding = ItemManageMessageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(binding)
        }

        override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(getItem(position))

        inner class VH(private val binding: ItemManageMessageBinding) : RecyclerView.ViewHolder(binding.root) {
            fun bind(msg: ChatMessage) {
                val context = binding.root.context
                val time = formatShortTime(msg.createdAt)
                val url = resolveMessageUrl(msg)

                when {
                    msg.type == "image" && !msg.fileUrl.isNullOrBlank() -> {
                        binding.ivItemIcon.setPadding(0, 0, 0, 0)
                        binding.ivItemIcon.imageTintList = null
                        binding.ivItemIcon.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                        Glide.with(binding.ivItemIcon).load(msg.fileUrl).into(binding.ivItemIcon)
                        binding.tvItemTitle.text = "Hình ảnh"
                        binding.tvItemSubtitle.text = time
                    }
                    (msg.type == "document" || msg.type == "file") && !msg.fileUrl.isNullOrBlank() -> {
                        val doc = parseDocumentInfo(msg.content)
                        setIconRes(R.drawable.ic_file_document)
                        binding.tvItemTitle.text = doc.name
                        binding.tvItemSubtitle.text = listOf(doc.sizeText, time).filter { it.isNotBlank() }.joinToString(" • ")
                    }
                    msg.type == "link" || url != null -> {
                        val displayUrl = url ?: msg.fileUrl.orEmpty()
                        setIconRes(R.drawable.ic_link)
                        binding.tvItemTitle.text = if (msg.type == "link") {
                            msg.content?.takeIf { it.isNotBlank() } ?: extractDomain(displayUrl)
                        } else {
                            msg.content.orEmpty()
                        }
                        binding.tvItemSubtitle.text = listOf(displayUrl, time).filter { it.isNotBlank() }.joinToString(" • ")
                    }
                    else -> {
                        setIconRes(R.drawable.ic_chat)
                        binding.tvItemTitle.text = msg.content.orEmpty()
                        binding.tvItemSubtitle.text = time
                    }
                }

                binding.root.setOnClickListener { onItemClick(msg) }
                binding.btnDeleteItem.setOnClickListener { onDeleteClick(msg) }
            }

            private fun setIconRes(resId: Int) {
                val dp8 = (8 * binding.root.resources.displayMetrics.density).toInt()
                Glide.with(binding.ivItemIcon).clear(binding.ivItemIcon)
                binding.ivItemIcon.setPadding(dp8, dp8, dp8, dp8)
                binding.ivItemIcon.scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
                binding.ivItemIcon.setImageResource(resId)
                binding.ivItemIcon.imageTintList = android.content.res.ColorStateList.valueOf(
                    binding.root.context.getColor(R.color.primary)
                )
            }
        }

        private object Diff : DiffUtil.ItemCallback<ChatMessage>() {
            override fun areItemsTheSame(oldItem: ChatMessage, newItem: ChatMessage) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: ChatMessage, newItem: ChatMessage) = oldItem == newItem
        }
    }
}

private fun formatShortTime(createdAt: String?): String {
    val millis = parseChatTime(createdAt) ?: return ""
    return SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(millis))
}
