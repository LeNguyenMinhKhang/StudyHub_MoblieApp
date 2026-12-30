
package com.doan.studyhub.user.ui.feed

import com.doan.studyhub.user.ui.report.ReportDialogFragment
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.doan.studyhub.core.data.local.AvatarMode
import com.doan.studyhub.core.data.local.AvatarSelection
import com.doan.studyhub.user.R
import com.doan.studyhub.user.databinding.FragmentFeedBinding
import com.doan.studyhub.user.ui.auth.AuthViewModel
import com.doan.studyhub.user.ui.home.Home
import com.doan.studyhub.user.ui.post.PostAdapter
import com.doan.studyhub.user.ui.post.PostCreateFragment
import com.doan.studyhub.user.ui.post.PostDetailFragment
import com.doan.studyhub.user.ui.post.bindPostActions
import com.doan.studyhub.user.ui.profile.AvatarImageLoader
import com.doan.studyhub.user.ui.profile.ProfileFragment
import com.doan.studyhub.user.ui.subject.SubjectDetailFragment
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

class Feed : Fragment() {

    private var _binding: FragmentFeedBinding? = null
    private val binding get() = requireNotNull(_binding)

    private val authViewModel: AuthViewModel by activityViewModels()
    private val viewModel: FeedViewModel by viewModels()

