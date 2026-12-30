package com.doan.studyhub.admin.ui.posts

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.doan.studyhub.admin.databinding.FragmentAdminPostsBinding
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.model.AdminPost
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


class PostsFragment : Fragment() {

    companion object {
        private const val ARG_AUTHOR_ID = "author_id"
        private const val ARG_AUTHOR_NAME = "author_name"

        fun newInstance(authorId: String, authorName: String): PostsFragment {
            return PostsFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_AUTHOR_ID, authorId)
                    putString(ARG_AUTHOR_NAME, authorName)
                }
            }
        }
    }

    private val authorId: String?
        get() = arguments?.getString(ARG_AUTHOR_ID)

    private val authorName: String?
        get() = arguments?.getString(ARG_AUTHOR_NAME)
    private var _binding: FragmentAdminPostsBinding? = null
    private val binding get() = requireNotNull(_binding)

    private lateinit var viewModel: AdminPostViewModel
    private lateinit var postAdapter: AdminPostAdapter

    private var searchJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAdminPostsBinding.inflate(
            inflater,
            container,
            false
        )
        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        viewModel = ViewModelProvider(this)[AdminPostViewModel::class.java]

        setupRecyclerView()
        setupSearch()
        observeViewModel()

        // Thiết lập bộ lọc tác giả trước khi tải dữ liệu
        viewModel.setAuthorFilter(authorId)

        // Tải danh sách bài viết
        viewModel.loadPosts(refresh = true)
    }

    private fun setupRecyclerView() {
        postAdapter = AdminPostAdapter(
            onDetailClick = { post ->
                showPostDetail(post)
            },
            onDeleteClick = { post ->
                confirmDeletePost(post)
            }
        )

        binding.rvAdminPosts.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = postAdapter

            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(
                    recyclerView: RecyclerView,
                    dx: Int,
                    dy: Int
                ) {
                    super.onScrolled(recyclerView, dx, dy)

                    if (dy <= 0) return

                    val layoutManager =
                        recyclerView.layoutManager as? LinearLayoutManager
                            ?: return

                    val totalItems = layoutManager.itemCount
                    val lastVisibleItem =
                        layoutManager.findLastVisibleItemPosition()

                    if (totalItems > 0 &&
                        lastVisibleItem >= totalItems - 5
                    ) {
                        viewModel.loadMore()
                    }
                }
            })
        }
    }

    private fun setupSearch() {
        binding.edtSearchPost.addTextChangedListener(
            afterTextChanged = { editable ->
                val query = editable?.toString().orEmpty()

                searchJob?.cancel()
                searchJob = viewLifecycleOwner.lifecycleScope.launch {
                    delay(350)
                    viewModel.searchPosts(query)
                }
            }
        )

        binding.edtSearchPost.setOnEditorActionListener {
                _, actionId, _ ->

            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                searchJob?.cancel()
                viewModel.searchPosts(
                    binding.edtSearchPost.text.toString()
                )
                true
            } else {
                false
            }
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.posts.collect { posts ->
                postAdapter.submitList(posts)

                binding.tvPostSummary.text = if (authorId != null) {
                    "Bài viết của ${authorName ?: "User"} (${posts.size})"
                } else {
                    "Danh sách bài viết (${posts.size})"
                }

                updateEmptyState()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.isLoading.collect { loading ->
                binding.progressPosts.visibility =
                    if (loading) View.VISIBLE else View.GONE

                updateEmptyState()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.error.collect { errorMessage ->
                if (errorMessage != null) {
                    Toast.makeText(
                        requireContext(),
                        errorMessage,
                        Toast.LENGTH_LONG
                    ).show()
                }

                updateEmptyState()
            }
        }
    }

    private fun updateEmptyState() {
        if (_binding == null) return

        binding.tvEmptyPosts.visibility =
            if (viewModel.posts.value.isEmpty()
                && !viewModel.isLoading.value
                && viewModel.error.value == null
            ) {
                View.VISIBLE
            } else {
                View.GONE
            }
    }

    // Hiển thị chi tiết bài viết trong bottom sheet
    private fun showPostDetail(post: AdminPost) {
        viewLifecycleOwner.lifecycleScope.launch {
            binding.progressPosts.visibility = View.VISIBLE

            val result = viewModel.getPostDetail(post.id)

            binding.progressPosts.visibility = View.GONE

            when (result) {
                is ApiResponse.Success -> {
                    val detail = result.data

                    if (detail == null) {
                        Toast.makeText(
                            requireContext(),
                            "Không tìm thấy chi tiết bài viết.",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        PostDetailSheet(requireContext(), post, detail).show()
                    }
                }

                is ApiResponse.Failure -> Toast.makeText(
                    requireContext(),
                    "Lỗi tải chi tiết: ${result.error.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // Xác nhận trước khi xóa
    private fun confirmDeletePost(post: AdminPost) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Xóa bài viết")
            .setMessage(
                "Bạn có chắc chắn muốn xóa bài viết \"${post.title}\" không?\n\n" +
                        "Các bình luận, lượt thích và thông tin tệp liên quan trong cơ sở dữ liệu " +
                        "cũng sẽ bị xóa theo."
            )
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xóa") { _, _ ->
                viewModel.deletePost(post.id)
            }
            .show()
    }

    override fun onDestroyView() {
        searchJob?.cancel()
        binding.rvAdminPosts.adapter = null
        _binding = null
        super.onDestroyView()
    }
}