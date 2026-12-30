
package com.doan.studyhub.admin.ui.subjects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.model.Subject
import com.doan.studyhub.core.data.repository.AdminSubjectRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminSubjectUiState(
    val subjects: List<Subject> = emptyList(),
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    // Các môn có tên chứa từ khóa đang tìm
    val filteredSubjects: List<Subject>
        get() = subjects.filter { it.name.contains(searchQuery, ignoreCase = true) }
}

class AdminSubjectViewModel(
    private val repository: AdminSubjectRepository = AdminSubjectRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminSubjectUiState())
    val uiState: StateFlow<AdminSubjectUiState> = _uiState.asStateFlow()

    init {
        loadSubjects()
    }

    // Tải danh sách môn học
    fun loadSubjects() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isLoading = true, errorMessage = null)
            }

            val result = repository.getAllSubjects()

            _uiState.update {
                when (result) {
                    is ApiResponse.Success -> it.copy(
                        subjects = result.data,
                        isLoading = false,
                        errorMessage = null
                    )

                    is ApiResponse.Failure -> it.copy(
                        isLoading = false,
                        errorMessage = result.error.message
                    )
                }
            }
        }
    }

    // Tìm kiếm môn học theo tên
    fun updateSearchQuery(query: String) {
        _uiState.update {
            it.copy(searchQuery = query)
        }
    }

    // Thêm môn học
    fun createSubject(name: String, description: String?) {
        saveThenReload {
            repository.createSubject(
                name = name.trim(),
                description = description?.trim()?.ifEmpty { null }
            )
        }
    }

    // Sửa môn học
    fun updateSubject(
        subjectId: String,
        name: String,
        description: String?
    ) {
        saveThenReload {
            repository.updateSubject(
                subjectId = subjectId,
                name = name.trim(),
                description = description?.trim()?.ifEmpty { null }
            )
        }
    }

    // Bật / tắt môn học
    fun updateSubjectStatus(subjectId: String, isActive: Boolean) {
        saveThenReload { repository.updateSubjectStatus(subjectId, isActive) }
    }

    // Lưu thay đổi rồi tải lại danh sách; nếu lỗi thì chỉ hiện thông báo
    private fun saveThenReload(save: suspend () -> ApiResponse<Unit>) {
        viewModelScope.launch {
            when (val result = save()) {
                is ApiResponse.Success -> loadSubjects()
                is ApiResponse.Failure -> _uiState.update {
                    it.copy(errorMessage = result.error.message)
                }
            }
        }
    }

    // Xóa thông báo lỗi
    fun clearError() {
        _uiState.update {
            it.copy(errorMessage = null)
        }
    }
}
