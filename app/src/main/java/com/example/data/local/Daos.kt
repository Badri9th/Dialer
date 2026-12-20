package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ContactRecordingRuleDao {
    @Query("SELECT * FROM contact_recording_rules ORDER BY displayName ASC")
    fun observeAllRules(): Flow<List<ContactRecordingRuleEntity>>

    @Query("SELECT * FROM contact_recording_rules WHERE autoRecord = 1 ORDER BY displayName ASC")
    fun observeEnabledRules(): Flow<List<ContactRecordingRuleEntity>>

    @Query("SELECT autoRecord FROM contact_recording_rules WHERE normalizedNumber = :normalizedNumber LIMIT 1")
    suspend fun isAutoRecordEnabled(normalizedNumber: String): Boolean?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: ContactRecordingRuleEntity)

    @Query("DELETE FROM contact_recording_rules WHERE normalizedNumber = :normalizedNumber")
    suspend fun deleteRule(normalizedNumber: String)
}

@Dao
interface CallRecordingDao {
    @Query("SELECT * FROM call_recordings ORDER BY createdAt DESC")
    fun observeAllRecordings(): Flow<List<CallRecordingEntity>>

    @Query("SELECT * FROM call_recordings WHERE normalizedNumber = :normalizedNumber ORDER BY createdAt DESC")
    fun observeRecordingsForContact(normalizedNumber: String): Flow<List<CallRecordingEntity>>

    @Query("SELECT * FROM call_recordings WHERE isFavorite = 1 ORDER BY createdAt DESC")
    fun observeFavoriteRecordings(): Flow<List<CallRecordingEntity>>

    @Query("SELECT * FROM call_recordings WHERE id = :id LIMIT 1")
    suspend fun getRecordingById(id: Long): CallRecordingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecording(recording: CallRecordingEntity): Long

    @Query("UPDATE call_recordings SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, isFavorite: Boolean)

    @Query("UPDATE call_recordings SET contactName = :name WHERE normalizedNumber = :normalizedNumber")
    suspend fun updateContactName(normalizedNumber: String, name: String)

    @Query("DELETE FROM call_recordings WHERE id = :id")
    suspend fun deleteRecordingById(id: Long)

    @Query("DELETE FROM call_recordings WHERE id IN (:ids)")
    suspend fun deleteRecordingsByIds(ids: List<Long>)

    @Query("DELETE FROM call_recordings")
    suspend fun deleteAllRecordings()
}

@Dao
interface BlockedNumberDao {
    @Query("SELECT * FROM blocked_numbers ORDER BY blockedAt DESC")
    fun observeAllBlocked(): Flow<List<BlockedNumberEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM blocked_numbers WHERE normalizedNumber = :normalizedNumber)")
    suspend fun isBlocked(normalizedNumber: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun blockNumber(entity: BlockedNumberEntity)

    @Query("DELETE FROM blocked_numbers WHERE normalizedNumber = :normalizedNumber")
    suspend fun unblockNumber(normalizedNumber: String)
}

@Dao
interface SpeedDialDao {
    @Query("SELECT * FROM speed_dials ORDER BY digit ASC")
    fun observeAllSpeedDials(): Flow<List<SpeedDialEntity>>

    @Query("SELECT * FROM speed_dials WHERE digit = :digit LIMIT 1")
    suspend fun getByDigit(digit: Int): SpeedDialEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSpeedDial(entity: SpeedDialEntity)

    @Query("DELETE FROM speed_dials WHERE digit = :digit")
    suspend fun deleteByDigit(digit: Int)
}
