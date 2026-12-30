package com.doan.studyhub.user.ui.profile

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.doan.studyhub.core.data.local.AvatarMode
import com.doan.studyhub.core.data.local.AvatarSelection
import com.doan.studyhub.core.data.model.Profile
import com.doan.studyhub.core.data.repository.AvatarRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Ảnh đại diện cần hiện: ảnh lưu trong máy hoặc ảnh trên máy chủ. */
data class AvatarUiState(
    val selection: AvatarSelection = AvatarSelection(AvatarMode.HIDDEN),
    val remoteUrl: String? = null,
    /** Tăng mỗi khi ảnh trong máy đổi, để màn hình vẽ lại dù đường dẫn vẫn như cũ. */
    val revision: Long = 0
)

class AvatarViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AvatarRepository(application)
    private val mutable = MutableStateFlow(AvatarUiState())
    val uiState: StateFlow<AvatarUiState> = mutable.asStateFlow()

    private var profile: Profile? = null
    private var loadJob: Job? = null

    init {
        viewModelScope.launch { repository.revision.collect { reload() } }
    }

    fun show(profile: Profile?) {
        if (profile == this.profile) return
        this.profile = profile
        reload()
    }

    private fun reload() {
        loadJob?.cancel()
        val shown = profile
        // Ẩn ảnh cũ trước, để không hiện nhầm ảnh của người vừa đăng xuất.
        mutable.value = AvatarUiState()
        if (shown == null) return

        loadJob = viewModelScope.launch {
            mutable.value = AvatarUiState(
                selection = repository.selection(shown.id),
                remoteUrl = shown.avatarUrl,
                revision = repository.revision.value
            )
        }
    }
}
