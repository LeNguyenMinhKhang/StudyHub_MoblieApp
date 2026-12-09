
package com.doan.studyhub.user.ui.report

import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.setPadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.doan.studyhub.core.data.repository.ReportRepository
import com.doan.studyhub.user.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

object ReportDialogHelper {

    fun show(
        fragment: Fragment,
        targetType: String,
        targetId: String,
        title: String
    ) {
        if (!fragment.isAdded || targetId.isBlank()) return

        val context = fragment.requireContext()

        val input = EditText(context).apply {
            hint = "Nhập lý do báo cáo (5–500 ký tự)"
            inputType = InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                    InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 4
            maxLines = 7
            gravity = Gravity.TOP or Gravity.START
            setPadding(16)
        }

        val dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setMessage("Vui lòng mô tả lý do bạn muốn báo cáo nội dung này.")
            .setView(input)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Gửi báo cáo", null)
            .create()

        dialog.setOnShowListener {
            val submitButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)

            submitButton.setOnClickListener {
                val reason = input.text.toString().trim()

                if (reason.length !in 5..500) {
                    input.error = "Lý do phải có từ 5 đến 500 ký tự."
                    return@setOnClickListener
                }

                submitButton.isEnabled = false

                fragment.viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        ReportRepository().submitReport(
                            targetType = targetType,
                            targetId = targetId,
                            reason = reason
                        )

                        if (fragment.isAdded) {
                            Toast.makeText(
                                fragment.requireContext(),
                                "Đã gửi báo cáo. Cảm ơn bạn đã phản hồi.",
                                Toast.LENGTH_LONG
                            ).show()
                        }

                        dialog.dismiss()

                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (fragment.isAdded) {
                            Toast.makeText(
                                fragment.requireContext(),
                                e.message ?: "Không thể gửi báo cáo. Vui lòng thử lại.",
                                Toast.LENGTH_LONG
                            ).show()
                        }

                        submitButton.isEnabled = true
                    }
                }
            }
        }

        dialog.show()
    }
}
