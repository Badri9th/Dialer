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

@Entity(tableName = "blocked_numbers")
data class BlockedNumberEntity(
    @PrimaryKey val normalizedNumber: String,
    val phoneNumber: String,
    val displayName: String,
    val blockedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "speed_dials")
data class SpeedDialEntity(
    @PrimaryKey val digit: Int, // 2..9
    val normalizedNumber: String,
    val phoneNumber: String,
    val displayName: String,
    val updatedAt: Long = System.currentTimeMillis(),
)
