package com.doan.studyhub.user.ui.notification

import com.doan.studyhub.core.data.model.AppNotification
import com.doan.studyhub.core.data.model.NotificationCursor
import com.doan.studyhub.core.data.model.NotificationPage
import org.junit.Assert.assertEquals
import org.junit.Test

class NewNotificationTrackerTest {
    private fun notice(n: Int, read: Boolean = false) =
        AppNotification(id = "n$n", type = "like", isRead = read, createdAt = "2026-12-26T10:00:%02d+00:00".format(n))

    /** Newest first, like the server. [more] marks a full page with older rows behind it. */
    private fun page(vararg items: AppNotification, more: Boolean = false) =
        NotificationPage(items.toList(), if (more) NotificationCursor(items.last().createdAt, items.last().id) else null)

    private fun NewNotificationTracker.ids(owner: String, page: NotificationPage) = accept(owner, page).map { it.id }

    @Test fun firstReadOnlySetsTheBaseline() {
        val tracker = NewNotificationTracker()
        assertEquals(emptyList<String>(), tracker.ids("a", page(notice(2), notice(1))))
        assertEquals(listOf("n3"), tracker.ids("a", page(notice(3), notice(2), notice(1))))
    }

    @Test fun firstNotificationOfAnEmptyInboxIsNew() {
        val tracker = NewNotificationTracker()
        tracker.accept("a", page())
        assertEquals(listOf("n1"), tracker.ids("a", page(notice(1))))
    }

    @Test fun eachRowIsReportedOnceAndReadRowsNever() {
        val tracker = NewNotificationTracker()
        tracker.accept("a", page(notice(1)))
        assertEquals(listOf("n3"), tracker.ids("a", page(notice(3), notice(2, read = true), notice(1))))
        assertEquals(emptyList<String>(), tracker.ids("a", page(notice(3), notice(2), notice(1))))
    }

    @Test fun olderRowSurfacingAfterARemovalIsNotNew() {
        val tracker = NewNotificationTracker()
        tracker.accept("a", page(notice(5), notice(4), more = true))
        // n5 was withdrawn, so the older n3 moves onto the first page.
        assertEquals(emptyList<String>(), tracker.ids("a", page(notice(4), notice(3), more = true)))
        assertEquals(listOf("n6"), tracker.ids("a", page(notice(6), notice(4), more = true)))
    }

    @Test fun switchingAccountStartsANewBaseline() {
        val tracker = NewNotificationTracker()
        tracker.accept("a", page(notice(1)))
        assertEquals(emptyList<String>(), tracker.ids("b", page(notice(9), notice(8))))
        assertEquals(listOf("n10"), tracker.ids("b", page(notice(10), notice(9), notice(8))))
    }
}
