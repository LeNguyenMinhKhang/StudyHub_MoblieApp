package com.doan.studyhub.core.data.repository

import com.doan.studyhub.core.data.remote.AdminDashboardRemoteDataSource
import com.doan.studyhub.core.data.remote.ReportRemoteDataSource

class AdminDashboardRepository(
    private val remoteDataSource: AdminDashboardRemoteDataSource =
        AdminDashboardRemoteDataSource(),
    private val reportRemoteDataSource: ReportRemoteDataSource =
        ReportRemoteDataSource()
) {

    suspend fun countUsers(): Long = remoteDataSource.countUsers()

    suspend fun countPosts(): Long = remoteDataSource.countPosts()

    suspend fun countSubjects(): Long = remoteDataSource.countSubjects()

    suspend fun countPendingReports(): Long =
        reportRemoteDataSource.getReportStats().pending.toLong()
}
