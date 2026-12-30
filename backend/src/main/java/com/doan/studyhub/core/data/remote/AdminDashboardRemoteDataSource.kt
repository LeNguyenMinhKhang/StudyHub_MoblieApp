package com.doan.studyhub.core.data.remote

import com.doan.studyhub.core.data.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Count

class AdminDashboardRemoteDataSource {

    private val postgrest get() = SupabaseClient.client.postgrest

    // Tổng số tài khoản (bao gồm cả Admin)
    suspend fun countUsers(): Long = countRows("profiles")

    suspend fun countPosts(): Long = countRows("posts")

    // Tổng số môn học (bao gồm active và inactive)
    suspend fun countSubjects(): Long = countRows("subjects")

    // Chỉ lấy tổng số dòng (HEAD request), không tải dữ liệu về máy.
    private suspend fun countRows(table: String): Long {
        val result = postgrest[table].select(Columns.list("id")) {
            head = true
            count(Count.EXACT)
        }

        return checkNotNull(result.countOrNull()) {
            "Supabase không trả về số lượng của bảng $table."
        }
    }
}
