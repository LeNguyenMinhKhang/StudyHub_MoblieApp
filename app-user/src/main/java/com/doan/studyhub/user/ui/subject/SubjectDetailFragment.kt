
package com.doan.studyhub.user.ui.subject

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.doan.studyhub.user.R
import com.doan.studyhub.user.ui.auth.AuthViewModel
import com.doan.studyhub.user.ui.home.Home
import com.doan.studyhub.user.ui.post.PostAdapter
import com.doan.studyhub.user.ui.post.PostCreateFragment
import com.doan.studyhub.user.ui.post.PostDetailFragment
import com.doan.studyhub.user.ui.post.bindPostActions
import com.doan.studyhub.user.ui.profile.ProfileFragment
import kotlinx.coroutines.launch

class SubjectDetailFragment : Fragment() {

    private val authViewModel: AuthViewModel by activityViewModels()
    private val viewModel: SubjectDetailViewModel by viewModels()

    private lateinit var nameText: TextView
    private lateinit var descriptionText: TextView
    private lateinit var progress: ProgressBar
    private lateinit var errorText: TextView
    private lateinit var followButton: Button
    private lateinit var emptyText: TextView
    private lateinit var recyclerView: RecyclerView

    private lateinit var postAdapter: PostAdapter

    companion object {
        private const val ARG_SUBJECT_ID = "subject_id"

        fun newInstance(subjectId: String) =
            SubjectDetailFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_SUBJECT_ID, subjectId)
                }
            }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(
            R.layout.fragment_subject_detail,
            container,
            false
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        nameText = view.findViewById(R.id.txtSubjectDetailName)
        descriptionText =
            view.findViewById(R.id.txtSubjectDetailDescription)
        progress = view.findViewById(R.id.progressSubjectDetail)
        errorText = view.findViewById(R.id.txtSubjectDetailError)
        followButton = view.findViewById(R.id.btnFollowSubjectDetail)
        emptyText = view.findViewById(R.id.tvSubjectPostsEmpty)
        recyclerView = view.findViewById(R.id.rvSubjectPosts)

        view.findViewById<Button>(R.id.btnBackSubjectDetail)
            .setOnClickListener {
                parentFragmentManager.popBackStack()
            }

        followButton.setOnClickListener {
            viewModel.toggleFollow()
        }

        setupPostAdapter()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect(::render)
            }
        }

        viewModel.open(arguments?.getString(ARG_SUBJECT_ID).orEmpty())
    }

    private fun setupPostAdapter() {
        postAdapter = PostAdapter(
            fragment = this@SubjectDetailFragment,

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

            onSubjectClick = {},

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
            }
        )

        recyclerView.layoutManager =
            LinearLayoutManager(requireContext())

        recyclerView.adapter = postAdapter

        bindPostActions(postAdapter, viewModel.actions, authViewModel)
    }

    private fun render(state: SubjectDetailUiState) {
        progress.isVisible = state.loading
        errorText.isVisible = state.error != null
        errorText.text = state.error

        state.subject?.let { subject ->
            nameText.text = subject.name
            descriptionText.text =
                subject.description?.takeIf { it.isNotBlank() } ?: "Môn học chưa có mô tả."
            followButton.text = if (state.followed) "Bỏ theo dõi" else "Theo dõi"
        }
        followButton.isEnabled = !state.loading && !state.followBusy

        emptyText.isVisible = state.postsLoaded && state.posts.isEmpty()
        postAdapter.submitList(state.posts)
    }
}
