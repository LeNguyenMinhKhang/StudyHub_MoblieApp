package com.doan.studyhub.core.data.repository

import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.common.Operation
import com.doan.studyhub.common.SafeApiCall
import com.doan.studyhub.core.data.model.AdminPost
import com.doan.studyhub.core.data.remote.AdminPostRemoteDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

open class AdminPostRepository(
    private val remoteDataSource: AdminPostRemoteDataSource = AdminPostRemoteDataSource(),
    private val api: SafeApiCall = SafeApiCall()
) {

    // Lấy danh sách bài viết (tìm kiếm + phân trang + lọc tác giả)
    open suspend fun getPosts(
        search: String? = null,
        limit: Int = 20,
        offset: Int = 0,
        authorId: String? = null
    ): ApiResponse<List<AdminPost>> = withContext(Dispatchers.IO) {
        api.execute(Operation.ADMIN_READ) {
            remoteDataSource.getPosts(search, limit, offset, authorId)
        }
    }

    // Lấy chi tiết bài viết
    open suspend fun getPostDetail(postId: String): ApiResponse<JsonObject?> = withContext(Dispatchers.IO) {
        api.execute(Operation.ADMIN_READ) {
            remoteDataSource.getPostDetail(postId)
        }
    }

    // Xóa bài viết
    open suspend fun deletePost(postId: String): ApiResponse<Boolean> = withContext(Dispatchers.IO) {
        api.execute(Operation.ADMIN_MUTATE) {
            remoteDataSource.deletePost(postId)
        }
    }
}
