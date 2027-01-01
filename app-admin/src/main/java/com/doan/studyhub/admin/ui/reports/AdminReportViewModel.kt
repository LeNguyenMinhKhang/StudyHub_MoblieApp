
package com.doan.studyhub.admin.ui.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.common.ErrorType
import com.doan.studyhub.core.data.model.Report
import com.doan.studyhub.core.data.model.ReportStats
import com.doan.studyhub.core.data.repository.AdminPostRepository
import com.doan.studyhub.core.data.repository.CommentRepository
import com.doan.studyhub.core.data.repository.ReportRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AdminReportViewModel(
    private val repository: ReportRepository = ReportRepository(),
    private val posts: AdminPostRepository = AdminPostRepository(),
    private val comments: CommentRepository = CommentRepository()
) : ViewModel() {

    private val _reports = MutableStateFlow<List<Report>>(emptyList())
    val reports = _reports.asStateFlow()

    private val _stats = MutableStateFlow(ReportStats())
    val stats = _stats.asStateFlow()

    private val _selectedStatus = MutableStateFlow("pending")
    val selectedStatus = _selectedStatus.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    private val _loadingReportId = MutableStateFlow<String?>(null)
    val loadingReportId = _loadingReportId.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    private val _actionSuccess = MutableStateFlow<String?>(null)
    val actionSuccess = _actionSuccess.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError = _actionError.asStateFlow()

    fun loadReports(status: String = _selectedStatus.value) {
        if (_isLoading.value) return

        _selectedStatus.value = status
        _isLoading.value = true
        _error.value = null

        viewModelScope.launch {
            val result = repository.getReports(
                status = status,
                limit = 100,
                offset = 0
            )

            when (result) {
                is ApiResponse.Success -> {
                    _reports.value = result.data
                    loadStats()
                }

                is ApiResponse.Failure -> _error.value = result.error.message
            }

            _isLoading.value = false
        }
    }

    fun selectStatus(status: String) {
        if (status !in listOf("all", "pending", "resolved")) return
        if (_selectedStatus.value == status) return

        loadReports(status)
    }

    fun refresh() {
        loadReports(_selectedStatus.value)
    }

    fun resolveReport(reportId: String) {
        if (_loadingReportId.value != null) return

        _loadingReportId.value = reportId
        _actionSuccess.value = null
        _actionError.value = null

        viewModelScope.launch {
            when (val result = repository.resolveReport(reportId)) {
                is ApiResponse.Success -> {
                    if (result.data) {
                        markResolved(reportId)
                        loadStats()

                        _actionSuccess.value =
                            "Đã xử lý báo cáo thành công."
                    } else {
                        _actionError.value = "Không thể xử lý báo cáo này."
                    }
                }

                is ApiResponse.Failure -> _actionError.value = result.error.message
            }

            _loadingReportId.value = null
        }
    }

    // Xóa bài viết hoặc bình luận vi phạm, các báo cáo về nội dung đó coi như xử lý xong
    fun deleteContent(report: Report) {
        if (_loadingReportId.value != null || !report.canDeleteContent) return

        _loadingReportId.value = report.reportId
        _actionSuccess.value = null
        _actionError.value = null

        viewModelScope.launch {
            val isPost = report.targetType == "post"
            val result =
                if (isPost) posts.deletePost(report.targetId)
                else comments.deleteComment(report.targetId)

            if (result is ApiResponse.Failure && result.error.type != ErrorType.CONTENT_UNAVAILABLE) {
                _actionError.value = result.error.message
            } else {
                // Máy chủ thường tự xóa báo cáo theo nội dung. Báo cáo nào còn lại thì đánh dấu đã xử lý.
                _reports.value
                    .filter {
                        it.status == "pending" &&
                                it.targetType == report.targetType &&
                                it.targetId == report.targetId
                    }
                    .forEach { repository.resolveReport(it.reportId) }

                _actionSuccess.value =
                    if (isPost) "Đã xóa bài viết vi phạm." else "Đã xóa bình luận vi phạm."
                refresh()
            }

            _loadingReportId.value = null
        }
    }

    private fun markResolved(reportId: String) {
        _reports.value = _reports.value
            .map { report ->
                if (report.reportId == reportId) {
                    report.copy(status = "resolved")
                } else {
                    report
                }
            }
            .filter {
                _selectedStatus.value != "pending" ||
                        it.status == "pending"
            }
    }

    // Lỗi thống kê không làm mất danh sách báo cáo.
    private suspend fun loadStats() {
        val result = repository.getReportStats()

        if (result is ApiResponse.Success) {
            _stats.value = result.data
        }
    }

    fun clearMessages() {
        _actionSuccess.value = null
        _actionError.value = null
    }
}

/** Nội dung hoặc tài khoản bị báo cáo vẫn còn trên hệ thống. */
val Report.targetExists: Boolean
    get() = targetOwnerId != null

/** Chỉ xóa được bài viết và bình luận; tài khoản thì khóa ở tab Người dùng. */
val Report.canDeleteContent: Boolean
    get() = targetExists && targetType in listOf("post", "comment")
