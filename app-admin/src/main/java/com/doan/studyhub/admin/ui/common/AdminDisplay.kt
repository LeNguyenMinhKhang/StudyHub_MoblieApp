package com.doan.studyhub.admin.ui.common

import android.widget.ImageView
import com.bumptech.glide.Glide
import com.doan.studyhub.admin.R
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Cách hiển thị dùng chung cho các màn quản trị. */
object AdminDisplay {

    /** Giờ UTC của server -> "26/12/2026 19:05" theo giờ máy; giữ nguyên chuỗi nếu không đọc được. */
    fun dateTime(value: String): String {
        val parsed = try {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .parse(value.replace(" ", "T").take(19))
        } catch (_: ParseException) {
            null
        } ?: return value
        return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(parsed)
    }

    fun loadAvatar(view: ImageView, url: String?) {
        Glide.with(view)
            .load(url?.takeIf { it.isNotBlank() })
            .placeholder(R.drawable.avatar_placeholder)
            .error(R.drawable.avatar_placeholder)
            .fallback(R.drawable.avatar_placeholder)
            .circleCrop()
            .into(view)
    }
}
