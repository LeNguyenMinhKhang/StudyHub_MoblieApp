package com.doan.studyhub.user.ui.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bumptech.glide.Glide
import com.doan.studyhub.core.data.model.ChatMessage
import com.doan.studyhub.core.data.model.MessageSender
import com.doan.studyhub.user.R
import com.doan.studyhub.user.databinding.BottomSheetMessageActionsBinding
import com.doan.studyhub.user.databinding.DialogEditMessageBinding
import com.doan.studyhub.user.databinding.DialogSendLinkBinding
import com.doan.studyhub.user.databinding.FragmentConversationChatBinding
import com.doan.studyhub.user.ui.profile.ProfileFragment
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.launch

/** One-to-one friend chat with online presence, links, search, pinning, and message management. */
class DirectChatFragment : ConversationChatFragment() {

    private val viewModel: DirectChatViewModel by viewModels()
    override val chatViewModel: ConversationChatViewModel get() = viewModel
    override val isGroup = false
    override val emptyTextRes = R.string.chat_direct_empty

    private var conversationId: String? = null
    private var targetUserId: String? = null
    private var targetName: String? = null
    private var targetAvatar: String? = null
    private var lastHighlightRevision = 0L
    private var activeManageSheet: DirectChatManageBottomSheet? = null
    private var backCallback: OnBackPressedCallback? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            conversationId = it.getString(ARG_CONVERSATION_ID)
            targetUserId = it.getString(ARG_TARGET_USER_ID)
            targetName = it.getString(ARG_TARGET_NAME)
            targetAvatar = it.getString(ARG_TARGET_AVATAR)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val b = requireNotNull(binding)
        setupDirectFeatures(b)
        observeDirectState(b)
        registerBackInterceptor()
    }

    override fun setupHeader(b: FragmentConversationChatBinding) {
        b.tvHeaderName.text = targetName ?: getString(R.string.chat_default_title)
        b.tvHeaderStatus.text = getString(R.string.chat_peer_subtitle)
        val initials = InitialsAvatarDrawable(targetName ?: "")
        Glide.with(this).load(targetAvatar).circleCrop().placeholder(initials).error(initials).into(b.ivHeaderAvatar)

        b.btnSearchChat.isVisible = true
        b.btnInfo.isVisible = true
        b.btnInfo.contentDescription = getString(R.string.chat_manage_info)
        b.btnPickLink.isVisible = true
    }

    private fun setupDirectFeatures(b: FragmentConversationChatBinding) {
        b.btnSearchChat.setOnClickListener {
            viewModel.openSearch()
            b.etSearchMessages.requestFocus()
            showKeyboard(b.etSearchMessages)
        }
        b.btnCloseSearch.setOnClickListener {
            hideKeyboard(b.etSearchMessages)
            b.etSearchMessages.setText("")
            viewModel.closeSearch()
        }
        b.etSearchMessages.doAfterTextChanged { text ->
            viewModel.setSearchQuery(text?.toString().orEmpty())
        }
        b.btnSearchPrev.setOnClickListener { viewModel.prevSearchMatch() }
        b.btnSearchNext.setOnClickListener { viewModel.nextSearchMatch() }

        b.layoutPinnedMessage.setOnClickListener {
            val pinnedId = viewModel.directState.value.pinnedMessage?.id ?: return@setOnClickListener
            viewModel.jumpToMessage(pinnedId)
        }
        b.btnUnpinMessage.setOnClickListener { viewModel.unpinMessage() }

        b.btnCancelSelection.setOnClickListener { viewModel.exitSelectionMode() }
        b.btnDeleteSelected.setOnClickListener { confirmDeleteSelected() }

        b.btnInfo.setOnClickListener { showManageSheet() }
    }

    private fun observeDirectState(b: FragmentConversationChatBinding) {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.directState.collect { dState ->
                    // Header name / avatar / online presence
                    val resolvedName = dState.peerDisplayName?.takeIf { it.isNotBlank() } ?: targetName
                    val resolvedAvatar = dState.peerAvatarUrl ?: targetAvatar
                    if (!resolvedName.isNullOrBlank()) {
                        b.tvHeaderName.text = resolvedName
                    }
                    if (resolvedAvatar != null && resolvedAvatar != targetAvatar) {
                        targetAvatar = resolvedAvatar
                        val initials = InitialsAvatarDrawable(resolvedName.orEmpty())
                        Glide.with(this@DirectChatFragment).load(resolvedAvatar).circleCrop()
                            .placeholder(initials).error(initials).into(b.ivHeaderAvatar)
                    }

                    b.viewHeaderOnlineDot.isVisible = dState.peerIsOnline
                    if (dState.peerUserId != null) {
                        b.tvHeaderStatus.text = formatPresenceText(requireContext(), dState.peerIsOnline, dState.peerLastSeenAt)
                        b.tvHeaderStatus.setTextColor(
                            ContextCompat.getColor(
                                requireContext(),
                                if (dState.peerIsOnline) R.color.secondary_dark else R.color.text_muted
                            )
                        )
                    }

                    // Pinned banner
                    val pinned = dState.pinnedMessage
                    b.layoutPinnedMessage.isVisible = pinned != null && !dState.selectionMode
                    if (pinned != null) {
                        b.tvPinnedSnippet.text = messagePreviewSnippet(requireContext(), pinned)
                    }

                    // Search bar
                    b.layoutSearchBar.isVisible = dState.searchOpen
                    val total = dState.searchMatchIds.size
                    val currentDisplay = if (total > 0 && dState.activeMatchIndex >= 0) dState.activeMatchIndex + 1 else 0
                    b.tvSearchCount.text = if (dState.searchQuery.isBlank()) "" else "$currentDisplay/$total"
                    b.btnSearchPrev.isEnabled = total > 0
                    b.btnSearchNext.isEnabled = total > 0
                    b.btnSearchPrev.alpha = if (total > 0) 1f else 0.35f
                    b.btnSearchNext.alpha = if (total > 0) 1f else 0.35f

                    // Multi-select bar
                    b.layoutMultiSelectBar.isVisible = dState.selectionMode
                    b.tvSelectedCount.text = getString(R.string.chat_selected_count, dState.selectedIds.size)
                    b.btnDeleteSelected.isEnabled = dState.selectedIds.isNotEmpty()
                    b.btnDeleteSelected.alpha = if (dState.selectedIds.isNotEmpty()) 1f else 0.4f

                    backCallback?.isEnabled = dState.selectionMode || dState.searchOpen

                    // Update highlights & scroll when jumping to a message
                    messageAdapter?.updateUiHighlights(
                        selectionMode = dState.selectionMode,
                        selectedIds = dState.selectedIds,
                        searchMatchIds = dState.searchMatchIds.toSet(),
                        activeSearchId = dState.highlightedMessageId
                    )

                    if (dState.highlightRevision != lastHighlightRevision) {
                        lastHighlightRevision = dState.highlightRevision
                        dState.highlightedMessageId?.let(::scrollToMessageId)
                    }

                    dState.infoMessage?.let { msg ->
                        toast(msg)
                        viewModel.clearInfoMessage()
                    }
                }
            }
        }
    }

    private fun registerBackInterceptor() {
        val callback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                val dState = viewModel.directState.value
                when {
                    dState.selectionMode -> viewModel.exitSelectionMode()
                    dState.searchOpen -> {
                        binding?.etSearchMessages?.let {
                            hideKeyboard(it)
                            it.setText("")
                        }
                        viewModel.closeSearch()
                    }
                }
            }
        }
        backCallback = callback
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, callback)
    }

    override fun onState(b: FragmentConversationChatBinding, state: ConversationUiState) {
        activeManageSheet?.renderList()
    }

    override fun onPickLinkClick(b: FragmentConversationChatBinding) = showSendLinkDialog()

    override fun onMessageLongClick(message: ChatMessage) {
        val id = message.id
        if (id == null || id.startsWith("temp_")) return
        showMessageActionsSheet(message)
    }

    override fun onMessageSelectToggle(message: ChatMessage) {
        viewModel.toggleMessageSelection(message)
    }

    private fun showSendLinkDialog() {
        val dialogBinding = DialogSendLinkBinding.inflate(LayoutInflater.from(requireContext()))
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.chat_link_dialog_title)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.profile_cancel, null)
            .setPositiveButton(R.string.chat_send, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val rawUrl = dialogBinding.etLinkUrl.text?.toString().orEmpty()
                val normalized = normalizeChatUrl(rawUrl)
                if (normalized == null) {
                    dialogBinding.tilLinkUrl.error = getString(R.string.chat_link_invalid)
                    return@setOnClickListener
                }
                val title = dialogBinding.etLinkTitle.text?.toString()?.trim()?.takeIf { it.isNotBlank() }
                viewModel.sendLink(normalized, title)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showMessageActionsSheet(message: ChatMessage) {
        val b = BottomSheetMessageActionsBinding.inflate(LayoutInflater.from(requireContext()))
        val sheet = BottomSheetDialog(requireContext())
        sheet.setContentView(b.root)

        val currentUserId = viewModel.uiState.value.currentUserId
        val isMine = message.senderId == currentUserId
        val isRecalled = message.isRecalled
        val linkUrl = resolveMessageUrl(message)
        val canCopy = !isRecalled && (message.type == "text" || message.type == "link" || linkUrl != null)
        val canEdit = isMine && !isRecalled && (message.type == "text" || message.type == "link")
        val isPinned = viewModel.directState.value.pinnedMessage?.id == message.id

        b.tvActionPreview.text = messagePreviewSnippet(requireContext(), message)
        b.actionCopy.isVisible = canCopy
        b.actionOpenLink.isVisible = linkUrl != null
        b.actionPin.isVisible = !isRecalled
        b.tvActionPin.setText(if (isPinned) R.string.chat_unpin else R.string.chat_pin)
        b.actionEdit.isVisible = canEdit
        b.actionRecall.isVisible = isMine && !isRecalled
        b.actionSelectMultiple.isVisible = true
        b.actionDeleteForMe.isVisible = true

        b.actionCopy.setOnClickListener {
            val textToCopy = when {
                message.type == "link" -> linkUrl ?: message.content.orEmpty()
                else -> message.content.orEmpty()
            }
            copyToClipboard(textToCopy)
            sheet.dismiss()
        }
        b.actionOpenLink.setOnClickListener {
            sheet.dismiss()
            linkUrl?.let(::openUrl)
        }
        b.actionPin.setOnClickListener {
            sheet.dismiss()
            viewModel.togglePinMessage(message)
        }
        b.actionEdit.setOnClickListener {
            sheet.dismiss()
            showEditMessageDialog(message)
        }
        b.actionSelectMultiple.setOnClickListener {
            sheet.dismiss()
            viewModel.enterSelectionMode(message.id)
        }
        b.actionRecall.setOnClickListener {
            sheet.dismiss()
            confirmRecall(message)
        }
        b.actionDeleteForMe.setOnClickListener {
            sheet.dismiss()
            confirmDeleteSingle(message)
        }

        sheet.show()
    }

    private fun showEditMessageDialog(message: ChatMessage) {
        val dialogBinding = DialogEditMessageBinding.inflate(LayoutInflater.from(requireContext()))
        dialogBinding.etEditMessage.setText(message.content.orEmpty())
        dialogBinding.etEditMessage.setSelection(dialogBinding.etEditMessage.text?.length ?: 0)

        AlertDialog.Builder(requireContext())
            .setTitle(R.string.chat_edit)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.profile_cancel, null)
            .setPositiveButton(R.string.chat_save_action) { _, _ ->
                val newText = dialogBinding.etEditMessage.text?.toString().orEmpty()
                viewModel.editMessage(message, newText)
            }
            .show()
    }

    private fun confirmRecall(message: ChatMessage) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.chat_recall)
            .setMessage(R.string.chat_recall_confirm)
            .setNegativeButton(R.string.profile_cancel, null)
            .setPositiveButton(R.string.chat_recall) { _, _ ->
                viewModel.recallMessage(message)
            }
            .show()
    }

    private fun confirmDeleteSingle(message: ChatMessage) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.chat_delete_for_me)
            .setMessage(R.string.chat_delete_for_me_confirm)
            .setNegativeButton(R.string.profile_cancel, null)
            .setPositiveButton(R.string.chat_delete_action) { _, _ ->
                viewModel.deleteMessageForMe(message)
            }
            .show()
    }

    private fun confirmDeleteSelected() {
        val count = viewModel.directState.value.selectedIds.size
        if (count == 0) return
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.chat_delete_for_me)
            .setMessage(getString(R.string.chat_delete_selected_confirm, count))
            .setNegativeButton(R.string.profile_cancel, null)
            .setPositiveButton(R.string.chat_delete_action) { _, _ ->
                viewModel.deleteSelectedMessages()
            }
            .show()
    }

    private fun confirmClearHistory() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.chat_clear_history)
            .setMessage(R.string.chat_clear_history_confirm)
            .setNegativeButton(R.string.profile_cancel, null)
            .setPositiveButton(R.string.chat_delete_action) { _, _ ->
                viewModel.clearHistory()
            }
            .show()
    }

    private fun showManageSheet() {
        val dState = viewModel.directState.value
        val peerName = dState.peerDisplayName?.takeIf { it.isNotBlank() } ?: targetName.orEmpty()
        val peerAvatar = dState.peerAvatarUrl ?: targetAvatar
        val peerId = dState.peerUserId ?: targetUserId

        val sheet = DirectChatManageBottomSheet(
            context = requireContext(),
            peerName = peerName,
            peerAvatar = peerAvatar,
            peerUserId = peerId,
            isOnline = dState.peerIsOnline,
            lastSeenAt = dState.peerLastSeenAt,
            messagesProvider = { viewModel.uiState.value.messages },
            onOpenProfile = { uid -> home()?.openDetail(ProfileFragment.forUser(uid)) },
            onJumpToMessage = { msg -> msg.id?.let(viewModel::jumpToMessage) },
            onOpenUrl = { url -> openUrl(url) },
            onDeleteMessage = { msg -> confirmDeleteSingle(msg) },
            onClearHistory = { confirmClearHistory() }
        )
        activeManageSheet = sheet
        sheet.show()
    }

    private fun copyToClipboard(text: String) {
        if (text.isBlank()) return
        val cm = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("chat_message", text))
        toast(getString(R.string.chat_copied))
    }

    private fun showKeyboard(view: View) {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        view.post { imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT) }
    }

    private fun hideKeyboard(view: View) {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    override fun fallbackSender(): MessageSender {
        val dState = viewModel.directState.value
        val id = dState.peerUserId ?: targetUserId.orEmpty()
        val name = dState.peerDisplayName?.takeIf { it.isNotBlank() } ?: targetName.orEmpty()
        val avatar = dState.peerAvatarUrl ?: targetAvatar
        return MessageSender(id, name, avatar)
    }

    override fun startChat() = viewModel.initChat(conversationId, targetUserId)

    override fun onResume() {
        super.onResume()
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.refreshDirectDetails()
        }
    }

    override fun onDestroyView() {
        activeManageSheet?.dismiss()
        activeManageSheet = null
        backCallback = null
        lastHighlightRevision = 0L
        super.onDestroyView()
    }

    companion object {
        const val ARG_CONVERSATION_ID = "conversation_id"
        const val ARG_TARGET_USER_ID = "target_user_id"
        const val ARG_TARGET_NAME = "target_name"
        const val ARG_TARGET_AVATAR = "target_avatar"

        fun newInstance(
            conversationId: String? = null,
            targetUserId: String? = null,
            targetName: String? = null,
            targetAvatar: String? = null
        ): DirectChatFragment {
            return DirectChatFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_CONVERSATION_ID, conversationId)
                    putString(ARG_TARGET_USER_ID, targetUserId)
                    putString(ARG_TARGET_NAME, targetName)
                    putString(ARG_TARGET_AVATAR, targetAvatar)
                }
            }
        }
    }
}
