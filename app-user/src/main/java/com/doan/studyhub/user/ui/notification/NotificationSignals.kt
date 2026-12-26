package com.doan.studyhub.user.ui.notification

import com.doan.studyhub.core.data.model.NotificationSignal
import com.doan.studyhub.core.data.repository.NotificationRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn

/**
 * The one subscription to the signed-in user's notification channel. The realtime client keeps a
 * single channel per topic, so a second subscriber closing it would silence the first one; Home's
 * badges and [ActivityNotifier] therefore share this flow instead of each opening their own.
 */
internal object NotificationSignals {
    private const val RETRY_DELAY_MS = 5_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val shared: SharedFlow<NotificationSignal> by lazy {
        NotificationRepository().signals()
            .retryWhen { error, _ ->
                if (error is CancellationException) return@retryWhen false
                delay(RETRY_DELAY_MS)
                true
            }
            .shareIn(scope, SharingStarted.WhileSubscribed())
    }
}
