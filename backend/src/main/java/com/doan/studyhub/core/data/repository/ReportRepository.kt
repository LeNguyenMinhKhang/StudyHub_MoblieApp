
package com.doan.studyhub.core.data.repository

import com.doan.studyhub.core.data.model.Report
import com.doan.studyhub.core.data.model.ReportStats
import com.doan.studyhub.core.data.remote.ReportRemoteDataSource

class ReportRepository(
    private val remoteDataSource: ReportRemoteDataSource =
        ReportRemoteDataSource()
) {

    suspend fun submitReport(
        targetType: String,
        targetId: String,
        reason: String
    ): String {
        return remoteDataSource.submitReport(
            targetType = targetType,
            targetId = targetId,
            reason = reason
        )
    }

    suspend fun getReports(
        status: String = "pending",
        limit: Int = 50,
        offset: Int = 0
    ): List<Report> {
        return remoteDataSource.getReports(
            status = status,
            limit = limit,
            offset = offset
        )
    }

    suspend fun resolveReport(reportId: String): Boolean {
        return remoteDataSource.resolveReport(reportId)
    }

    suspend fun getReportStats(): ReportStats {
        return remoteDataSource.getReportStats()
    }
}
