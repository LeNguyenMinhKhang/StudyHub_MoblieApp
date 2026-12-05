package com.doan.studyhub.user.ui.chat

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.doan.studyhub.user.R
import com.doan.studyhub.user.databinding.FragmentChatBinding
import com.doan.studyhub.user.ui.group.GroupChatFragment
import com.doan.studyhub.user.ui.home.Home
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class Chat : Fragment() {

    private var _binding: FragmentChatBinding? = null
    private val binding get() = requireNotNull(_binding)

    private val viewModel: ChatViewModel by viewModels()
    private lateinit var adapter: ConversationAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentChatBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupListeners()
        observeState()
    }

    override fun onResume() {
        super.onResume()
        viewModel.loadConversations(isPullToRefresh = true)
    }

    private fun setupRecyclerView() {
        adapter = ConversationAdapter(
            onItemClick = { item ->
                // Hội thoại của nhóm học tập mở màn hình chat nhóm; còn lại là chat 1-1 theo conversationId.
                val detailFragment = if (item.studyGroupId != null) {
                    GroupChatFragment.newInstance(item.studyGroupId!!, item.title)
                } else {
                    DirectChatFragment.newInstance(
                        conversationId = item.conversationId,
                        targetUserId = item.peerUserId,
                        targetName = item.title,
                        targetAvatar = item.avatarUrl
                    )
                }

                val home = parentFragment as? Home
                home?.openDetail(detailFragment)
            },
            onItemLongClick = { item ->
                if (item.studyGroupId == null) {
                    confirmDeleteConversation(item.conversationId, item.title)
                }
            }
        )

        binding.rvConversations.layoutManager =
            LinearLayoutManager(requireContext())

        binding.rvConversations.adapter = adapter
    }

    private fun confirmDeleteConversation(conversationId: String, title: String) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.chat_delete_action)
            .setMessage(getString(R.string.chat_delete_conversation_confirm, title))
            .setNegativeButton(R.string.profile_cancel, null)
            .setPositiveButton(R.string.chat_delete_action) { _, _ ->
                viewModel.deleteDirectConversation(conversationId)
            }
            .show()
    }

    private fun setupListeners() {
        binding.swipeRefreshLayout.setOnRefreshListener {
            viewModel.loadConversations(isPullToRefresh = true)
        }

        binding.etSearchConversations.doAfterTextChanged { text ->
            val query = text?.toString().orEmpty()
            binding.btnClearConvSearch.isVisible = query.isNotEmpty()
            viewModel.setSearchQuery(query)
        }

        binding.btnClearConvSearch.setOnClickListener {
            binding.etSearchConversations.setText("")
        }
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    while (isActive) {
                        delay(PRESENCE_REFRESH_MS)
                        viewModel.loadConversations(isPullToRefresh = true)
                    }
                }
                viewModel.uiState.collect { state ->
                    binding.swipeRefreshLayout.isRefreshing = false

                    binding.progressBar.isVisible =
                        state.isLoading && adapter.itemCount == 0

                    val hasData = state.conversations.isNotEmpty()

                    binding.rvConversations.isVisible = hasData
                    binding.layoutEmptyState.isVisible = !state.isLoading && !hasData

                    if (!hasData && !state.isLoading) {
                        val isSearching = state.searchQuery.isNotBlank()
                        binding.tvEmptyTitle.text = if (isSearching) {
                            getString(R.string.chat_search_no_matches)
                        } else {
                            "Chưa có đoạn chat nào"
                        }
                        binding.tvEmptySubtitle.isVisible = !isSearching
                    }

                    adapter.submitList(state.conversations)

                    state.errorMessage?.let { msg ->
                        Toast.makeText(
                            requireContext(),
                            msg,
                            Toast.LENGTH_SHORT
                        ).show()

                        viewModel.clearErrorMessage()
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val PRESENCE_REFRESH_MS = 30_000L
    }
}
