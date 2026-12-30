package com.doan.studyhub.admin.ui.dashboard

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.repository.AdminDashboardRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

// Giá trị null nghĩa là chưa có số liệu.
data class DashboardStats(
    val users: Long? = null,
    val posts: Long? = null,
    val subjects: Long? = null,
    val pendingReports: Long? = null
)

class DashboardViewModel(
    private val repository: AdminDashboardRepository = AdminDashboardRepository()
) : ViewModel() {

    val stats = MutableStateFlow(DashboardStats())
    val isLoading = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)

    private var requestJob: Job? = null

    fun loadStats() {
        if (requestJob?.isActive == true) return

        requestJob = viewModelScope.launch {
            isLoading.value = true
            error.value = null

            // Tải song song; một số liệu lỗi không làm mất các số liệu còn lại.
            val users = async { countOrNull("users") { repository.countUsers() } }
            val posts = async { countOrNull("posts") { repository.countPosts() } }
            val subjects = async { countOrNull("subjects") { repository.countSubjects() } }
            val reports = async { countOrNull("reports") { repository.countPendingReports() } }

            val result = DashboardStats(
                users = users.await(),
                posts = posts.await(),
                subjects = subjects.await(),
                pendingReports = reports.await()
            )

            stats.value = result
            isLoading.value = false

            val hasFailure = listOf(
                result.users,
                result.posts,
                result.subjects,
                result.pendingReports
            ).any { it == null }

            if (hasFailure) {
                error.value = "Không thể tải đầy đủ số liệu thống kê."
            }
        }
    }

    private suspend fun countOrNull(
        name: String,
        request: suspend () -> ApiResponse<Long>
    ): Long? =
        when (val result = request()) {
            is ApiResponse.Success -> result.data
            is ApiResponse.Failure -> {
                Log.w(TAG, "Không thể tải số liệu: $name (${result.error.code})")
                null
            }
        }

    private companion object {
        const val TAG = "DashboardViewModel"
    }
}
