
package com.doan.studyhub.core.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Report(
    @SerialName("report_id")
    val reportId: String,

    @SerialName("reporter_id")
    val reporterId: String,

    @SerialName("target_type")
    val targetType: String,

    @SerialName("target_id")
    val targetId: String,

    val reason: String,

    val status: String,

    @SerialName("created_at")
    val createdAt: String,

    @SerialName("reporter_username")
    val reporterUsername: String? = null,

    @SerialName("reporter_display_name")
    val reporterDisplayName: String? = null,

    @SerialName("target_preview")
    val targetPreview: String? = null,

    @SerialName("target_owner_id")
    val targetOwnerId: String? = null,

    @SerialName("target_owner_username")
    val targetOwnerUsername: String? = null,

    @SerialName("target_owner_display_name")
    val targetOwnerDisplayName: String? = null
)

@Serializable
data class ReportStats(
    val total: Int = 0,
    val pending: Int = 0,
    val resolved: Int = 0
)
