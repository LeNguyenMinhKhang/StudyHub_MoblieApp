
package com.doan.studyhub.admin.ui.reports

import android.widget.TextView
import com.doan.studyhub.admin.R
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.doan.studyhub.admin.databinding.FragmentReportsBinding
import com.doan.studyhub.core.data.model.Report
import kotlinx.coroutines.launch

class ReportsFragment : Fragment() {

    private var _binding: FragmentReportsBinding? = null
    private val binding get() = requireNotNull(_binding)

    private lateinit var viewModel: AdminReportViewModel
    private lateinit var reportAdapter: AdminReportAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReportsBinding.inflate(
            inflater,
            container,
            false
        )
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewModel = ViewModelProvider(this)[AdminReportViewModel::class.java]

        setupTabs()
        setupRecyclerView()
        observeViewModel()

        binding.tvReportsError.setOnClickListener {
            viewModel.refresh()
        }

        viewModel.loadReports()
    }

    private fun setupTabs() {
        binding.tabReportStatus.apply {
            addTab(newTab().setText("Tất cả"))
            addTab(newTab().setText("Chờ xử lý"))
            addTab(newTab().setText("Đã xử lý"))

            getTabAt(1)?.select()

            addOnTabSelectedListener(
                object : com.google.android.material.tabs.TabLayout.OnTabSelectedListener {

                    override fun onTabSelected(
                        tab: com.google.android.material.tabs.TabLayout.Tab
                    ) {
                        val status = when (tab.position) {
                            0 -> "all"
                            1 -> "pending"
                            else -> "resolved"
                        }

                        viewModel.selectStatus(status)
                    }

                    override fun onTabUnselected(
                        tab: com.google.android.material.tabs.TabLayout.Tab
                    ) = Unit

                    override fun onTabReselected(
                        tab: com.google.android.material.tabs.TabLayout.Tab
                    ) {
                        viewModel.refresh()
                    }
                }
            )
        }
    }

    private fun setupRecyclerView() {
        reportAdapter = AdminReportAdapter(
            onDetailClick = { report ->
                showReportDetail(report)
            },
            onResolveClick = { report ->
                showResolveConfirmation(report)
            }
        )

        binding.rvReports.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = reportAdapter
        }
    }

    private fun observeViewModel() {

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.reports.collect { reports ->
                reportAdapter.submitList(reports)
                updateEmptyState()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.stats.collect { stats ->
                binding.tvReportSummary.text =
                    "Tổng: ${stats.total}  |  " +
                            "Chờ xử lý: ${stats.pending}  |  " +
                            "Đã xử lý: ${stats.resolved}"
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.isLoading.collect { loading ->
                binding.pbReportsLoading.visibility =
                    if (loading) View.VISIBLE else View.GONE

                updateEmptyState()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.error.collect { message ->
                binding.tvReportsError.visibility =
                    if (message != null) View.VISIBLE else View.GONE

                binding.tvReportsError.text =
                    message?.let { "$it\nNhấn vào đây để thử lại." } ?: ""

                updateEmptyState()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.loadingReportId.collect { reportId ->
                reportAdapter.setLoadingReport(reportId)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.actionSuccess.collect { message ->
                if (message != null) {
                    Toast.makeText(
                        requireContext(),
                        message,
                        Toast.LENGTH_SHORT
                    ).show()

                    viewModel.clearMessages()
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.actionError.collect { message ->
                if (message != null) {
                    Toast.makeText(
                        requireContext(),
                        message,
                        Toast.LENGTH_LONG
                    ).show()

                    viewModel.clearMessages()
                }
            }
        }
    }

    private fun updateEmptyState() {
        val isEmpty = viewModel.reports.value.isEmpty()
        val isLoading = viewModel.isLoading.value
        val hasError = viewModel.error.value != null

        binding.tvReportsEmpty.visibility =
            if (isEmpty && !isLoading && !hasError) {
                View.VISIBLE
            } else {
                View.GONE
            }
    }


    private fun showReportDetail(report: Report) {
        val typeLabel = when (report.targetType) {
            "post" -> "Bài viết"
            "comment" -> "Bình luận"
            "user" -> "Người dùng"
            else -> report.targetType
        }

        val reporter =
            report.reporterDisplayName
                ?.takeIf { it.isNotBlank() }
                ?: report.reporterUsername
                ?: report.reporterId

        val targetOwner =
            report.targetOwnerDisplayName
                ?.takeIf { it.isNotBlank() }
                ?: report.targetOwnerUsername
                ?: "Không xác định"

        val status =
            if (report.status == "pending") "Chờ xử lý"
            else "Đã xử lý"

        val dialogView = layoutInflater.inflate(
            R.layout.dialog_admin_report_detail,
            null
        )

        dialogView.findViewById<TextView>(R.id.tvReportDetailType).text =
            "Loại báo cáo: $typeLabel"

        dialogView.findViewById<TextView>(R.id.tvReportDetailStatus).apply {
            text = status
            if (report.status == "pending") {
                setTextColor(
                    androidx.core.content.ContextCompat.getColor(
                        requireContext(),
                        R.color.warning
                    )
                )
            } else {
                setTextColor(
                    androidx.core.content.ContextCompat.getColor(
                        requireContext(),
                        R.color.success
                    )
                )
            }
        }

        dialogView.findViewById<TextView>(R.id.tvReportDetailReporter).text =
            reporter

        dialogView.findViewById<TextView>(R.id.tvReportDetailTargetOwner).text =
            targetOwner

        dialogView.findViewById<TextView>(R.id.tvReportDetailTarget).text =
            report.targetPreview ?: "Không có nội dung xem trước"

        dialogView.findViewById<TextView>(R.id.tvReportDetailReason).text =
            report.reason

        dialogView.findViewById<TextView>(R.id.tvReportDetailDate).text =
            report.createdAt.replace("T", " ").take(16)

        AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .setPositiveButton("Đóng", null)
            .show()
    }


    private fun showResolveConfirmation(report: Report) {
        AlertDialog.Builder(requireContext())
            .setTitle("Xử lý báo cáo")
            .setMessage(
                "Bạn có chắc chắn muốn đánh dấu báo cáo này là đã xử lý không?"
            )
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xác nhận") { _, _ ->
                viewModel.resolveReport(report.reportId)
            }
            .show()
    }

    override fun onDestroyView() {
        binding.rvReports.adapter = null
        _binding = null
        super.onDestroyView()
    }
}
