package com.doan.studyhub.user.ui.post

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.doan.studyhub.core.data.local.AvatarMode
import com.doan.studyhub.core.data.local.AvatarSelection
import com.doan.studyhub.core.data.model.PostTypeUtils
import com.doan.studyhub.core.data.model.Subject
import com.doan.studyhub.user.R
import com.doan.studyhub.user.databinding.FragmentPostCreateBinding
import com.doan.studyhub.user.ui.auth.AuthViewModel
import com.doan.studyhub.user.ui.profile.AvatarImageLoader
import kotlinx.coroutines.launch

class PostCreateFragment : Fragment() {

    private var _binding: FragmentPostCreateBinding? = null
    private val binding get() = requireNotNull(_binding)

    private val authViewModel: AuthViewModel by activityViewModels()
    private val viewModel: PostCreateViewModel by viewModels()

    private lateinit var fileAdapter: AttachedFileAdapter

    private val selectFilesLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris -> viewModel.addFiles(uris) }

    companion object {
        private const val ARG_POST_ID = "edit_post_id"

        fun newInstance(editPostId: String? = null) = PostCreateFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_POST_ID, editPostId)
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPostCreateBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val editPostId = arguments?.getString(ARG_POST_ID)

        loadAuthorInfo()

        binding.tvCreatePostTitle.text = if (editPostId != null) "Chỉnh sửa bài viết" else "Tạo bài viết"
        binding.btnSubmitPost.text = if (editPostId != null) "Lưu" else "Đăng"

        fileAdapter = AttachedFileAdapter(viewModel::removeFile)

        binding.rvAttachedFiles.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAttachedFiles.adapter = fileAdapter

        binding.btnBackCreatePost.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.tvSelectSubjectBadge.setOnClickListener { showSubjectSearchDialog() }
        binding.btnPickSubject.setOnClickListener { showSubjectSearchDialog() }

        binding.tvSelectTypeBadge.setOnClickListener { showPostTypeDialog() }
        binding.btnPickType.setOnClickListener { showPostTypeDialog() }

        binding.layoutSelectVisibilityBadge.setOnClickListener { showVisibilityDialog() }
        binding.btnPickVisibility.setOnClickListener { showVisibilityDialog() }

        binding.btnPickImage.setOnClickListener {
            selectFilesLauncher.launch("image/*")
        }

        binding.btnPickDocument.setOnClickListener {
            selectFilesLauncher.launch("*/*")
        }

        binding.btnRemovePreviewImage.setOnClickListener {
            viewModel.removePreviewImage()
        }

        binding.btnAddHashtag.setOnClickListener {
            addHashtagFromInput()
        }

        binding.edtPostHashtagInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                addHashtagFromInput()
                true
            } else {
                false
            }
        }

        binding.btnSubmitPost.setOnClickListener {
            viewModel.submit(
                rawTitle = binding.edtPostTitle.text.toString(),
                rawContent = binding.edtPostContent.text.toString()
            )
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.uiState.collect(::render) }
                launch { viewModel.events.collect(::handleEvent) }
            }
        }

        viewModel.open(editPostId)
    }

    private fun render(state: PostCreateUiState) {
        binding.tvSelectSubjectBadge.text =
            state.subject?.let { "📚 Môn: ${it.name}" } ?: "📚 Thêm môn học"

        val typeName = when (state.category) {
            PostTypeUtils.CATEGORY_QUESTION -> "Hỏi đáp"
            PostTypeUtils.CATEGORY_DOCUMENT -> "Tài liệu"
            PostTypeUtils.CATEGORY_KNOWLEDGE -> "Kiến thức"
            else -> null
        }
        binding.tvSelectTypeBadge.text =
            if (typeName != null) "📌 Loại: $typeName" else "📌 Chọn loại bài"

        renderVisibility(state.visibility)
        renderFiles(state.files)
        renderHashtagChips(state.hashtags)

        binding.layoutLoading.isVisible = state.saving
        state.uploadText?.let { binding.tvLoadingText.text = it }
    }

    private fun handleEvent(event: PostCreateEvent) {
        when (event) {
            is PostCreateEvent.Message ->
                Toast.makeText(requireContext(), event.text, Toast.LENGTH_SHORT).show()

            is PostCreateEvent.FillText -> {
                binding.edtPostTitle.setText(event.title)
                binding.edtPostContent.setText(event.content)
            }

            PostCreateEvent.Done -> parentFragmentManager.popBackStack()
        }
    }

    private fun loadAuthorInfo() {
        viewLifecycleOwner.lifecycleScope.launch {
            authViewModel.uiState.collect { state ->
                val profile = state.profile
                val name = when {
                    !profile?.displayName.isNullOrBlank() -> profile.displayName
                    !profile?.username.isNullOrBlank() -> profile.username
                    else -> "Người dùng"
                }
                binding.tvCreateAuthorName.text = name

                AvatarImageLoader.show(
                    fragment = this@PostCreateFragment,
                    view = binding.imgCreateAuthorAvatar,
                    selection = AvatarSelection(AvatarMode.REMOTE),
                    remoteUrl = profile?.avatarUrl
                )
            }
        }
    }

    private fun renderFiles(files: List<SelectedFile>) {
        val nonImageFiles = files.filter { !it.isImage }
        fileAdapter.submitList(nonImageFiles)
        binding.rvAttachedFiles.isVisible = nonImageFiles.isNotEmpty()

        val imageFile = files.firstOrNull { it.isImage }
        if (imageFile != null) {
            binding.cardImagePreviewContainer.isVisible = true
            val imageSource: Any? = imageFile.uri ?: imageFile.remoteUrl
            if (imageSource != null) {
                Glide.with(this)
                    .load(imageSource)
                    .into(binding.imgCreateFilePreview)
            }
        } else {
            binding.cardImagePreviewContainer.isVisible = false
        }
    }

    private fun showPostTypeDialog() {
        val types = arrayOf("Không phân loại", "Hỏi đáp", "Tài liệu", "Kiến thức")
        val keys = arrayOf(
            PostTypeUtils.CATEGORY_NONE,
            PostTypeUtils.CATEGORY_QUESTION,
            PostTypeUtils.CATEGORY_DOCUMENT,
            PostTypeUtils.CATEGORY_KNOWLEDGE
        )

        AlertDialog.Builder(requireContext())
            .setTitle("Chọn loại bài viết")
            .setItems(types) { _, which -> viewModel.selectCategory(keys[which]) }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showVisibilityDialog() {
        val options = arrayOf(
            "🌐 Công khai (Tất cả mọi người)",
            "👥 Bạn bè (Chỉ bạn bè trên StudyHub)",
            "🔒 Chỉ mình tôi (Riêng tư)"
        )
        val keys = arrayOf(
            PostTypeUtils.VISIBILITY_PUBLIC,
            PostTypeUtils.VISIBILITY_FRIENDS,
            PostTypeUtils.VISIBILITY_PRIVATE
        )
        val currentIndex = keys.indexOf(viewModel.uiState.value.visibility).coerceAtLeast(0)

        AlertDialog.Builder(requireContext())
            .setTitle("Ai có thể xem bài viết này?")
            .setSingleChoiceItems(options, currentIndex) { dialog, which ->
                viewModel.selectVisibility(keys[which])
                dialog.dismiss()
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun renderVisibility(visibility: String) {
        when (visibility) {
            PostTypeUtils.VISIBILITY_PRIVATE -> {
                binding.imgSelectedVisibilityIcon.setImageResource(R.drawable.ic_lock)
                binding.btnPickVisibility.setImageResource(R.drawable.ic_lock)
                binding.tvSelectVisibilityText.text = "Chỉ mình tôi"
            }
            PostTypeUtils.VISIBILITY_FRIENDS -> {
                binding.imgSelectedVisibilityIcon.setImageResource(R.drawable.ic_group)
                binding.btnPickVisibility.setImageResource(R.drawable.ic_group)
                binding.tvSelectVisibilityText.text = "Bạn bè"
            }
            else -> {
                binding.imgSelectedVisibilityIcon.setImageResource(R.drawable.ic_public)
                binding.btnPickVisibility.setImageResource(R.drawable.ic_public)
                binding.tvSelectVisibilityText.text = "Công khai"
            }
        }
    }

    private fun showSubjectSearchDialog() {
        val context = requireContext()
        val builder = AlertDialog.Builder(context)
        builder.setTitle("Chọn môn học liên quan")

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 24, 36, 12)
        }

        val searchEdit = EditText(context).apply {
            hint = "Tìm kiếm môn học..."
            isSingleLine = true
            setPadding(24, 24, 24, 24)
            setBackgroundResource(android.R.drawable.edit_text)
        }
        container.addView(searchEdit)

        val listView = ListView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                600
            )
        }
        container.addView(listView)

        val subjects = viewModel.uiState.value.subjects
        var filteredSubjects = subjects

        fun renderSubjects(list: List<Subject>) {
            val names = mutableListOf("❌ Không chọn môn học")
            names.addAll(list.map { it.name })
            listView.adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, names)
        }

        renderSubjects(filteredSubjects)

        builder.setView(container)
        builder.setNegativeButton("Đóng", null)

        val dialog = builder.create()

        searchEdit.doAfterTextChanged { text ->
            val query = text.toString().trim()
            filteredSubjects = subjects.filter { it.name.contains(query, ignoreCase = true) }
            renderSubjects(filteredSubjects)
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            if (position == 0) {
                viewModel.selectSubject(null)
            } else if (position - 1 in filteredSubjects.indices) {
                viewModel.selectSubject(filteredSubjects[position - 1])
            }
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun addHashtagFromInput() {
        val raw = binding.edtPostHashtagInput.text?.toString().orEmpty()
        if (viewModel.addHashtag(raw)) binding.edtPostHashtagInput.text?.clear()
    }

    private fun renderHashtagChips(hashtags: List<String>) {
        binding.chipGroupCreateHashtags.removeAllViews()
        val context = requireContext()
        val density = resources.displayMetrics.density
        hashtags.forEach { tag ->
            val chip = com.google.android.material.chip.Chip(context).apply {
                text = "#$tag"
                textSize = 12f
                isCloseIconVisible = true
                setEnsureMinTouchTargetSize(false)
                chipMinHeight = 30f * density
                chipCornerRadius = 50f * density
                chipStrokeWidth = 1f * density
                setChipStrokeColorResource(R.color.border_subtle)
                setChipBackgroundColorResource(R.color.primary_container)
                setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.primary))
                setCloseIconTintResource(R.color.primary)
                setOnCloseIconClickListener { viewModel.removeHashtag(tag) }
            }
            binding.chipGroupCreateHashtags.addView(chip)
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
