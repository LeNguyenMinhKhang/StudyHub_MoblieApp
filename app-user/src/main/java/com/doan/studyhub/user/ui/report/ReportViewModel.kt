package com.doan.studyhub.user.ui.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.repository.ReportRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

sealed interface ReportEvent {
    data object Sent : ReportEvent
    data class Failed(val message: String) : ReportEvent
}

class ReportViewModel(
    private val repository: ReportRepository = ReportRepository(),
    externalScope: CoroutineScope? = null
) : ViewModel() {
    private val scope = externalScope ?: viewModelScope
    private val mutableSending = MutableStateFlow(false)
    val sending = mutableSending.asStateFlow()

    private val eventChannel = Channel<ReportEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    fun submit(targetType: String, targetId: String, reason: String) {
        if (mutableSending.value) return
        mutableSending.value = true

        scope.launch {
            val event = when (val result = repository.submitReport(targetType, targetId, reason)) {
                is ApiResponse.Success -> ReportEvent.Sent
                is ApiResponse.Failure -> ReportEvent.Failed(result.error.message)
            }
            eventChannel.send(event)
            mutableSending.value = false
        }
    }
}
