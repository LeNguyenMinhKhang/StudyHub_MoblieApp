
package com.doan.studyhub.core.data.remote

import com.doan.studyhub.core.data.SupabaseClient
import com.doan.studyhub.core.data.model.Report
import com.doan.studyhub.core.data.model.ReportStats
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ReportRemoteDataSource {

    private val postgrest = SupabaseClient.client.postgrest

    private val json = Json {
        ignoreUnknownKeys = true
    }

    // Người dùng gửi báo cáo bài viết, bình luận hoặc tài khoản.
    suspend fun submitReport(
        targetType: String,
        targetId: String,
        reason: String
    ): String {
        require(targetType in listOf("post", "comment", "user")) {
            "Loại nội dung báo cáo không hợp lệ."
        }

        require(targetId.isNotBlank()) {
            "Không tìm thấy nội dung cần báo cáo."
        }

        require(reason.trim().length in 5..500) {
            "Lý do báo cáo phải có từ 5 đến 500 ký tự."
        }

        val response = postgrest.rpc(
            function = "submit_content_report",
            parameters = buildJsonObject {
                put("p_target_type", targetType)
                put("p_target_id", targetId)
                put("p_reason", reason.trim())
            }
        )

        return json.decodeFromString<String>(response.data)
    }

    // Admin lấy danh sách báo cáo theo trạng thái.
    suspend fun getReports(
        status: String = "pending",
        limit: Int = 50,
        offset: Int = 0
    ): List<Report> {
        require(status in listOf("all", "pending", "resolved")) {
            "Trạng thái báo cáo không hợp lệ."
        }

        val response = postgrest.rpc(
            function = "admin_list_reports",
            parameters = buildJsonObject {
                put("p_status", status)
                put("p_limit", limit.coerceIn(1, 100))
                put("p_offset", offset.coerceAtLeast(0))
            }
        )

        return json.decodeFromString(response.data)
    }

    // Admin đánh dấu báo cáo đã xử lý.
    suspend fun resolveReport(reportId: String): Boolean {
        val response = postgrest.rpc(
            function = "admin_resolve_report",
            parameters = buildJsonObject {
                put("p_report_id", reportId)
            }
        )

        return json.decodeFromString(response.data)
    }

    // Lấy thống kê báo cáo thật từ Supabase.
    suspend fun getReportStats(): ReportStats {
        val response = postgrest.rpc(
            function = "admin_get_report_stats"
        )

        return json.decodeFromString(response.data)
    }
}
