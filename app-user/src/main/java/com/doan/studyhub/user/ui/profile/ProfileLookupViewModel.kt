package com.doan.studyhub.user.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.repository.ProfileRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

sealed interface ProfileLookupEvent {
    data class Found(val profileId: String) : ProfileLookupEvent
    data object NotFound : ProfileLookupEvent
    data class Failed(val message: String) : ProfileLookupEvent
}

class ProfileLookupViewModel(
    private val repository: ProfileRepository = ProfileRepository()
) : ViewModel() {
    private val mutableSearching = MutableStateFlow(false)
    val searching = mutableSearching.asStateFlow()

    private val eventChannel = Channel<ProfileLookupEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    fun find(username: String) {
        if (mutableSearching.value) return
        mutableSearching.value = true

        viewModelScope.launch {
            val event = when (val result = repository.findByUsername(username)) {
                is ApiResponse.Success ->
                    result.data?.let { ProfileLookupEvent.Found(it.id) } ?: ProfileLookupEvent.NotFound

                is ApiResponse.Failure -> ProfileLookupEvent.Failed(result.error.message)
            }
            eventChannel.send(event)
            mutableSearching.value = false
        }
    }
}
