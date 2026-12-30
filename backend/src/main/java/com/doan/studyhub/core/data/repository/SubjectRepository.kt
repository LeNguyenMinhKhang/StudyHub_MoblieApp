package com.doan.studyhub.core.data.repository

import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.common.Operation
import com.doan.studyhub.common.SafeApiCall
import com.doan.studyhub.core.data.SupabaseClient
import com.doan.studyhub.core.data.model.Subject
import com.doan.studyhub.core.data.remote.SubjectRemoteDataSource
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

open class SubjectRepository(
    private val remoteDataSource: SubjectRemoteDataSource = SubjectRemoteDataSource(),
    private val api: SafeApiCall = SafeApiCall(),
    private val session: () -> String? = { SupabaseClient.client.auth.currentUserOrNull()?.id }
) {
    open fun currentUserId(): String? = session()

    open suspend fun getActiveSubjects(): ApiResponse<List<Subject>> = withContext(Dispatchers.IO) {
        api.execute(Operation.SUBJECT_READ) {
            remoteDataSource.getActiveSubjects()
        }
    }

    open suspend fun getSubjectById(subjectId: String): ApiResponse<Subject?> = withContext(Dispatchers.IO) {
        api.execute(Operation.SUBJECT_READ) {
            remoteDataSource.getSubjectById(subjectId)
        }
    }

    open suspend fun getFollowedSubjectIds(userId: String): ApiResponse<List<String>> = withContext(Dispatchers.IO) {
        api.execute(Operation.SUBJECT_READ) {
            remoteDataSource.getFollowedSubjectIds(userId)
        }
    }

    open suspend fun followSubject(
        userId: String,
        subjectId: String
    ): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.SUBJECT_FOLLOW) {
            remoteDataSource.followSubject(userId, subjectId)
        }
    }

    open suspend fun unfollowSubject(
        userId: String,
        subjectId: String
    ): ApiResponse<Unit> = withContext(Dispatchers.IO) {
        api.execute(Operation.SUBJECT_FOLLOW) {
            remoteDataSource.unfollowSubject(userId, subjectId)
        }
    }
}
