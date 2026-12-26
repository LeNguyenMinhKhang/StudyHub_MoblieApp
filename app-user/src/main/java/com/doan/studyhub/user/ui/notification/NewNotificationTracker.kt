package com.doan.studyhub.user.ui.notification

import com.doan.studyhub.core.data.model.AppNotification
import com.doan.studyhub.core.data.model.NotificationPage

/**
 * Picks the unread rows that arrived since the previous read of the inbox's first page.
 * The first read of a session only sets the baseline, so old unread rows are never replayed.
 * Not thread-safe: use it from a single collector.
 */
internal class NewNotificationTracker {
    private var owner: String? = null
    private var known: Set<String>? = null
    /** Oldest row of the last full page; older rows that surface later are not new. */
    private var floor: String? = null

    fun accept(owner: String, page: NotificationPage): List<AppNotification> {
        if (owner != this.owner) {
            this.owner = owner
            known = null
        }
        val before = known
        val oldest = floor
        known = before.orEmpty() + page.items.map { it.id }
        // Server timestamps are ISO-8601 in UTC, so they compare as text.
        floor = if (page.nextCursor == null) null else page.items.minOfOrNull { it.createdAt }
        if (before == null) return emptyList()
        return page.items.filter { !it.isRead && it.id !in before && (oldest == null || it.createdAt >= oldest) }
    }
}
