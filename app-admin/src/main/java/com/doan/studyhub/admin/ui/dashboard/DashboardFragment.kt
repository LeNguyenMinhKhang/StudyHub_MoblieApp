
package com.doan.studyhub.admin.ui.dashboard

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.doan.studyhub.admin.databinding.FragmentDashboardBinding
import com.doan.studyhub.core.data.repository.ReportRepository
import kotlinx.coroutines.launch

class DashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = requireNotNull(_binding)

    private val reportRepository = ReportRepository()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Các số liệu này sẽ được thay bằng dữ liệu thực
        // khi triển khai API thống kê tương ứng.
        binding.tvStatUsers.text = "--"
        binding.tvStatPosts.text = "--"
        binding.tvStatSubjects.text = "--"
        binding.tvStatReports.text = "..."

        loadReportStats()
    }

    private fun loadReportStats() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val stats = reportRepository.getReportStats()
                binding.tvStatReports.text = stats.pending.toString()
            } catch (e: Exception) {
                binding.tvStatReports.text = "--"
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
