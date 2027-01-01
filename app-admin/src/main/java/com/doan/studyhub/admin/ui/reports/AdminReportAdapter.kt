
package com.doan.studyhub.admin.ui.reports

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.doan.studyhub.admin.R
import com.doan.studyhub.admin.databinding.ItemAdminReportBinding
import com.doan.studyhub.admin.ui.common.AdminDisplay
import com.doan.studyhub.core.data.model.Report

class AdminReportAdapter(
    private val onDetailClick: (Report) -> Unit,
    private val onResolveClick: (Report) -> Unit
) : RecyclerView.Adapter<AdminReportAdapter.ReportViewHolder>() {

    private val reports = mutableListOf<Report>()
    private var loadingReportId: String? = null

    fun submitList(newReports: List<Report>) {
        reports.clear()
        reports.addAll(newReports)
        notifyDataSetChanged()
    }

    fun setLoadingReport(reportId: String?) {
        loadingReportId = reportId
        notifyDataSetChanged()
    }

    inner class ReportViewHolder(
        private val binding: ItemAdminReportBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(report: Report) = with(binding) {
            val typeLabel = when (report.targetType) {
                "post" -> "Báo cáo bài viết"
                "comment" -> "Báo cáo bình luận"
                "user" -> "Báo cáo người dùng"
                else -> "Báo cáo nội dung"
            }

            tvReportType.text = typeLabel

            val isPending = report.status == "pending"

            tvReportStatus.text =
                if (isPending) "Chờ xử lý" else "Đã xử lý"

            styleStatus(tvReportStatus, isPending)

            val reporterName =
                report.reporterDisplayName
                    ?.takeIf { it.isNotBlank() }
                    ?: report.reporterUsername
                    ?: report.reporterId

            tvReportReporter.text = "Người báo cáo: $reporterName"

            tvReportTarget.text = previewText(report)

            tvReportReason.text = report.reason

            tvReportDate.text = AdminDisplay.dateTime(report.createdAt)

            val isLoading = loadingReportId == report.reportId

            btnResolveReport.visibility =
                if (isPending) View.VISIBLE else View.GONE

            btnResolveReport.isEnabled = !isLoading
            btnResolveReport.alpha = if (isLoading) 0.5f else 1f
            btnResolveReport.text =
                if (isLoading) "Đang xử lý..." else "Đã xử lý"

            btnReportDetail.setOnClickListener {
                onDetailClick(report)
            }

            btnResolveReport.setOnClickListener {
                if (isPending && !isLoading) {
                    onResolveClick(report)
                }
            }

            root.setOnClickListener {
                onDetailClick(report)
            }
        }
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ReportViewHolder {
        val binding = ItemAdminReportBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ReportViewHolder(binding)
    }

    override fun onBindViewHolder(
        holder: ReportViewHolder,
        position: Int
    ) {
        holder.bind(reports[position])
    }

    override fun getItemCount(): Int = reports.size

    companion object {
        fun previewText(report: Report): String = when {
            !report.targetExists -> "Nội dung này đã bị xóa"
            report.targetPreview.isNullOrBlank() -> "Không có nội dung xem trước"
            else -> report.targetPreview.orEmpty()
        }

        /** Vàng khi chờ xử lý, xanh khi đã xử lý. */
        fun styleStatus(view: TextView, isPending: Boolean) {
            val context = view.context
            view.setTextColor(
                context.getColor(if (isPending) R.color.on_accent else R.color.on_secondary_container)
            )
            view.backgroundTintList = ColorStateList.valueOf(
                context.getColor(if (isPending) R.color.warning_container else R.color.secondary_container)
            )
        }
    }
}
