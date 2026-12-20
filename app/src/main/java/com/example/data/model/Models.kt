package com.example.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class DialerContact(
    val id: Long,
    val displayName: String,
    val phoneNumber: String,
    val normalizedNumber: String,
    val phoneTypeLabel: String,
    val isStarred: Boolean,
    val t9NameIndex: String,
    val photoUri: String? = null,
)

enum class CallDirection {
    INCOMING,
    OUTGOING,
    MISSED,
    REJECTED,
    BLOCKED,
}

@Immutable
data class CallLogEntry(
    val id: Long,
    val phoneNumber: String,
    val normalizedNumber: String,
    val cachedName: String?,
    val direction: CallDirection,
    val timestampMs: Long,
    val durationSeconds: Long,
)

@Immutable
data class RecordingUiItem(
    val id: Long,
    val phoneNumber: String,
    val normalizedNumber: String,
    val contactName: String,
    val filePath: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val createdAt: Long,
    val callType: String,
    val audioSourceUsed: String,
    val isFavorite: Boolean,
)

@Immutable
data class ContactRecordingGroup(
    val normalizedNumber: String,
    val displayName: String,
    val phoneNumber: String,
    val recordings: List<RecordingUiItem>,
    val totalDurationMs: Long,
)

@Immutable
data class PermissionsStatus(
    val hasCallPhone: Boolean = false,
    val hasReadCallLog: Boolean = false,
    val hasReadContacts: Boolean = false,
    val hasRecordAudio: Boolean = false,
    val hasReadPhoneState: Boolean = false,
    val hasNotifications: Boolean = true,
    val hasInstallPackages: Boolean = true,
    val isDefaultDialer: Boolean = false,
) {
    val allCoreGranted: Boolean
        get() = hasCallPhone && hasReadCallLog && hasReadContacts && hasRecordAudio && hasReadPhoneState
}
