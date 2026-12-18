package org.pianojockl.giteahub.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Compact relative timestamp used on favorite cards. */
fun relativeTime(epochMs: Long?, now: Long = System.currentTimeMillis()): String {
    if (epochMs == null || epochMs <= 0L) return "unknown"
    val delta = (now - epochMs).coerceAtLeast(0L)
    val minutes = delta / 60_000
    val hours = delta / 3_600_000
    val days = delta / 86_400_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        hours < 24 -> "${hours}h ago"
        days < 30 -> "${days}d ago"
        days < 365 -> "${days / 30}mo ago"
        else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(epochMs))
    }
}
