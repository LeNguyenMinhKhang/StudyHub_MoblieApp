package com.doan.studyhub.user.ui.subject

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.doan.studyhub.user.R
import kotlinx.coroutines.launch

class Subject : Fragment() {

    private val viewModel: SubjectViewModel by viewModels()

    private lateinit var adapter: SubjectAdapter
    private lateinit var searchInput: EditText
    private lateinit var countText: TextView
    private lateinit var progress: ProgressBar
    private lateinit var errorText: TextView
    private lateinit var emptyText: TextView
    private lateinit var retryButton: Button

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(
            R.layout.fragment_subject,
            container,
            false
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        searchInput = view.findViewById(R.id.edtSearchSubject)
        countText = view.findViewById(R.id.txtSubjectCount)
        progress = view.findViewById(R.id.progressSubjects)
        errorText = view.findViewById(R.id.txtSubjectError)
        emptyText = view.findViewById(R.id.txtSubjectEmpty)
        retryButton = view.findViewById(R.id.btnRetrySubjects)

        val recyclerView =
            view.findViewById<RecyclerView>(R.id.rvSubjects)

        adapter = SubjectAdapter(
            onSubjectClick = { subject ->
                parentFragmentManager.beginTransaction()
                    .replace(
                        R.id.containerMain,
                        SubjectDetailFragment.newInstance(subject.id)
                    )
                    .addToBackStack(null)
                    .commit()
            },
            onFollowClick = viewModel::toggleFollow
        )

        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        recyclerView.adapter = adapter

        searchInput.doAfterTextChanged { text ->
            viewModel.search(text?.toString().orEmpty())
        }

        retryButton.setOnClickListener {
            viewModel.load()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.uiState.collect(::render) }
                launch {
                    viewModel.messages.collect {
                        Toast.makeText(requireContext(), it, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        viewModel.load()
    }

    private fun render(state: SubjectUiState) {
        val subjects = state.shown

        progress.isVisible = state.loading
        errorText.isVisible = state.error != null
        errorText.text = state.error
        retryButton.isVisible = state.error != null
        emptyText.isVisible = subjects.isEmpty() && !state.loading && state.error == null

        countText.text = "${subjects.size} môn"
        adapter.submitData(subjects, state.followedIds)
    }
}
