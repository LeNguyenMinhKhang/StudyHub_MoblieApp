package com.doan.studyhub.core.data.repository

import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.common.Operation
import com.doan.studyhub.common.SafeApiCall
import com.doan.studyhub.core.data.remote.AdminDashboardRemoteDataSource
import com.doan.studyhub.core.data.remote.ReportRemoteDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class AdminDashboardRepository(
    private val remoteDataSource: AdminDashboardRemoteDataSource = AdminDashboardRemoteDataSource(),
    private val reportRemoteDataSource: ReportRemoteDataSource = ReportRemoteDataSource(),
    private val api: SafeApiCall = SafeApiCall()
) {

    open suspend fun countUsers(): ApiResponse<Long> = count { remoteDataSource.countUsers() }

    open suspend fun countPosts(): ApiResponse<Long> = count { remoteDataSource.countPosts() }

    open suspend fun countSubjects(): ApiResponse<Long> = count { remoteDataSource.countSubjects() }

    open suspend fun countPendingReports(): ApiResponse<Long> =
        count { reportRemoteDataSource.getReportStats().pending.toLong() }

    private suspend fun count(block: suspend () -> Long): ApiResponse<Long> = withContext(Dispatchers.IO) {
        api.execute(Operation.ADMIN_READ, block)
    }
}
