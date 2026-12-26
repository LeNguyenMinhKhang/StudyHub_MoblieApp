package com.doan.studyhub.user.ui.notification

import android.content.Context
import com.doan.studyhub.core.data.model.AppNotification
import com.doan.studyhub.core.data.model.NotificationTemplates
import com.doan.studyhub.user.R

/** Sentence for one inbox row. Plain text only: actor names are never interpreted as markup. */
internal fun notificationText(context: Context, item: AppNotification): String {
    val name = item.actor?.displayName?.takeIf { it.isNotBlank() } ?: context.getString(R.string.notification_someone)
    return context.getString(notificationTemplate(item), name)
}

/** Unknown types/template versions fall back to a safe generic sentence. */
private fun notificationTemplate(item: AppNotification) = if (!NotificationTemplates.isSupported(item)) {
    R.string.notification_generic
} else when (item.type) {
    "friend_request" -> R.string.notification_friend_request
    "friend_accept" -> R.string.notification_friend_accept
    "like" -> R.string.notification_like
    "new_post" -> R.string.notification_new_post
    else -> R.string.notification_comment
}
