package com.doan.studyhub.core.data.repository

import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.common.DomainException
import com.doan.studyhub.common.ErrorType
import com.doan.studyhub.common.Operation
import com.doan.studyhub.common.SafeApiCall
import com.doan.studyhub.core.data.model.Report
import com.doan.studyhub.core.data.model.ReportStats
import com.doan.studyhub.core.data.remote.ReportRemoteDataSource
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class ReportRepository(
    private val remoteDataSource: ReportRemoteDataSource = ReportRemoteDataSource(),
    private val api: SafeApiCall = SafeApiCall()
) {

    open suspend fun submitReport(
        targetType: String,
        targetId: String,
        reason: String
    ): ApiResponse<String> = withContext(Dispatchers.IO) {
        api.execute(Operation.REPORT_SUBMIT) {
            try {
                remoteDataSource.submitReport(targetType, targetId, reason)
            } catch (error: PostgrestRestException) {
                throw reportErrorType(error.error)?.let(::DomainException) ?: error
            }
        }
    }

    open suspend fun getReports(
        status: String = "pending",
        limit: Int = 50,
        offset: Int = 0
    ): ApiResponse<List<Report>> = withContext(Dispatchers.IO) {
        api.execute(Operation.ADMIN_READ) {
            remoteDataSource.getReports(status, limit, offset)
        }
    }

    open suspend fun resolveReport(reportId: String): ApiResponse<Boolean> = withContext(Dispatchers.IO) {
        api.execute(Operation.ADMIN_MUTATE) {
            remoteDataSource.resolveReport(reportId)
        }
    }

    open suspend fun getReportStats(): ApiResponse<ReportStats> = withContext(Dispatchers.IO) {
        api.execute(Operation.ADMIN_READ) {
            remoteDataSource.getReportStats()
        }
    }

    // Hàm submit_content_report không có mã lỗi riêng nên phải nhận ra lỗi qua câu cố định trong SQL.
    internal fun reportErrorType(sqlMessage: String): ErrorType? = when (sqlMessage) {
        "you have already reported this target" -> ErrorType.REPORT_DUPLICATE
        "cannot report yourself" -> ErrorType.REPORT_SELF
        "reported target does not exist" -> ErrorType.CONTENT_UNAVAILABLE
        else -> null
    }
}
