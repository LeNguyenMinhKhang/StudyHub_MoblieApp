package com.doan.studyhub.admin.ui.subjects

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.doan.studyhub.admin.R
import com.doan.studyhub.admin.databinding.ItemAdminSubjectBinding
import com.doan.studyhub.core.data.model.Subject

class AdminSubjectAdapter(
    private val onSubjectClick: (Subject) -> Unit,
    private val onToggleStatusClick: (Subject) -> Unit
) : ListAdapter<Subject, AdminSubjectAdapter.SubjectViewHolder>(DiffCallback) {

    inner class SubjectViewHolder(
        private val binding: ItemAdminSubjectBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(subject: Subject) = with(binding) {
            val context = root.context

            tvSubjectInitial.text = subject.name.take(1).uppercase().ifBlank { "M" }
            tvSubjectName.text = subject.name
            tvSubjectDescription.text =
                subject.description?.takeIf { it.isNotBlank() } ?: "Chưa có mô tả"

            // Nhãn trạng thái
            tvSubjectStatus.text =
                if (subject.isActive) "Đang hoạt động" else "Ngừng hoạt động"
            tvSubjectStatus.setTextColor(
                context.getColor(if (subject.isActive) R.color.on_secondary_container else R.color.text_secondary)
            )
            tvSubjectStatus.backgroundTintList = ColorStateList.valueOf(
                context.getColor(if (subject.isActive) R.color.secondary_container else R.color.surface_variant)
            )

            // Nút đổi trạng thái
            btnToggleSubject.text =
                if (subject.isActive) "Ngừng hoạt động" else "Kích hoạt lại"
            btnToggleSubject.setTextColor(
                context.getColor(if (subject.isActive) R.color.error else R.color.primary)
            )

            root.setOnClickListener { onSubjectClick(subject) }
            btnToggleSubject.setOnClickListener { onToggleStatusClick(subject) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SubjectViewHolder {
        val binding = ItemAdminSubjectBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return SubjectViewHolder(binding)
    }

    override fun onBindViewHolder(holder: SubjectViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    private object DiffCallback : DiffUtil.ItemCallback<Subject>() {
        override fun areItemsTheSame(oldItem: Subject, newItem: Subject) =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: Subject, newItem: Subject) =
            oldItem == newItem
    }
}
