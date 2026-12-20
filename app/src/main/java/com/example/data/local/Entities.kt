package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "contact_recording_rules")
data class ContactRecordingRuleEntity(
    @PrimaryKey val normalizedNumber: String,
    val phoneNumber: String,
    val displayName: String,
    val autoRecord: Boolean,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "call_recordings",
    indices = [
        Index(value = ["normalizedNumber"]),
        Index(value = ["createdAt"]),
    ],
)
data class CallRecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val phoneNumber: String,
    val normalizedNumber: String,
    val contactName: String,
    val filePath: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val callType: String, // INCOMING, OUTGOING, VOICE_CLIP
    val audioSourceUsed: String = "VOICE_COMMUNICATION",
    val isFavorite: Boolean = false,
)
