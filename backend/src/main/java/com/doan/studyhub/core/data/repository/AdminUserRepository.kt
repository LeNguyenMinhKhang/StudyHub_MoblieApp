package com.doan.studyhub.core.data.repository

import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.common.Operation
import com.doan.studyhub.common.SafeApiCall
import com.doan.studyhub.core.data.model.AdminUser
import com.doan.studyhub.core.data.remote.AdminUserRemoteDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class AdminUserRepository(
    private val remoteDataSource: AdminUserRemoteDataSource = AdminUserRemoteDataSource(),
    private val api: SafeApiCall = SafeApiCall()
) {

    open suspend fun listUsers(
        search: String? = null,
        role: String? = null,
        limit: Int = 50,
        offset: Int = 0
    ): ApiResponse<List<AdminUser>> = withContext(Dispatchers.IO) {
        api.execute(Operation.ADMIN_READ) {
            remoteDataSource.listUsers(search, role, limit, offset)
        }
    }

    // Ban người dùng
    open suspend fun banUser(userId: String): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.ADMIN_MUTATE) {
            remoteDataSource.banUser(userId)
        }
    }

    // Gỡ ban người dùng
    open suspend fun unbanUser(userId: String): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.ADMIN_MUTATE) {
            remoteDataSource.unbanUser(userId)
        }
    }
}
