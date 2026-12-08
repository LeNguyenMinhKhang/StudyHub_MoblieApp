
package com.doan.studyhub.admin.ui.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doan.studyhub.core.data.model.Report
import com.doan.studyhub.core.data.model.ReportStats
import com.doan.studyhub.core.data.repository.ReportRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AdminReportViewModel(
    private val repository: ReportRepository = ReportRepository()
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
            try {
                val result = repository.getReports(
                    status = status,
                    limit = 100,
                    offset = 0
                )

                _reports.value = result

                try {
                    _stats.value = repository.getReportStats()
                } catch (_: Exception) {
                    // Không để lỗi thống kê làm mất danh sách báo cáo.
                }

            } catch (e: Exception) {
                _error.value = e.message
                    ?: "Không thể tải danh sách báo cáo."
            } finally {
                _isLoading.value = false
            }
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
            try {
                val resolved = repository.resolveReport(reportId)

                if (!resolved) {
                    throw IllegalStateException(
                        "Không thể xử lý báo cáo này."
                    )
                }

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

                _stats.value = repository.getReportStats()

                _actionSuccess.value =
                    "Đã xử lý báo cáo thành công."

            } catch (e: Exception) {
                _actionError.value = e.message
                    ?: "Không thể xử lý báo cáo."
            } finally {
                _loadingReportId.value = null
            }
        }
    }

    fun clearMessages() {
        _actionSuccess.value = null
        _actionError.value = null
    }
}
