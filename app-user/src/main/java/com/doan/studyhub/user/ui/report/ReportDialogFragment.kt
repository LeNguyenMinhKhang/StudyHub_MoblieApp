package com.doan.studyhub.user.ui.report

import android.app.Dialog
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.core.view.setPadding
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

/** Hộp thoại nhập lý do báo cáo bài viết, bình luận hoặc tài khoản. */
class ReportDialogFragment : DialogFragment() {

    private val viewModel: ReportViewModel by viewModels()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val input = EditText(requireContext()).apply {
            hint = "Nhập lý do báo cáo (5–500 ký tự)"
            inputType = InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                    InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 4
            maxLines = 7
            gravity = Gravity.TOP or Gravity.START
            setPadding(16)
        }

        val dialog = AlertDialog.Builder(requireContext())
            .setTitle(requireArguments().getString(ARG_TITLE))
            .setMessage("Vui lòng mô tả lý do bạn muốn báo cáo nội dung này.")
            .setView(input)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Gửi báo cáo", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val reason = input.text.toString().trim()

                if (reason.length !in 5..500) {
                    input.error = "Lý do phải có từ 5 đến 500 ký tự."
                } else {
                    viewModel.submit(
                        targetType = requireArguments().getString(ARG_TARGET_TYPE).orEmpty(),
                        targetId = requireArguments().getString(ARG_TARGET_ID).orEmpty(),
                        reason = reason
                    )
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.sending.collect { sending ->
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = !sending
                    }
                }
                launch { viewModel.events.collect(::handleEvent) }
            }
        }

        return dialog
    }

    private fun handleEvent(event: ReportEvent) {
        val text = when (event) {
            ReportEvent.Sent -> "Đã gửi báo cáo. Cảm ơn bạn đã phản hồi."
            is ReportEvent.Failed -> event.message
        }
        Toast.makeText(requireContext(), text, Toast.LENGTH_LONG).show()

        if (event is ReportEvent.Sent) dismiss()
    }

    companion object {
        private const val ARG_TARGET_TYPE = "target_type"
        private const val ARG_TARGET_ID = "target_id"
        private const val ARG_TITLE = "title"

        /** [targetType] là "post", "comment" hoặc "user". */
        fun show(fragment: Fragment, targetType: String, targetId: String, title: String) {
            if (!fragment.isAdded || targetId.isBlank()) return

            ReportDialogFragment().apply {
                arguments = bundleOf(
                    ARG_TARGET_TYPE to targetType,
                    ARG_TARGET_ID to targetId,
                    ARG_TITLE to title
                )
            }.show(fragment.childFragmentManager, "report")
        }
    }
}
