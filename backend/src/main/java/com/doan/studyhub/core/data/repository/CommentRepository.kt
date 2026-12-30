package com.doan.studyhub.core.data.repository

import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.common.Operation
import com.doan.studyhub.common.SafeApiCall
import com.doan.studyhub.core.data.model.Comment
import com.doan.studyhub.core.data.model.CommentReactionSummary
import com.doan.studyhub.core.data.model.CommentReactor
import com.doan.studyhub.core.data.remote.CommentRemoteDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class CommentRepository(
    private val remoteDataSource: CommentRemoteDataSource = CommentRemoteDataSource(),
    private val api: SafeApiCall = SafeApiCall()
) {

    open suspend fun getComments(postId: String): ApiResponse<List<Comment>> = withContext(Dispatchers.IO) {
        api.execute(Operation.COMMENT_READ) {
            remoteDataSource.getComments(postId)
        }
    }

    open suspend fun createComment(
        postId: String,
        content: String,
        parentId: String? = null
    ): ApiResponse<Comment> = withContext(Dispatchers.IO) {
        api.execute(Operation.COMMENT_MUTATE) {
            remoteDataSource.createComment(postId, content, parentId)
        }
    }

    open suspend fun updateComment(
        commentId: String,
        content: String
    ): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.COMMENT_MUTATE) {
            remoteDataSource.updateComment(commentId, content)
        }
    }

    open suspend fun deleteComment(commentId: String): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.COMMENT_MUTATE) {
            remoteDataSource.deleteComment(commentId)
        }
    }

    open suspend fun markBestAnswer(
        postId: String,
        commentId: String?
    ): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.COMMENT_MUTATE) {
            remoteDataSource.markBestAnswer(postId, commentId)
        }
    }

    open suspend fun setCommentReaction(
        commentId: String,
        reactionType: String?
    ): ApiResponse<String?> = withContext(Dispatchers.IO) {
        api.execute(Operation.COMMENT_MUTATE) {
            remoteDataSource.setCommentReaction(commentId, reactionType)
        }
    }

    open suspend fun getCommentReactionSummaries(
        commentIds: List<String>
    ): ApiResponse<Map<String, CommentReactionSummary>> = withContext(Dispatchers.IO) {
        api.execute(Operation.COMMENT_READ) {
            remoteDataSource.getCommentReactionSummaries(commentIds)
        }
    }

    open suspend fun getCommentReactors(
        commentId: String,
        reactionType: String? = null,
        limit: Int = 100,
        offset: Int = 0
    ): ApiResponse<List<CommentReactor>> = withContext(Dispatchers.IO) {
        api.execute(Operation.COMMENT_READ) {
            remoteDataSource.getCommentReactors(commentId, reactionType, limit, offset)
        }
    }
}
