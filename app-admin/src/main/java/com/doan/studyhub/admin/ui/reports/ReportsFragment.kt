
package com.doan.studyhub.admin.ui.reports

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.doan.studyhub.admin.databinding.DialogAdminReportDetailBinding
import com.doan.studyhub.admin.databinding.FragmentReportsBinding
import com.doan.studyhub.admin.ui.common.AdminDisplay
import com.doan.studyhub.core.data.model.Report
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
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
                binding.tvReportTotal.text = stats.total.toString()
                binding.tvReportPending.text = stats.pending.toString()
                binding.tvReportResolved.text = stats.resolved.toString()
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

        val isPending = report.status == "pending"

        val detail = DialogAdminReportDetailBinding.inflate(layoutInflater)
        with(detail) {
            tvReportDetailType.text = "Báo cáo ${typeLabel.lowercase()}"
            tvReportDetailStatus.text = if (isPending) "Chờ xử lý" else "Đã xử lý"
            AdminReportAdapter.styleStatus(tvReportDetailStatus, isPending)
            tvReportDetailReporter.text = reporter
            tvReportDetailTargetOwner.text = targetOwner
            tvReportDetailTarget.text = report.targetPreview ?: "Không có nội dung xem trước"
            tvReportDetailReason.text = report.reason
            tvReportDetailDate.text = AdminDisplay.dateTime(report.createdAt)
        }

        val dialog = BottomSheetDialog(requireContext())
        detail.btnReportDetailClose.setOnClickListener { dialog.dismiss() }
        dialog.setContentView(detail.root)
        dialog.behavior.skipCollapsed = true
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.show()
    }

    private fun showResolveConfirmation(report: Report) {
        MaterialAlertDialogBuilder(requireContext())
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
