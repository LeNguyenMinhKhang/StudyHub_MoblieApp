package com.doan.studyhub.core.data.repository

import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.common.Operation
import com.doan.studyhub.common.SafeApiCall
import com.doan.studyhub.core.data.model.Subject
import com.doan.studyhub.core.data.remote.AdminSubjectRemoteDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class AdminSubjectRepository(
    private val remoteDataSource: AdminSubjectRemoteDataSource = AdminSubjectRemoteDataSource(),
    private val api: SafeApiCall = SafeApiCall()
) {

    // Lấy toàn bộ môn học
    open suspend fun getAllSubjects(): ApiResponse<List<Subject>> = withContext(Dispatchers.IO) {
        api.execute(Operation.ADMIN_READ) {
            remoteDataSource.getAllSubjects()
        }
    }

    // Thêm môn học
    open suspend fun createSubject(
        name: String,
        description: String?
    ): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.ADMIN_MUTATE) {
            remoteDataSource.createSubject(name, description)
        }
    }

    // Cập nhật môn học
    open suspend fun updateSubject(
        subjectId: String,
        name: String,
        description: String?
    ): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.ADMIN_MUTATE) {
            remoteDataSource.updateSubject(subjectId, name, description)
        }
    }

    // Bật / tắt môn học
    open suspend fun updateSubjectStatus(
        subjectId: String,
        isActive: Boolean
    ): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.ADMIN_MUTATE) {
            remoteDataSource.updateSubjectStatus(subjectId, isActive)
        }
    }
}