    private lateinit var adapter: PostAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFeedBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupAdapter()
        setupSwipeRefresh()
        setupScrollListener()
        setupFilterButtons()
        setupEmptyStateActions()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.uiState.collect(::render) }
                launch {
                    authViewModel.uiState.collect { state ->
                        val profile = state.profile ?: return@collect

                        AvatarImageLoader.show(
                            fragment = this@Feed,
                            view = binding.imgFeedUserAvatar,
                            selection = AvatarSelection(AvatarMode.REMOTE),
                            remoteUrl = profile.avatarUrl
                        )
                    }
                }
            }
        }

        binding.cardCreatePostPrompt.setOnClickListener {
            openCreatePost()
        }

        viewModel.open()
    }

    private fun setupAdapter() {
        adapter = PostAdapter(
            fragment = this,

            onPostClick = { detail ->
                detail.post.id?.let { postId ->
                    parentFragmentManager.beginTransaction()
                        .replace(
                            R.id.containerMain,
                            PostDetailFragment.newInstance(postId)
                        )
                        .addToBackStack(null)
                        .commit()
                }
            },

            onSubjectClick = { subjectId ->
                parentFragmentManager.beginTransaction()
                    .replace(
                        R.id.containerMain,
                        SubjectDetailFragment.newInstance(subjectId)
                    )
                    .addToBackStack(null)
                    .commit()
            },

            onEditClick = { detail ->
                detail.post.id?.let { postId ->
                    parentFragmentManager.beginTransaction()
                        .replace(
                            R.id.containerMain,
                            PostCreateFragment.newInstance(postId)
                        )
                        .addToBackStack(null)
                        .commit()
                }
            },

            onDeleteClick = { detail ->
                detail.post.id?.let(viewModel.actions::delete)
            },

            onAuthorClick = { authorId ->
                (parentFragment as? Home)?.openDetail(
                    ProfileFragment.forUser(authorId)
                )
            },

            onReactionClick = viewModel.actions::react,
            onReactorsClick = viewModel.actions::loadReactors,
            onBookmarkClick = viewModel.actions::toggleSaved,

            onHashtagClick = { tag ->
                (parentFragment as? Home)?.openSearch(
                    query = "#$tag",
                    tab = com.doan.studyhub.core.data.model.SearchTab.POSTS
                )
            },

            onReportClick = { detail ->
                val postId = detail.post.id

                if (!postId.isNullOrBlank()) {
                    ReportDialogFragment.show(
                        fragment = this@Feed,
                        targetType = "post",
                        targetId = postId,
                        title = "Báo cáo bài viết"
                    )
                } else {
                    Toast.makeText(
                        requireContext(),
                        "Không tìm thấy ID bài viết.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )

        binding.rvFeedPosts.layoutManager =
            LinearLayoutManager(requireContext())

        binding.rvFeedPosts.adapter = adapter

        bindPostActions(adapter, viewModel.actions, authViewModel)
    }

    private fun setupSwipeRefresh() {
        binding.swipeRefreshFeed.setColorSchemeResources(
            R.color.primary,
            R.color.secondary,
            R.color.accent
        )

        binding.swipeRefreshFeed.setOnRefreshListener {
            viewModel.refresh()
        }

        binding.appBarFeed.addOnOffsetChangedListener { _, verticalOffset ->
            binding.swipeRefreshFeed.isEnabled = (verticalOffset == 0)
        }
    }

    private fun setupScrollListener() {
        val layoutManager =
            binding.rvFeedPosts.layoutManager as LinearLayoutManager

        binding.rvFeedPosts.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(
                    recyclerView: RecyclerView,
                    dx: Int,
                    dy: Int
                ) {
                    super.onScrolled(recyclerView, dx, dy)

                    if (dy <= 0) return

                    val visibleItemCount = layoutManager.childCount
                    val totalItemCount = layoutManager.itemCount
                    val firstVisibleItemPosition =
                        layoutManager.findFirstVisibleItemPosition()

                    if (
                        visibleItemCount + firstVisibleItemPosition >=
                        totalItemCount - 2 &&
                        firstVisibleItemPosition >= 0
                    ) {
                        viewModel.loadMore()
                    }
                }
            }
        )
    }

    private fun setupFilterButtons() {
        binding.btnFilterAll.setOnClickListener { viewModel.selectFilter(null) }
        binding.btnFilterKnowledge.setOnClickListener { viewModel.selectFilter("knowledge") }
        binding.btnFilterQuestion.setOnClickListener { viewModel.selectFilter("question") }
        binding.btnFilterDocument.setOnClickListener { viewModel.selectFilter("document") }
    }

    private fun updateFilterButtonStyles(selectedType: String?) {
        val activeBg =
            ContextCompat.getColor(requireContext(), R.color.primary)

        val activeTextColor =
            ContextCompat.getColor(requireContext(), R.color.on_primary)

        val inactiveBg =
            ContextCompat.getColor(requireContext(), R.color.surface_card)

        val inactiveTextColor =
            ContextCompat.getColor(requireContext(), R.color.text_secondary)

        val strokeColor =
            ContextCompat.getColor(requireContext(), R.color.border_subtle)

        val buttonConfigs = listOf(
            binding.btnFilterAll to null,
            binding.btnFilterKnowledge to "knowledge",
            binding.btnFilterQuestion to "question",
            binding.btnFilterDocument to "document"
        )

        buttonConfigs.forEach { (button, type) ->
            val isSelected = selectedType == type
            val matButton = button as? MaterialButton

            if (matButton != null) {
                if (isSelected) {
                    matButton.backgroundTintList =
                        ColorStateList.valueOf(activeBg)

                    matButton.setTextColor(activeTextColor)

                    matButton.strokeColor =
                        ColorStateList.valueOf(Color.TRANSPARENT)
                } else {
                    matButton.backgroundTintList =
                        ColorStateList.valueOf(inactiveBg)

                    matButton.setTextColor(inactiveTextColor)

                    matButton.strokeColor =
                        ColorStateList.valueOf(strokeColor)
                }
            }
        }
    }

    private fun setupEmptyStateActions() {
        binding.btnFeedEmptyCreatePost.setOnClickListener {
            openCreatePost()
        }

        binding.btnFeedEmptyRefresh.setOnClickListener {
            viewModel.refresh()
        }
    }

    private fun render(state: FeedUiState) {
        updateFilterButtonStyles(state.filter)

        binding.progressFeed.isVisible = state.loading
        binding.swipeRefreshFeed.isRefreshing = state.refreshing
        binding.layoutLoadMore.isVisible = state.loadingMore
        binding.layoutFeedEmpty.isVisible = state.isEmpty
        binding.rvFeedPosts.isVisible = state.posts.isNotEmpty()

        // Đang ở đầu danh sách thì đứng yên ở đầu để thấy ngay bài mới.
        val stayAtTop = adapter.itemCount > 0 && !binding.rvFeedPosts.canScrollVertically(-1)
        adapter.submitList(state.posts) {
            if (stayAtTop) _binding?.rvFeedPosts?.scrollToPosition(0)
        }
    }

    private fun openCreatePost() {
        parentFragmentManager.beginTransaction()
            .replace(
                R.id.containerMain,
                PostCreateFragment.newInstance()
            )
            .addToBackStack(null)
            .commit()
    }

    fun scrollToTop() {
        _binding?.appBarFeed?.setExpanded(true, true)
        _binding?.rvFeedPosts?.smoothScrollToPosition(0)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
