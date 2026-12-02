package com.doan.studyhub.user.ui.chat

import android.content.Context
import com.doan.studyhub.core.data.model.ChatMessage
import com.doan.studyhub.user.R
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val URL_EXTRACT_REGEX = Regex(
    """(?i)\b((?:https?://|www\.)[^\s<>()\[\]{}"']+)"""
)

private val HOST_VALIDATE_REGEX = Regex(
    """^(?:[a-zA-Z0-9-]+\.)+[a-zA-Z]{2,}(?::\d{1,5})?(?:/.*)?$|^localhost(?::\d{1,5})?(?:/.*)?$"""
)

/**
 * Validates and normalizes user-entered URLs, adding `https://` when omitted.
 * Returns null if the input is blank or not a valid HTTP/HTTPS web address.
 */
fun normalizeChatUrl(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isBlank() || trimmed.contains(" ")) return null

    val candidate = when {
        trimmed.startsWith("https://", ignoreCase = true) -> "https://" + trimmed.substring(8)
        trimmed.startsWith("http://", ignoreCase = true) -> "http://" + trimmed.substring(7)
        trimmed.contains("://") -> return null
        else -> "https://$trimmed"
    }

    return try {
        val uri = URI(candidate)
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        val host = uri.host
        if ((scheme == "http" || scheme == "https") && !host.isNullOrBlank() && HOST_VALIDATE_REGEX.matches(host)) {
            uri.toString()
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }
}

/** Extracts the first HTTP/HTTPS or `www.` URL embedded in free-form message text. */
fun extractFirstUrl(text: String?): String? {
    if (text.isNullOrBlank()) return null
    val match = URL_EXTRACT_REGEX.find(text) ?: return null
    val raw = match.groupValues[1].trimEnd('.', ',', ';', ')', '!', '?')
    return normalizeChatUrl(raw)
}

/** Extracts a concise display host name (e.g. `studyhub.edu.vn`) from a URL. */
fun extractDomain(url: String): String {
    return try {
        val host = URI(normalizeChatUrl(url) ?: url).host.orEmpty()
        host.removePrefix("www.").ifBlank { url }
    } catch (_: Exception) {
        url
    }
}

/** Resolves the clickable URL of a chat message if it is a link or text containing a URL. */
fun resolveMessageUrl(message: ChatMessage): String? {
    if (message.isRecalled) return null
    if (message.type == "link" && !message.fileUrl.isNullOrBlank()) {
        return normalizeChatUrl(message.fileUrl) ?: message.fileUrl
    }
    if (message.type == "text") {
        return extractFirstUrl(message.content)
    }
    return null
}

/** Formats online / relative last-seen text for the peer status subtitle. */
fun formatPresenceText(context: Context, isOnline: Boolean, lastSeenAt: String?): String {
    if (isOnline) return context.getString(R.string.chat_online)
    val millis = parseChatTime(lastSeenAt) ?: return context.getString(R.string.chat_offline)
    val diffMs = (System.currentTimeMillis() - millis).coerceAtLeast(0L)
    val minutes = (diffMs / 60_000L).toInt()
    val hours = (diffMs / 3_600_000L).toInt()

    return when {
        minutes < 2 -> context.getString(R.string.chat_last_seen_just_now)
        minutes < 60 -> context.getString(R.string.chat_last_seen_minutes, minutes)
        hours < 24 -> context.getString(R.string.chat_last_seen_hours, hours)
        else -> {
            val dateText = SimpleDateFormat("HH:mm dd/MM", Locale.getDefault()).format(Date(millis))
            context.getString(R.string.chat_last_seen_date, dateText)
        }
    }
}

/** Single-line summary used by pinned message banners, previews, and message manager lists. */
fun messagePreviewSnippet(context: Context, message: ChatMessage): String {
    if (message.isRecalled) return context.getString(R.string.chat_recalled_text)
    return when (message.type) {
        "image" -> "[Hình ảnh]"
        "document", "file" -> {
            val doc = parseDocumentInfo(message.content)
            "[Tài liệu] ${doc.name}"
        }
        "link" -> {
            val label = message.content?.takeIf { it.isNotBlank() }
                ?: message.fileUrl?.let { extractDomain(it) }
                ?: context.getString(R.string.chat_link_preview_label)
            "🔗 $label"
        }
        else -> message.content.orEmpty()
    }
}
