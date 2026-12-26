package com.doan.studyhub.user.ui.common

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Hiển thị thời gian bằng tiếng Việt, không phụ thuộc ngôn ngữ của máy. */
object TimeText {

    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR

    private val isoDate = Regex("(\\d{4})-(\\d{2})-(\\d{2}).*")

    /** "Vừa xong", "5 phút trước", "3 giờ trước", "6 ngày trước", rồi đến ngày tháng. */
    fun relative(createdAt: String?, now: Long = System.currentTimeMillis()): String {
        val millis = parseUtc(createdAt) ?: return ""
        val elapsed = now - millis
        return when {
            elapsed < MINUTE -> "Vừa xong"
            elapsed < HOUR -> "${elapsed / MINUTE} phút trước"
            elapsed < DAY -> "${elapsed / HOUR} giờ trước"
            elapsed < 7 * DAY -> "${elapsed / DAY} ngày trước"
            else -> {
                val pattern = if (yearOf(millis) == yearOf(now)) "dd/MM" else "dd/MM/yyyy"
                SimpleDateFormat(pattern, Locale.US).format(Date(millis))
            }
        }
    }

    /** "2026-12-20T..." -> "20/12/2026"; rỗng khi không đúng định dạng. */
    fun date(createdAt: String?): String {
        val (year, month, day) = isoDate.matchEntire(createdAt.orEmpty())?.destructured ?: return ""
        return "$day/$month/$year"
    }

    private fun yearOf(millis: Long): Int =
        Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.YEAR)

    private fun parseUtc(value: String?): Long? {
        if (value == null || value.length < 19) return null
        return try {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .parse(value.take(19))?.time
        } catch (_: ParseException) {
            null
        }
    }
}
