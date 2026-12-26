package com.doan.studyhub.admin.ui.dashboard

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.doan.studyhub.admin.databinding.FragmentDashboardBinding
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

class DashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = requireNotNull(_binding)

    private lateinit var viewModel: DashboardViewModel

    private val numberFormat =
        NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"))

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

        viewModel = ViewModelProvider(this)[DashboardViewModel::class.java]

        binding.tvDashboardError.setOnClickListener {
            viewModel.loadStats()
        }

        observeViewModel()
        viewModel.loadStats()
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            combine(viewModel.stats, viewModel.isLoading, ::Pair)
                .collect { (stats, loading) ->
                    binding.tvStatUsers.text = formatCount(stats.users, loading)
                    binding.tvStatPosts.text = formatCount(stats.posts, loading)
                    binding.tvStatSubjects.text = formatCount(stats.subjects, loading)
                    binding.tvStatReports.text = formatCount(stats.pendingReports, loading)
                }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.error.collect { message ->
                binding.tvDashboardError.visibility =
                    if (message != null) View.VISIBLE else View.GONE

                binding.tvDashboardError.text =
                    message?.let { "$it\nNhấn vào đây để thử lại." } ?: ""
            }
        }
    }

    private fun formatCount(count: Long?, loading: Boolean): String = when {
        count != null -> numberFormat.format(count)
        loading -> "..."
        else -> "--"
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
