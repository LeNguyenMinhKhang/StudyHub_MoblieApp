package com.doan.studyhub.user.ui.post

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.doan.studyhub.core.data.model.SearchTab
import com.doan.studyhub.user.R
import com.doan.studyhub.user.databinding.FragmentPostBinding
import com.doan.studyhub.user.ui.auth.AuthViewModel
import com.doan.studyhub.user.ui.home.Home
import com.doan.studyhub.user.ui.profile.ProfileFragment
import com.doan.studyhub.user.ui.subject.SubjectDetailFragment
import kotlinx.coroutines.launch

class Post : Fragment() {

    private var _binding: FragmentPostBinding? = null
    private val binding get() = requireNotNull(_binding)

    private val authViewModel: AuthViewModel by activityViewModels()
    private val viewModel: SavedPostsViewModel by viewModels()
    private lateinit var adapter: PostAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPostBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupAdapter()
        setupListeners()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect(::render)
            }
        }

        viewModel.open()
    }

    private fun setupAdapter() {
        adapter = PostAdapter(
            fragment = this,

            onPostClick = { detail ->
                detail.post.id?.let { postId ->
                    (parentFragment as? Home)?.openDetail(
                        PostDetailFragment.newInstance(postId)
                    )
                }
            },

            onSubjectClick = { subjectId ->
                (parentFragment as? Home)?.openDetail(
                    SubjectDetailFragment.newInstance(subjectId)
                )
            },

            onEditClick = { detail ->
                detail.post.id?.let { postId ->
                    (parentFragment as? Home)?.openDetail(
                        PostCreateFragment.newInstance(postId)
                    )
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
                    tab = SearchTab.POSTS
                )
            }
        )

        binding.rvSavedPosts.layoutManager = LinearLayoutManager(requireContext())
        binding.rvSavedPosts.adapter = adapter

        bindPostActions(adapter, viewModel.actions, authViewModel)
    }

    private fun setupListeners() {
        binding.swipeRefreshSavedPosts.setColorSchemeResources(
            R.color.primary,
            R.color.secondary,
            R.color.accent
        )
        binding.swipeRefreshSavedPosts.setOnRefreshListener {
            viewModel.refresh()
        }

        binding.btnRetrySavedPosts.setOnClickListener {
            viewModel.open()
        }
    }

    private fun render(state: SavedPostsUiState) {
        binding.progressSavedPosts.isVisible = state.loading
        binding.swipeRefreshSavedPosts.isRefreshing = state.refreshing

        binding.layoutSavedPostsError.isVisible = state.error != null
        binding.tvSavedPostsErrorMessage.text = state.error
        binding.layoutSavedPostsEmpty.isVisible = state.isEmpty
        binding.rvSavedPosts.isVisible = state.posts.isNotEmpty()

        val count = state.posts.size
        binding.tvSavedPostsCount.text =
            if (count > 0) "$count bài viết đã lưu" else "Danh sách bài viết bạn đã đánh dấu"

        adapter.submitList(state.posts)
    }

    override fun onDestroyView() {
        binding.rvSavedPosts.adapter = null
        _binding = null
        super.onDestroyView()
    }
}
