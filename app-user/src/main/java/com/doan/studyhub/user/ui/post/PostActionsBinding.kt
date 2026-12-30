package com.doan.studyhub.user.ui.post

import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.doan.studyhub.user.ui.auth.AuthViewModel
import kotlinx.coroutines.launch

/** Nối danh sách bài viết trên màn hình với [PostActions] trong ViewModel của màn đó. */
fun Fragment.bindPostActions(adapter: PostAdapter, actions: PostActions, auth: AuthViewModel) {
    viewLifecycleOwner.lifecycleScope.launch {
        viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch {
                auth.uiState.collect { state ->
                    adapter.updateCurrentUser(state.profile?.id ?: actions.currentUserId, state.profile)
                }
            }
            launch { actions.reacting.collect(adapter::updateReacting) }
            launch { actions.events.collect(::showPostEvent) }
        }
    }
}

private fun Fragment.showPostEvent(event: PostEvent) {
    when (event) {
        is PostEvent.Message -> Toast.makeText(requireContext(), event.text, Toast.LENGTH_SHORT).show()
        PostEvent.Deleted -> Toast.makeText(requireContext(), "Đã xóa bài viết", Toast.LENGTH_SHORT).show()
        is PostEvent.Reactors -> showReactors(event)
        is PostEvent.Saved -> Unit // Nút Lưu trên bài viết đã tự đổi.
    }
}

private fun Fragment.showReactors(event: PostEvent.Reactors) {
    val title = reactionOption(event.reactionType)?.let { "Người đã ${it.label}" } ?: "Tất cả cảm xúc"

    val rows = event.people.map { person ->
        val emoji = reactionOption(person.reactionType)?.emoji ?: "👍"
        val name = person.displayName.ifBlank { person.username }
        "$emoji  $name  (@${person.username})"
    }.toTypedArray()

    AlertDialog.Builder(requireContext())
        .setTitle(title)
        .setItems(rows, null)
        .setPositiveButton("Đóng", null)
        .show()
}
