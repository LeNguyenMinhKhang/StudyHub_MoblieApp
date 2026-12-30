package com.doan.studyhub.core.data.repository

import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.common.Operation
import com.doan.studyhub.common.SafeApiCall
import com.doan.studyhub.core.data.SupabaseClient
import com.doan.studyhub.core.data.model.CreatePostRequest
import com.doan.studyhub.core.data.model.Post
import com.doan.studyhub.core.data.model.PostDetail
import com.doan.studyhub.core.data.model.PostFile
import com.doan.studyhub.core.data.model.PostReactionSummary
import com.doan.studyhub.core.data.model.PostReactor
import com.doan.studyhub.core.data.remote.PostRemoteDataSource
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class PostRepository(
    private val remoteDataSource: PostRemoteDataSource = PostRemoteDataSource(),
    private val api: SafeApiCall = SafeApiCall(),
    private val session: () -> String? = { SupabaseClient.client.auth.currentUserOrNull()?.id }
) {
    open fun currentUserId(): String? = session()

    open suspend fun getPosts(
        subjectId: String? = null,
        authorId: String? = null,
        type: String? = null,
        limit: Long? = null,
        offset: Long? = null
    ): ApiResponse<List<PostDetail>> = withContext(Dispatchers.IO) {
        api.execute(Operation.POST_READ) {
            remoteDataSource.getPosts(subjectId, authorId, type, limit, offset)
        }
    }

    open suspend fun getPostDetail(postId: String): ApiResponse<PostDetail?> = withContext(Dispatchers.IO) {
        api.execute(Operation.POST_READ) {
            remoteDataSource.getPostDetail(postId)
        }
    }

    // Thả, đổi hoặc bỏ cảm xúc, rồi đọc lại số lượt mới nhất
    open suspend fun setPostReaction(
        postId: String,
        reactionType: String?
    ): ApiResponse<PostReactionSummary> = withContext(Dispatchers.IO) {
        api.execute(Operation.POST_MUTATE) {
            remoteDataSource.setPostReaction(postId, reactionType)
            remoteDataSource.getPostReactionSummaries(listOf(postId))[postId]
                ?: PostReactionSummary(postId, 0, emptyMap(), null)
        }
    }

    open suspend fun getPostReactors(
        postId: String,
        reactionType: String? = null,
        limit: Int = 50,
        offset: Int = 0
    ): ApiResponse<List<PostReactor>> = withContext(Dispatchers.IO) {
        api.execute(Operation.POST_READ) {
            remoteDataSource.getPostReactors(postId, reactionType, limit, offset)
        }
    }

    // Lưu hoặc bỏ lưu bài viết, trả về trạng thái mới
    open suspend fun toggleSavePost(postId: String): ApiResponse<Boolean> = withContext(Dispatchers.IO) {
        api.execute(Operation.POST_MUTATE) {
            remoteDataSource.toggleSavePost(postId)
        }
    }

    // Lấy danh sách bài viết đã lưu
    open suspend fun getSavedPosts(
        limit: Long? = null,
        offset: Long? = null
    ): ApiResponse<List<PostDetail>> = withContext(Dispatchers.IO) {
        api.execute(Operation.POST_READ) {
            remoteDataSource.getSavedPosts(limit, offset)
        }
    }

    open suspend fun createPost(
        authorId: String,
        subjectId: String?,
        type: String?,
        title: String,
        content: String?,
        hashtags: List<String> = emptyList()
    ): ApiResponse<Post> = withContext(Dispatchers.IO) {
        api.execute(Operation.POST_MUTATE) {
            remoteDataSource.createPost(
                CreatePostRequest(
                    authorId = authorId,
                    subjectId = subjectId,
                    type = type,
                    title = title,
                    content = content
                ),
                hashtags
            )
        }
    }

    open suspend fun uploadPostFile(
        postId: String,
        fileName: String,
        fileBytes: ByteArray,
        fileType: String?
    ): ApiResponse<PostFile> = withContext(Dispatchers.IO) {
        api.execute(Operation.POST_UPLOAD) {
            remoteDataSource.uploadPostFile(postId, fileName, fileBytes, fileType)
        }
    }

    open suspend fun updatePost(
        postId: String,
        title: String,
        content: String?,
        type: String?,
        subjectId: String?,
        hashtags: List<String> = emptyList()
    ): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.POST_MUTATE) {
            remoteDataSource.updatePost(postId, title, content, type, subjectId)
            remoteDataSource.attachHashtags(postId, hashtags)
        }
    }

    open suspend fun deletePost(postId: String): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.POST_MUTATE) {
            remoteDataSource.deletePost(postId)
        }
    }

    open suspend fun deletePostFile(fileId: String): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.POST_MUTATE) {
            remoteDataSource.deletePostFile(fileId)
        }
    }
}
