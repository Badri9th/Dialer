package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object PhoneUtils {

    /**
     * Normalizes a phone number for reliable contact-wise matching across formats
     * (e.g. "+1 (555) 123-4567" and "5551234567" -> last 10 digits or stripped digits).
     */
    fun normalizeNumber(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val digitsOnly = raw.filter { it.isDigit() }
        return if (digitsOnly.length > 10) {
            digitsOnly.takeLast(10)
        } else {
            digitsOnly.ifEmpty { raw.trim() }
        }
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatCallSeconds(seconds: Long): String {
        return formatDuration(seconds * 1000L)
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    fun formatRelativeTime(timestampMs: Long): String {
        val now = System.currentTimeMillis()
        val diff = (now - timestampMs).coerceAtLeast(0L)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(diff)
        val hours = TimeUnit.MILLISECONDS.toHours(diff)
        val days = TimeUnit.MILLISECONDS.toDays(diff)
        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestampMs))
            days == 1L -> "Yesterday"
            days < 7 -> SimpleDateFormat("EEE", Locale.getDefault()).format(Date(timestampMs))
            else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestampMs))
        }
    }

    fun formatFullTimestamp(timestampMs: Long): String {
        return SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()).format(Date(timestampMs))
    }

    fun getInitials(name: String?, fallbackNumber: String): String {
        val cleanName = name?.trim().orEmpty()
        if (cleanName.isNotEmpty() && cleanName.any { it.isLetter() }) {
            val parts = cleanName.split(" ").filter { it.isNotBlank() }
            return when {
                parts.size >= 2 -> "${parts.first().first()}${parts.last().first()}".uppercase()
                parts.size == 1 -> parts.first().take(2).uppercase()
                else -> "#"
            }
        }
        return fallbackNumber.filter { it.isDigit() }.takeLast(2).ifEmpty { "#" }
    }

    fun formatDialDisplay(input: String): String {
        if (input.isEmpty()) return ""
        if (input.startsWith("+") || input.contains("*") || input.contains("#") || input.length > 12) {
            return input
        }
        val digits = input.filter { it.isDigit() }
        return when {
            digits.length <= 3 -> digits
            digits.length <= 6 -> "${digits.substring(0, 3)} ${digits.substring(3)}"
            digits.length <= 10 -> "${digits.substring(0, 3)} ${digits.substring(3, 6)} ${digits.substring(6)}"
            else -> input
        }
    }

    /**
     * Strips formatting/text from pasted clipboard content while preserving dialable chars.
     */
    fun sanitizeDialInput(raw: String): String {
        if (raw.isBlank()) return ""
        val trimmed = raw.trim()
        val sb = StringBuilder()
        trimmed.forEach { ch ->
            when {
                ch.isDigit() || ch == '*' || ch == '#' -> sb.append(ch)
                ch == '+' && sb.isEmpty() -> sb.append(ch)
            }
        }
        return sb.toString().take(32)
    }

    /**
     * Safely prepends the active prefix on call placement when the dialed number is a local
     * number (no leading + or 0, no MMI symbols, and at least 6 digits so emergency/short codes
     * like 112, 911, 100 are never modified).
     */
    fun applyAutoPrefix(
        rawNumber: String,
        enabled: Boolean,
        prefix: String,
    ): String {
        val cleaned = rawNumber.trim()
        if (!enabled || cleaned.isEmpty()) return cleaned
        val effectivePrefix = prefix.trim()
        if (effectivePrefix.isEmpty()) return cleaned
        if (cleaned.startsWith("+") || cleaned.startsWith("0")) return cleaned
        if (cleaned.contains('*') || cleaned.contains('#')) return cleaned
        val digitCount = cleaned.count { it.isDigit() }
        if (digitCount < 6) return cleaned
        return if (cleaned.startsWith(effectivePrefix)) cleaned else "$effectivePrefix$cleaned"
    }
}

