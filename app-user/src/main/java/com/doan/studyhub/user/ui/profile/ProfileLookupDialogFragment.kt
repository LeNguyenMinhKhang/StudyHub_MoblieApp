package com.doan.studyhub.user.ui.profile

import android.app.Dialog
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.doan.studyhub.user.R
import kotlinx.coroutines.launch

class ProfileLookupDialogFragment : DialogFragment() {
    private val viewModel: ProfileLookupViewModel by viewModels()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val input = EditText(requireContext()).apply {
            hint = getString(R.string.profile_lookup_hint)
            isSingleLine = true
            setPadding(36, 16, 36, 16)
        }
        val content = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            addView(input)
        }
        val progress = ProgressBar(requireContext()).apply { isVisible = false }
        content.addView(progress)
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle(R.string.profile_lookup_title)
            .setView(content)
            .setPositiveButton(R.string.profile_lookup_action, null)
            .setNegativeButton(R.string.profile_cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val username = input.text.toString().trim()
                if (username.isEmpty()) {
                    input.error = getString(R.string.profile_lookup_hint)
                } else {
                    viewModel.find(username)
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.searching.collect { searching ->
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = !searching
                        progress.isVisible = searching
                    }
                }
                launch {
                    viewModel.events.collect { event ->
                        when (event) {
                            is ProfileLookupEvent.Found -> {
                                setFragmentResult(RESULT_KEY, bundleOf(RESULT_PROFILE_ID to event.profileId))
                                dismiss()
                            }
                            ProfileLookupEvent.NotFound -> input.error = getString(R.string.profile_unavailable)
                            is ProfileLookupEvent.Failed -> input.error = event.message
                        }
                    }
                }
            }
        }
        return dialog
    }

    companion object {
        const val RESULT_KEY = "profile_lookup"
        const val RESULT_PROFILE_ID = "profile_id"
    }
}
