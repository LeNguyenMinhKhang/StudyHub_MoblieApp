package com.doan.studyhub.admin.ui.subjects

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.doan.studyhub.admin.databinding.DialogAdminSubjectBinding
import com.doan.studyhub.admin.databinding.FragmentSubjectsBinding
import com.doan.studyhub.core.data.model.Subject
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

class SubjectsFragment : Fragment() {

    private var _binding: FragmentSubjectsBinding? = null
    private val binding get() = requireNotNull(_binding)

    private val viewModel: AdminSubjectViewModel by viewModels()

    private lateinit var subjectAdapter: AdminSubjectAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSubjectsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        subjectAdapter = AdminSubjectAdapter(
            onSubjectClick = { subject -> showSubjectDialog(subject) },
            onToggleStatusClick = { subject ->
                viewModel.updateSubjectStatus(
                    subjectId = subject.id,
                    isActive = !subject.isActive
                )
            }
        )
        binding.rvSubjects.layoutManager = LinearLayoutManager(requireContext())
        binding.rvSubjects.adapter = subjectAdapter

        binding.etSubjectSearch.doAfterTextChanged { text ->
            viewModel.updateSearchQuery(text?.toString().orEmpty())
        }
        binding.btnAddSubject.setOnClickListener { showSubjectDialog(null) }
        binding.btnRefreshSubjects.setOnClickListener { viewModel.loadSubjects() }
        binding.btnRetrySubjects.setOnClickListener { viewModel.loadSubjects() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect(::render)
            }
        }
    }

    private fun render(state: AdminSubjectUiState) {
        val subjects = state.filteredSubjects

        // Có câu thông báo thì hiện câu đó thay cho danh sách
        val message = when {
            state.isLoading -> "Đang tải môn học..."
            state.errorMessage != null -> state.errorMessage
            subjects.isNotEmpty() -> null
            state.searchQuery.isBlank() -> "Chưa có môn học nào."
            else -> "Không tìm thấy môn học phù hợp."
        }

        binding.tvSubjectCount.text = "Danh sách môn học (${state.subjects.size})"
        binding.layoutSubjectState.isVisible = message != null
        binding.tvSubjectState.text = message
        binding.pbSubjectsLoading.isVisible = state.isLoading
        binding.btnRetrySubjects.isVisible = !state.isLoading && state.errorMessage != null

        binding.rvSubjects.isVisible = message == null
        subjectAdapter.submitList(subjects)
    }

    // subject = null: thêm môn mới. Khác null: sửa môn đó.
    private fun showSubjectDialog(subject: Subject?) {
        val form = DialogAdminSubjectBinding.inflate(layoutInflater)
        form.etSubjectName.setText(subject?.name)
        form.etSubjectDescription.setText(subject?.description)

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (subject == null) "Thêm môn học" else "Chỉnh sửa môn học")
            .setView(form.root)
            .setNegativeButton("Hủy", null)
            .setPositiveButton(if (subject == null) "Thêm" else "Lưu thay đổi") { _, _ ->
                val name = form.etSubjectName.text.toString()
                val description = form.etSubjectDescription.text.toString()

                if (subject == null) {
                    viewModel.createSubject(name, description)
                } else {
                    viewModel.updateSubject(subject.id, name, description)
                }
            }
            .show()

        // Chưa nhập tên thì chưa cho lưu
        val saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        saveButton.isEnabled = !form.etSubjectName.text.isNullOrBlank()
        form.etSubjectName.doAfterTextChanged { saveButton.isEnabled = !it.isNullOrBlank() }
    }

    override fun onDestroyView() {
        binding.rvSubjects.adapter = null
        _binding = null
        super.onDestroyView()
    }
}
