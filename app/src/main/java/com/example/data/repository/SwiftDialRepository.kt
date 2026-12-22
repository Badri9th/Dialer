package com.example.data.repository

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CallLog
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import com.example.data.local.BlockedNumberDao
import com.example.data.local.BlockedNumberEntity
import com.example.data.local.CallRecordingDao
import com.example.data.local.CallRecordingEntity
import com.example.data.local.ContactRecordingRuleDao
import com.example.data.local.ContactRecordingRuleEntity
import com.example.data.local.SpeedDialDao
import com.example.data.local.SpeedDialEntity
import com.example.data.model.CallDirection
import com.example.data.model.CallLogEntry
import com.example.data.model.ContactAccount
import com.example.data.model.DialerContact
import com.example.data.model.RecordingUiItem
import com.example.data.model.SimAccountInfo
import com.example.util.PhoneUtils
import com.example.util.T9SearchEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class SwiftDialRepository(
    private val context: Context,
    private val ruleDao: ContactRecordingRuleDao,
    private val recordingDao: CallRecordingDao,
    private val blockedNumberDao: BlockedNumberDao,
    private val speedDialDao: SpeedDialDao,
) {
    val autoRecordRules: Flow<List<ContactRecordingRuleEntity>> = ruleDao.observeAllRules()

    val autoRecordNumbers: Flow<Set<String>> = ruleDao.observeEnabledRules().map { list ->
        list.map { it.normalizedNumber }.toSet()
    }

    val recordings: Flow<List<RecordingUiItem>> = recordingDao.observeAllRecordings().map { entities ->
        entities.map { entity ->
            RecordingUiItem(
                id = entity.id,
                phoneNumber = entity.phoneNumber,
                normalizedNumber = entity.normalizedNumber,
                contactName = entity.contactName,
                filePath = entity.filePath,
                durationMs = entity.durationMs,
                fileSizeBytes = entity.fileSizeBytes,
                createdAt = entity.createdAt,
                callType = entity.callType,
                audioSourceUsed = entity.audioSourceUsed,
                isFavorite = entity.isFavorite,
            )
        }
    }

    val blockedNumbers: Flow<List<BlockedNumberEntity>> = blockedNumberDao.observeAllBlocked()

    val blockedNumbersSet: Flow<Set<String>> = blockedNumbers.map { list ->
        list.map { it.normalizedNumber }.toSet()
    }

    val speedDials: Flow<List<SpeedDialEntity>> = speedDialDao.observeAllSpeedDials()

    suspend fun isBlocked(phoneNumber: String): Boolean {
        val normalized = PhoneUtils.normalizeNumber(phoneNumber)
        if (normalized.isEmpty()) return false
        return blockedNumberDao.isBlocked(normalized)
    }

    suspend fun blockNumber(phoneNumber: String, displayName: String) = withContext(Dispatchers.IO) {
        val normalized = PhoneUtils.normalizeNumber(phoneNumber)
        if (normalized.isEmpty()) return@withContext
        blockedNumberDao.blockNumber(
            BlockedNumberEntity(
                normalizedNumber = normalized,
                phoneNumber = phoneNumber,
                displayName = displayName.ifBlank { phoneNumber },
                blockedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun unblockNumber(normalizedNumber: String) = withContext(Dispatchers.IO) {
        blockedNumberDao.unblockNumber(normalizedNumber)
    }

    suspend fun assignSpeedDial(digit: Int, phoneNumber: String, displayName: String) =
        withContext(Dispatchers.IO) {
            if (digit !in 2..9) return@withContext
            val normalized = PhoneUtils.normalizeNumber(phoneNumber)
            if (normalized.isEmpty()) return@withContext
            speedDialDao.upsertSpeedDial(
                SpeedDialEntity(
                    digit = digit,
                    normalizedNumber = normalized,
                    phoneNumber = phoneNumber,
                    displayName = displayName.ifBlank { phoneNumber },
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }

    suspend fun clearSpeedDial(digit: Int) = withContext(Dispatchers.IO) {
        speedDialDao.deleteByDigit(digit)
    }

    fun listSimAccounts(): List<SimAccountInfo> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        val telecom = context.getSystemService(TelecomManager::class.java) ?: return emptyList()
        val handles = runCatching { telecom.callCapablePhoneAccounts }.getOrNull().orEmpty()
        return handles.mapIndexedNotNull { index, handle ->
            val account = runCatching { telecom.getPhoneAccount(handle) }.getOrNull() ?: return@mapIndexedNotNull null
            val rawLabel = account.label?.toString()?.trim().orEmpty()
            val slot = index + 1
            val shortDesc = account.shortDescription?.toString()?.trim().orEmpty()
            SimAccountInfo(
                id = handle.id,
                label = rawLabel.ifEmpty { "SIM $slot" },
                slotNumber = slot,
                carrierHint = if (shortDesc.isNotBlank() && shortDesc != rawLabel) shortDesc else "SIM $slot",
                accentColorArgb = if (account.highlightColor != 0) account.highlightColor else null,
            )
        }
    }

    fun resolvePhoneAccountHandle(simId: String): PhoneAccountHandle? {
        if (simId.isBlank() || ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val telecom = context.getSystemService(TelecomManager::class.java) ?: return null
        return runCatching {
            telecom.callCapablePhoneAccounts.firstOrNull { it.id == simId }
        }.getOrNull()
    }

    suspend fun shouldAutoRecord(phoneNumber: String): Boolean {
        val normalized = PhoneUtils.normalizeNumber(phoneNumber)
        if (normalized.isEmpty()) return false
        return ruleDao.isAutoRecordEnabled(normalized) == true
    }

    suspend fun setContactAutoRecord(
        phoneNumber: String,
        displayName: String,
        enabled: Boolean,
    ) {
        val normalized = PhoneUtils.normalizeNumber(phoneNumber)
        if (normalized.isEmpty()) return
        ruleDao.upsertRule(
            ContactRecordingRuleEntity(
                normalizedNumber = normalized,
                phoneNumber = phoneNumber,
                displayName = displayName.ifBlank { phoneNumber },
                autoRecord = enabled,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun saveRecording(entity: CallRecordingEntity): Long = withContext(Dispatchers.IO) {
        recordingDao.insertRecording(entity)
    }

    suspend fun toggleRecordingFavorite(id: Long, favorite: Boolean) = withContext(Dispatchers.IO) {
        recordingDao.updateFavorite(id, favorite)
    }

    suspend fun deleteRecording(item: RecordingUiItem) = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(item.filePath)
            if (file.exists()) file.delete()
        }
        recordingDao.deleteRecordingById(item.id)
    }

    suspend fun deleteRecordings(items: List<RecordingUiItem>) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        items.forEach { item ->
            runCatching {
                val file = File(item.filePath)
                if (file.exists()) file.delete()
            }
        }
        recordingDao.deleteRecordingsByIds(items.map { it.id })
    }

    suspend fun deleteAllRecordings() = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "call_recordings")
            if (dir.exists()) {
                dir.listFiles()?.forEach { it.delete() }
            }
        }
        recordingDao.deleteAllRecordings()
    }

    fun buildShareRecordingIntent(item: RecordingUiItem): Intent? {
        val file = File(item.filePath)
        if (!file.exists()) return null
        val authority = "${context.packageName}.fileprovider"
        val uri = runCatching {
            FileProvider.getUriForFile(context, authority, file)
        }.getOrNull() ?: return null

        return Intent(Intent.ACTION_SEND).apply {
            type = "audio/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Call recording - ${item.contactName}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    data class DeviceContactsSnapshot(
        val contacts: List<DialerContact>,
        val accounts: List<ContactAccount>,
    )

    suspend fun loadDeviceContactsWithAccounts(): DeviceContactsSnapshot = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext DeviceContactsSnapshot(emptyList(), emptyList())
        }

        // 1. Build contactId -> set of owning account keys and remember each account's metadata.
        val contactIdToAccounts = HashMap<Long, MutableSet<String>>()
        val accountMeta = HashMap<String, Pair<String, String>>() // key -> (type, friendlyLabel)

        runCatching {
            val rawProjection = arrayOf(
                ContactsContract.RawContacts.CONTACT_ID,
                ContactsContract.RawContacts.ACCOUNT_TYPE,
                ContactsContract.RawContacts.ACCOUNT_NAME,
            )
            context.contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                rawProjection,
                "${ContactsContract.RawContacts.DELETED} = 0",
                null,
                null,
            )?.use { cursor ->
                val cidIdx = cursor.getColumnIndexOrThrow(ContactsContract.RawContacts.CONTACT_ID)
                val typeIdx = cursor.getColumnIndexOrThrow(ContactsContract.RawContacts.ACCOUNT_TYPE)
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.RawContacts.ACCOUNT_NAME)
                while (cursor.moveToNext()) {
                    val cid = cursor.getLong(cidIdx)
                    if (cid <= 0L) continue
                    val rawType = cursor.getString(typeIdx)?.trim().orEmpty().ifEmpty { "local" }
                    val rawName = cursor.getString(nameIdx)?.trim().orEmpty()
                    val label = ContactAccount.friendlyLabel(rawType, rawName)
                    val key = if (label == "Phone" && rawName.isEmpty()) {
                        ContactAccount.makeKey("local", "Phone")
                    } else {
                        ContactAccount.makeKey(rawType, rawName)
                    }
                    accountMeta.putIfAbsent(key, rawType to label)
                    contactIdToAccounts.getOrPut(cid) { LinkedHashSet() }.add(key)
                }
            }
        }.onFailure {
            Log.w("SwiftDialRepository", "Could not query RawContacts accounts: ${it.message}")
        }

        // 2. Load phone contacts and merge account keys across rows sharing the same normalized number.
        val byNormalized = LinkedHashMap<String, DialerContact>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL,
            ContactsContract.CommonDataKinds.Phone.STARRED,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
        )

        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numberIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LABEL)
                val starredIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.STARRED)
                val photoIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)

                while (cursor.moveToNext()) {
                    val number = cursor.getString(numberIdx)?.trim().orEmpty()
                    if (number.isEmpty()) continue
                    val normalized = PhoneUtils.normalizeNumber(number)
                    if (normalized.isEmpty()) continue

                    val contactId = cursor.getLong(idIdx)
                    val rowAccounts = contactIdToAccounts[contactId].orEmpty()
                    val existing = byNormalized[normalized]
                    if (existing != null) {
                        if (rowAccounts.isNotEmpty() && !existing.accountKeys.containsAll(rowAccounts)) {
                            byNormalized[normalized] = existing.copy(
                                accountKeys = existing.accountKeys + rowAccounts,
                                isStarred = existing.isStarred || cursor.getInt(starredIdx) == 1,
                            )
                        }
                        continue
                    }

                    val name = cursor.getString(nameIdx)?.trim().orEmpty().ifEmpty { number }
                    val typeInt = cursor.getInt(typeIdx)
                    val customLabel = cursor.getString(labelIdx)
                    val typeLabel = ContactsContract.CommonDataKinds.Phone
                        .getTypeLabel(context.resources, typeInt, customLabel)
                        .toString()

                    byNormalized[normalized] = DialerContact(
                        id = contactId,
                        displayName = name,
                        phoneNumber = number,
                        normalizedNumber = normalized,
                        phoneTypeLabel = typeLabel,
                        isStarred = cursor.getInt(starredIdx) == 1,
                        t9NameIndex = T9SearchEngine.toT9Digits(name),
                        photoUri = cursor.getString(photoIdx),
                        accountKeys = rowAccounts.toSet(),
                    )
                }
            }
        }.onFailure {
            Log.e("SwiftDialRepository", "Error loading contacts: ${it.message}")
        }

        val contacts = byNormalized.values.toList()

        // 3. Build account list with exact contact counts matching the deduplicated contact list.
        val countMap = HashMap<String, Int>()
        contacts.forEach { contact ->
            contact.accountKeys.forEach { key ->
                countMap[key] = (countMap[key] ?: 0) + 1
            }
        }

        val discovered = countMap.entries
            .mapNotNull { (key, count) ->
                if (count <= 0) return@mapNotNull null
                val (type, label) = accountMeta[key] ?: return@mapNotNull null
                ContactAccount(
                    key = key,
                    label = label,
                    accountType = type,
                    contactCount = count,
                )
            }
            .sortedWith(
                compareByDescending<ContactAccount> { it.isGoogle }
                    .thenByDescending { it.contactCount }
                    .thenBy { it.label.lowercase() },
            )

        val accounts = if (contacts.isNotEmpty()) {
            listOf(
                ContactAccount(
                    key = ContactAccount.ALL_KEY,
                    label = "All",
                    accountType = "all",
                    contactCount = contacts.size,
                ),
            ) + discovered
        } else {
            emptyList()
        }

        DeviceContactsSnapshot(contacts = contacts, accounts = accounts)
    }

    suspend fun loadDeviceContacts(): List<DialerContact> =
        loadDeviceContactsWithAccounts().contacts

    suspend fun loadCallLogs(limit: Int = 200): List<CallLogEntry> = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext emptyList()
        }

        val entries = mutableListOf<CallLogEntry>()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
        )

        runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
                val numberIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val nameIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val typeIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durationIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)

                var count = 0
                while (cursor.moveToNext() && count < limit) {
                    val number = cursor.getString(numberIdx)?.trim().orEmpty()
                    val type = when (cursor.getInt(typeIdx)) {
                        CallLog.Calls.INCOMING_TYPE -> CallDirection.INCOMING
                        CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
                        CallLog.Calls.MISSED_TYPE -> CallDirection.MISSED
                        CallLog.Calls.REJECTED_TYPE -> CallDirection.REJECTED
                        CallLog.Calls.BLOCKED_TYPE -> CallDirection.BLOCKED
                        else -> CallDirection.INCOMING
                    }
                    entries.add(
                        CallLogEntry(
                            id = cursor.getLong(idIdx),
                            phoneNumber = number.ifEmpty { "Unknown" },
                            normalizedNumber = PhoneUtils.normalizeNumber(number),
                            cachedName = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() },
                            direction = type,
                            timestampMs = cursor.getLong(dateIdx),
                            durationSeconds = cursor.getLong(durationIdx).coerceAtLeast(0L),
                        ),
                    )
                    count++
                }
            }
        }.onFailure {
            Log.e("SwiftDialRepository", "Error loading call logs: ${it.message}")
        }

        entries
    }

    suspend fun lookupContactName(phoneNumber: String): String? = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext null
        }
        val uri = ContactsContract.PhoneLookup.CONTENT_FILTER_URI
            .buildUpon()
            .appendPath(phoneNumber)
            .build()
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
