package com.doan.studyhub.user.ui.notification

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Hand-off of a tapped inbox notification from MainActivity to Home, which opens it once the user
 * is signed in. Only the id travels: the server decides what it may open. Consumed exactly once.
 */
internal object NotificationDeepLink {
    private const val ACTION_OPEN = "com.doan.studyhub.user.action.OPEN_NOTIFICATION"
    private const val EXTRA_ID = "notification_id"

    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending

    fun write(intent: Intent, id: String): Intent = intent.setAction(ACTION_OPEN).putExtra(EXTRA_ID, id)

    fun post(intent: Intent?) {
        if (intent?.action == ACTION_OPEN) intent.getStringExtra(EXTRA_ID)?.let { _pending.value = it }
    }

    fun consume(id: String) { _pending.compareAndSet(id, null) }
}
