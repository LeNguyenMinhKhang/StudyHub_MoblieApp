package com.doan.studyhub.user.ui.post

import android.widget.ImageView
import androidx.fragment.app.Fragment
import com.bumptech.glide.Glide

/** Hiển thị ảnh bài viết đầy đủ, đúng tỉ lệ gốc (không cắt, không méo). */
object PostImageLoader {

    // Chặn chiều cao bitmap để ảnh quá dài không vượt giới hạn vẽ của thiết bị.
    private const val MAX_HEIGHT_PX = 4096

    fun show(fragment: Fragment, view: ImageView, url: String) {
        // Kích thước cố định: nếu để Glide tự đo, view tái sử dụng khi cuộn
        // sẽ trả về khung của ảnh trước đó.
        Glide.with(fragment)
            .load(url)
            .override(view.resources.displayMetrics.widthPixels, MAX_HEIGHT_PX)
            .fitCenter()
            .into(view)
    }
}
