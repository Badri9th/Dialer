package com.example.ui

import android.Manifest
import android.app.Application
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.SwiftDialApplication
import com.example.audio.ActiveRecordingState
import com.example.audio.CallAudioHelperService
import com.example.audio.PlaybackState
import com.example.data.local.AudioQuality
import com.example.data.local.BlockedNumberEntity
import com.example.data.local.DialerSettings
import com.example.data.local.PrefixMode
import com.example.data.local.RecordingSourceStrategy
import com.example.data.local.SpeakerFallbackMode
import com.example.data.local.SpeedDialEntity
import com.example.data.local.ThemeMode
import com.example.data.model.CallDirection
import com.example.data.model.CallLogEntry
import com.example.data.model.ContactAccount
import com.example.data.model.ContactRecordingGroup
import com.example.data.model.CountryDialCodes
import com.example.data.model.DialerContact
import com.example.data.model.PermissionsStatus
import com.example.data.model.RecordingUiItem
import com.example.data.model.SimAccountInfo
import com.example.shizuku.ShizukuStatus
import com.example.telecom.ActiveCallUiState
import com.example.telecom.CallStateManager
import com.example.update.RemoteAppVersion
import com.example.update.UpdateCheckState
import com.example.util.PhoneUtils
import com.example.util.T9SearchEngine
import kotlinx.coroutines.flow.first
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    KEYPAD("Keypad"),
    RECENTS("Recents"),
    CONTACTS("Contacts"),
    RECORDINGS("Recordings"),
}

enum class RecentsFilter(val label: String) {
    ALL("All"),
    MISSED("Missed"),
    RECORDED("Recorded"),
}

enum class RecordingsFilter(val label: String) {
    ALL("All"),
    BY_CONTACT("By Contact"),
    STARRED("Starred"),
}

class SwiftDialViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SwiftDialApplication
    private val repository = app.repository
    private val preferences = app.preferences
    val recorderManager = app.recorderManager
    val audioPlayerManager = app.audioPlayerManager
    val appUpdateManager = app.appUpdateManager

    private val _selectedTab = MutableStateFlow(AppTab.KEYPAD)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _dialQuery = MutableStateFlow("")
    val dialQuery: StateFlow<String> = _dialQuery.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _recentsFilter = MutableStateFlow(RecentsFilter.ALL)
    val recentsFilter: StateFlow<RecentsFilter> = _recentsFilter.asStateFlow()

    private val _recordingsFilter = MutableStateFlow(RecordingsFilter.ALL)
    val recordingsFilter: StateFlow<RecordingsFilter> = _recordingsFilter.asStateFlow()

    private val _contacts = MutableStateFlow<List<DialerContact>>(emptyList())
    val contacts: StateFlow<List<DialerContact>> = _contacts.asStateFlow()

    private val _contactAccounts = MutableStateFlow<List<ContactAccount>>(emptyList())
    val contactAccounts: StateFlow<List<ContactAccount>> = _contactAccounts.asStateFlow()

    private val _selectedAccountOverride = MutableStateFlow<String?>(null)

    private val _callLogs = MutableStateFlow<List<CallLogEntry>>(emptyList())
    val callLogs: StateFlow<List<CallLogEntry>> = _callLogs.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionsStatus())
    val permissions: StateFlow<PermissionsStatus> = _permissions.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _selectedContact = MutableStateFlow<DialerContact?>(null)
    val selectedContact: StateFlow<DialerContact?> = _selectedContact.asStateFlow()

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    private val _showVoiceClipDialog = MutableStateFlow(false)
    val showVoiceClipDialog: StateFlow<Boolean> = _showVoiceClipDialog.asStateFlow()

    private val _simAccounts = MutableStateFlow<List<SimAccountInfo>>(emptyList())
    val simAccounts: StateFlow<List<SimAccountInfo>> = _simAccounts.asStateFlow()

    private val _pendingSimCallNumber = MutableStateFlow<String?>(null)
    val pendingSimCallNumber: StateFlow<String?> = _pendingSimCallNumber.asStateFlow()

    private val _accessibilityHelperEnabled = MutableStateFlow(false)
    val accessibilityHelperEnabled: StateFlow<Boolean> = _accessibilityHelperEnabled.asStateFlow()

    val settings: StateFlow<DialerSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DialerSettings())

    val autoRecordRules: StateFlow<List<com.example.data.local.ContactRecordingRuleEntity>> = repository.autoRecordRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val autoRecordNumbers: StateFlow<Set<String>> = repository.autoRecordNumbers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val blockedNumbers: StateFlow<List<BlockedNumberEntity>> = repository.blockedNumbers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val blockedNumbersSet: StateFlow<Set<String>> = repository.blockedNumbersSet
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val speedDials: StateFlow<Map<Int, SpeedDialEntity>> = combine(repository.speedDials) { arr ->
        arr[0].associateBy { it.digit }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val recordings: StateFlow<List<RecordingUiItem>> = repository.recordings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeCallState: StateFlow<ActiveCallUiState> = CallStateManager.callState
    val activeRecordingState: StateFlow<ActiveRecordingState> = recorderManager.state
    val playbackState: StateFlow<PlaybackState> = audioPlayerManager.state
    val updateState: StateFlow<UpdateCheckState> = appUpdateManager.state
    val shizukuStatus: StateFlow<ShizukuStatus> = app.shizukuManager.status
    val shizukuLastError: StateFlow<String?> = app.shizukuManager.lastError

    val activeContactAccountKey: StateFlow<String> = combine(
        _selectedAccountOverride,
        settings,
        _contactAccounts,
    ) { override, currentSettings, accounts ->
        val candidate = override ?: currentSettings.defaultContactAccountKey
        if (candidate == ContactAccount.ALL_KEY ||
            accounts.isEmpty() ||
            accounts.any { it.key == candidate }
        ) {
            candidate
        } else {
            ContactAccount.ALL_KEY
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ContactAccount.ALL_KEY)

    private val accountFilteredContacts: StateFlow<List<DialerContact>> = combine(
        _contacts,
        activeContactAccountKey,
    ) { list, accountKey ->
        if (accountKey == ContactAccount.ALL_KEY) {
            list
        } else {
            list.filter { accountKey in it.accountKeys }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val t9Matches: StateFlow<List<DialerContact>> = combine(
        accountFilteredContacts,
        _dialQuery,
    ) { list, query ->
        if (query.isBlank()) emptyList() else T9SearchEngine.match(list, query, limit = 6)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recordedNumbersSet: StateFlow<Set<String>> = combine(recordings) { arr ->
        arr[0].map { it.normalizedNumber }.toSet()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val filteredCallLogs: StateFlow<List<CallLogEntry>> = combine(
        _callLogs,
        _recentsFilter,
        _searchQuery,
        recordedNumbersSet,
    ) { logs, filter, query, recSet ->
        val q = query.trim().lowercase()
        logs.filter { entry ->
            val matchesFilter = when (filter) {
                RecentsFilter.ALL -> true
                RecentsFilter.MISSED -> entry.direction == CallDirection.MISSED || entry.direction == CallDirection.REJECTED
                RecentsFilter.RECORDED -> entry.normalizedNumber in recSet
            }
            val matchesQuery = q.isEmpty() ||
                (entry.cachedName?.lowercase()?.contains(q) == true) ||
                entry.phoneNumber.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredContacts: StateFlow<List<DialerContact>> = combine(
        accountFilteredContacts,
        _searchQuery,
        autoRecordNumbers,
    ) { list, query, autoSet ->
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            list
        } else {
            list.filter {
                it.displayName.lowercase().contains(q) ||
                    it.phoneNumber.lowercase().contains(q)
            }
        }
        filtered.sortedWith(
            compareByDescending<DialerContact> { it.isStarred }
                .thenByDescending { it.normalizedNumber in autoSet }
                .thenBy { it.displayName.lowercase() },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredRecordings: StateFlow<List<RecordingUiItem>> = combine(
        recordings,
        _recordingsFilter,
        _searchQuery,
    ) { list, filter, query ->
        val q = query.trim().lowercase()
        list.filter { rec ->
            val matchesFilter = when (filter) {
                RecordingsFilter.STARRED -> rec.isFavorite
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                rec.contactName.lowercase().contains(q) ||
                rec.phoneNumber.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val groupedRecordingsByContact: StateFlow<List<ContactRecordingGroup>> = combine(
        filteredRecordings,
    ) { arr ->
        arr[0]
            .groupBy { it.normalizedNumber.ifEmpty { it.phoneNumber } }
            .map { (norm, items) ->
                val newest = items.maxByOrNull { it.createdAt } ?: items.first()
                ContactRecordingGroup(
                    normalizedNumber = norm,
                    displayName = newest.contactName.ifBlank { newest.phoneNumber },
                    phoneNumber = newest.phoneNumber,
                    recordings = items.sortedByDescending { it.createdAt },
                    totalDurationMs = items.sumOf { it.durationMs },
                )
            }
            .sortedByDescending { group -> group.recordings.maxOfOrNull { it.createdAt } ?: 0L }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var callLogObserver: ContentObserver? = null
    private var contactsObserver: ContentObserver? = null
    private var observersRegistered = false

    init {
        refreshPermissionsAndData()
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun appendDialDigit(digit: String) {
        if (_dialQuery.value.length < 32) {
            _dialQuery.value += digit
        }
    }

    fun setDialNumber(number: String) {
        _dialQuery.value = number
    }

    fun backspaceDialDigit() {
        val current = _dialQuery.value
        if (current.isNotEmpty()) {
            _dialQuery.value = current.dropLast(1)
        }
    }

    fun clearDialQuery() {
        _dialQuery.value = ""
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setRecentsFilter(filter: RecentsFilter) {
        _recentsFilter.value = filter
    }

    fun setRecordingsFilter(filter: RecordingsFilter) {
        _recordingsFilter.value = filter
    }

    fun openContactDetail(contact: DialerContact) {
        _selectedContact.value = contact
    }

    fun openContactDetailByNumber(number: String, fallbackName: String?) {
        val normalized = PhoneUtils.normalizeNumber(number)
        val existing = _contacts.value.firstOrNull { it.normalizedNumber == normalized }
        _selectedContact.value = existing ?: DialerContact(
            id = -1L,
            displayName = fallbackName?.takeIf { it.isNotBlank() } ?: number,
            phoneNumber = number,
            normalizedNumber = normalized,
            phoneTypeLabel = "Phone",
            isStarred = false,
            t9NameIndex = T9SearchEngine.toT9Digits(fallbackName.orEmpty()),
        )
    }

    fun closeContactDetail() {
        _selectedContact.value = null
    }

    fun setShowSettings(show: Boolean) {
        _showSettings.value = show
    }

    fun setShowVoiceClipDialog(show: Boolean) {
        _showVoiceClipDialog.value = show
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
        recorderManager.clearError()
        audioPlayerManager.clearError()
    }

    fun refreshPermissionsAndData() {
        val status = computePermissionsStatus()
        _permissions.value = status
        _accessibilityHelperEnabled.value = CallAudioHelperService.isEnabled(app)
        app.shizukuManager.refreshStatus()
        _simAccounts.value = if (status.hasReadPhoneState) repository.listSimAccounts() else emptyList()
        if (status.hasReadContacts || status.hasReadCallLog) {
            registerObserversIfNeeded()
        }
        viewModelScope.launch {
            if (status.hasReadContacts) {
                val snapshot = repository.loadDeviceContactsWithAccounts()
                _contacts.value = snapshot.contacts
                _contactAccounts.value = snapshot.accounts
            }
            if (status.hasReadCallLog) {
                _callLogs.value = repository.loadCallLogs()
            }
        }
    }

    private fun computePermissionsStatus(): PermissionsStatus {
        fun granted(perm: String): Boolean =
            ContextCompat.checkSelfPermission(app, perm) == PackageManager.PERMISSION_GRANTED

        val isDefaultDialer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = app.getSystemService(RoleManager::class.java)
            roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        } else {
            val telecom = app.getSystemService(TelecomManager::class.java)
            telecom?.defaultDialerPackage == app.packageName
        }

        val hasNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            granted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

        return PermissionsStatus(
            hasCallPhone = granted(Manifest.permission.CALL_PHONE),
            hasReadCallLog = granted(Manifest.permission.READ_CALL_LOG),
            hasReadContacts = granted(Manifest.permission.READ_CONTACTS),
            hasRecordAudio = granted(Manifest.permission.RECORD_AUDIO),
            hasReadPhoneState = granted(Manifest.permission.READ_PHONE_STATE),
            hasNotifications = hasNotifications,
            hasInstallPackages = appUpdateManager.canRequestPackageInstalls(),
            isDefaultDialer = isDefaultDialer,
        )
    }

    private fun registerObserversIfNeeded() {
        if (observersRegistered) return
        val status = _permissions.value
        val handler = Handler(Looper.getMainLooper())
        if (status.hasReadCallLog) {
            callLogObserver = object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    viewModelScope.launch {
                        _callLogs.value = repository.loadCallLogs()
                    }
                }
            }.also { observer ->
                runCatching {
                    app.contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
                }
            }
        }
        if (status.hasReadContacts) {
            contactsObserver = object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    viewModelScope.launch {
                        val snapshot = repository.loadDeviceContactsWithAccounts()
                        _contacts.value = snapshot.contacts
                        _contactAccounts.value = snapshot.accounts
                    }
                }
            }.also { observer ->
                runCatching {
                    app.contentResolver.registerContentObserver(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        true,
                        observer,
                    )
                }
            }
        }
        observersRegistered = true
    }

    fun requiredRuntimePermissions(): Array<String> {
        val list = mutableListOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.RECORD_AUDIO,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            list.add(Manifest.permission.ANSWER_PHONE_CALLS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            list.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return list.toTypedArray()
    }

    fun buildDefaultDialerIntent(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = app.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
            ) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
            } else {
                null
            }
        } else {
            val telecom = app.getSystemService(TelecomManager::class.java)
            if (telecom?.defaultDialerPackage != app.packageName) {
                Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                    putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, app.packageName)
                }
            } else {
                null
            }
        }
    }

    fun effectivePrefix(current: DialerSettings = settings.value): String {
        val country = CountryDialCodes.byIso(current.prefixCountryIso)
        return when (current.prefixMode) {
            PrefixMode.COUNTRY_CODE -> country.callingCode
            PrefixMode.TRUNK_ZERO -> country.trunkPrefix.ifEmpty { "0" }
            PrefixMode.CUSTOM -> current.customPrefix.trim()
        }
    }

    fun placeCall(rawNumber: String, simAccountIdOverride: String? = null) {
        val trimmed = rawNumber.trim()
        if (trimmed.isEmpty()) {
            val lastNumber = _callLogs.value.firstOrNull()?.phoneNumber
            if (!lastNumber.isNullOrBlank()) {
                _dialQuery.value = lastNumber
            }
            return
        }

        val currentSettings = settings.value
        val number = PhoneUtils.applyAutoPrefix(
            rawNumber = trimmed,
            enabled = currentSettings.autoPrefixEnabled,
            prefix = effectivePrefix(currentSettings),
        )

        val sims = _simAccounts.value
        val preferred = simAccountIdOverride ?: currentSettings.preferredSimId
        if (simAccountIdOverride == null && sims.size >= 2 && preferred == DialerSettings.PREF_SIM_ASK) {
            _pendingSimCallNumber.value = number
            return
        }

        val uri = Uri.fromParts("tel", number, null)
        val hasCallPermission = ContextCompat.checkSelfPermission(
            app,
            Manifest.permission.CALL_PHONE,
        ) == PackageManager.PERMISSION_GRANTED

        val chosenHandle = if (preferred != DialerSettings.PREF_SIM_ASK) {
            repository.resolvePhoneAccountHandle(preferred)
        } else {
            null
        }

        runCatching {
            if (hasCallPermission) {
                val intent = Intent(Intent.ACTION_CALL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (chosenHandle != null) {
                        putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, chosenHandle)
                    }
                }
                app.startActivity(intent)
            } else {
                val intent = Intent(Intent.ACTION_DIAL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                app.startActivity(intent)
            }
        }.onFailure {
            _statusMessage.value = "No phone handler available on this device."
        }
    }

    fun confirmSimForPendingCall(simId: String) {
        val number = _pendingSimCallNumber.value ?: return
        _pendingSimCallNumber.value = null
        placeCall(number, simAccountIdOverride = simId)
    }

    fun dismissSimPicker() {
        _pendingSimCallNumber.value = null
    }

    fun setPreferredSimId(simId: String) {
        viewModelScope.launch { preferences.setPreferredSimId(simId) }
    }

    fun sendSms(phoneNumber: String, body: String? = null) {
        runCatching {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phoneNumber")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (!body.isNullOrBlank()) {
                    putExtra("sms_body", body)
                }
            }
            app.startActivity(intent)
        }.onFailure {
            _statusMessage.value = "No messaging app found."
        }
    }

    fun blockNumber(phoneNumber: String, displayName: String) {
        viewModelScope.launch {
            repository.blockNumber(phoneNumber, displayName)
            _statusMessage.value = "Blocked ${displayName.ifBlank { phoneNumber }}"
        }
    }

    fun unblockNumber(normalizedNumber: String, label: String = "") {
        viewModelScope.launch {
            repository.unblockNumber(normalizedNumber)
            _statusMessage.value = if (label.isNotBlank()) "Unblocked $label" else "Number unblocked"
        }
    }

    fun assignSpeedDial(digit: Int, phoneNumber: String, displayName: String) {
        viewModelScope.launch {
            repository.assignSpeedDial(digit, phoneNumber, displayName)
            _statusMessage.value = "Speed dial $digit set to ${displayName.ifBlank { phoneNumber }}"
        }
    }

    fun clearSpeedDial(digit: Int) {
        viewModelScope.launch {
            repository.clearSpeedDial(digit)
            _statusMessage.value = "Speed dial $digit cleared"
        }
    }

    fun dialSpeedDial(digit: Int) {
        val entry = speedDials.value[digit]
        if (entry != null) {
            placeCall(entry.phoneNumber)
        } else {
            _statusMessage.value = "Long-press unassigned · Set key $digit in Contacts or Settings"
        }
    }

    fun toggleContactAutoRecord(phoneNumber: String, displayName: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setContactAutoRecord(phoneNumber, displayName, enabled)
            _statusMessage.value = if (enabled) {
                "Silent auto-record enabled for ${displayName.ifBlank { phoneNumber }}"
            } else {
                "Auto-record turned off for ${displayName.ifBlank { phoneNumber }}"
            }
        }
    }

    fun startVoiceClipRecording(contactName: String, phoneNumber: String) {
        viewModelScope.launch {
            val started = recorderManager.startRecording(
                phoneNumber = phoneNumber.ifBlank { "Voice Clip" },
                contactName = contactName.ifBlank { "Voice Clip" },
                callType = "VOICE_CLIP",
                quality = settings.value.audioQuality,
                preferCallAudio = false,
            )
            if (!started) {
                _statusMessage.value = recorderManager.state.value.errorMessage
                    ?: "Microphone permission required to record."
            }
        }
    }

    fun stopAndSaveVoiceClip() {
        val entity = recorderManager.stopRecording()
        if (entity != null) {
            viewModelScope.launch {
                repository.saveRecording(entity)
                _statusMessage.value = "Saved recording for ${entity.contactName}"
            }
        }
    }

    fun toggleFavoriteRecording(item: RecordingUiItem) {
        viewModelScope.launch {
            repository.toggleRecordingFavorite(item.id, !item.isFavorite)
        }
    }

    fun deleteRecording(item: RecordingUiItem) {
        audioPlayerManager.stopIfPlaying(item.id)
        viewModelScope.launch {
            repository.deleteRecording(item)
            _statusMessage.value = "Recording deleted"
        }
    }

    fun deleteRecordingsBatch(items: List<RecordingUiItem>) {
        if (items.isEmpty()) return
        items.forEach { audioPlayerManager.stopIfPlaying(it.id) }
        viewModelScope.launch {
            repository.deleteRecordings(items)
            _statusMessage.value = "Deleted ${items.size} recording${if (items.size == 1) "" else "s"}"
        }
    }

    fun showMessage(message: String) {
        _statusMessage.value = message
    }

    fun deleteAllRecordings() {
        audioPlayerManager.stopAll()
        viewModelScope.launch {
            repository.deleteAllRecordings()
            _statusMessage.value = "All local recordings deleted"
        }
    }

    fun shareRecording(item: RecordingUiItem) {
        val shareIntent = repository.buildShareRecordingIntent(item)
        if (shareIntent == null) {
            _statusMessage.value = "Recording file is unavailable to share."
            return
        }
        val chooser = Intent.createChooser(shareIntent, "Share call recording").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(chooser) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setAutoRecordAllCalls(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoRecordAllCalls(enabled) }
    }

    fun setDtmfKeypadTones(enabled: Boolean) {
        viewModelScope.launch { preferences.setDtmfKeypadTones(enabled) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { preferences.setHapticFeedback(enabled) }
    }

    fun setAudioQuality(quality: AudioQuality) {
        viewModelScope.launch { preferences.setAudioQuality(quality) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferences.setDynamicColor(enabled) }
    }

    fun dismissPermissionBanner() {
        viewModelScope.launch { preferences.setDismissPermissionBanner(true) }
    }

    fun setUpdateVersionJsonUrl(url: String) {
        viewModelScope.launch {
            preferences.setUpdateVersionJsonUrl(url)
            _statusMessage.value = "GitHub update URL saved"
        }
    }

    fun setAutoCheckUpdatesOnLaunch(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoCheckUpdatesOnLaunch(enabled) }
    }

    fun checkForUpdates(silentOnError: Boolean = false) {
        viewModelScope.launch {
            appUpdateManager.checkForUpdates(
                versionJsonUrl = com.example.update.AppUpdateManager.DEFAULT_VERSION_JSON_URL,
                silentIfNoUrl = silentOnError,
            )
        }
    }

    fun downloadUpdate(remote: RemoteAppVersion) {
        viewModelScope.launch {
            appUpdateManager.downloadUpdate(remote)
        }
    }

    fun installUpdate(apkFile: File): Boolean {
        return appUpdateManager.launchInstaller(apkFile)
    }

    fun buildInstallPermissionIntent(): Intent = appUpdateManager.buildInstallPermissionIntent()

    fun dismissUpdateDialog() {
        appUpdateManager.dismissDialog()
    }

    fun setAutoAnswerEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoAnswerEnabled(enabled) }
    }

    fun setAutoAnswerDelaySeconds(seconds: Int) {
        viewModelScope.launch { preferences.setAutoAnswerDelaySeconds(seconds) }
    }

    fun setBackgroundCallPopupEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setBackgroundCallPopupEnabled(enabled) }
    }

    fun setAutoPrefixEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoPrefixEnabled(enabled) }
    }

    fun setPrefixCountryIso(iso: String) {
        viewModelScope.launch { preferences.setPrefixCountryIso(iso) }
    }

    fun setPrefixMode(mode: PrefixMode) {
        viewModelScope.launch { preferences.setPrefixMode(mode) }
    }

    fun setCustomPrefix(prefix: String) {
        viewModelScope.launch { preferences.setCustomPrefix(prefix) }
    }

    fun setRecordingSourceStrategy(strategy: RecordingSourceStrategy) {
        viewModelScope.launch { preferences.setRecordingSourceStrategy(strategy) }
    }

    fun setSpeakerFallbackMode(mode: SpeakerFallbackMode) {
        viewModelScope.launch { preferences.setSpeakerFallbackMode(mode) }
    }

    fun setBypassAudioEffects(enabled: Boolean) {
        viewModelScope.launch { preferences.setBypassAudioEffects(enabled) }
    }

    fun setRecordingGainBoost(gain: Float) {
        viewModelScope.launch { preferences.setRecordingGainBoost(gain) }
    }

    fun setUseShizukuRecording(enabled: Boolean) {
        viewModelScope.launch { preferences.setUseShizukuRecording(enabled) }
    }

    fun requestShizukuPermission() {
        app.shizukuManager.requestPermission()
    }

    fun openShizukuAppOrDownload() {
        runCatching {
            app.startActivity(app.shizukuManager.buildOpenOrDownloadIntent())
        }.onFailure {
            _statusMessage.value = "Could not open Shizuku link."
        }
    }

    fun resetShizukuBlockedState() {
        app.shizukuManager.resetBlockedState()
        _statusMessage.value = "Shizuku will be retried on the next call."
    }

    fun selectContactAccount(key: String) {
        _selectedAccountOverride.value = key
    }

    fun setDefaultContactAccount(key: String) {
        val label = _contactAccounts.value.firstOrNull { it.key == key }?.label
            ?: if (key == ContactAccount.ALL_KEY) "All accounts" else key.substringAfter('|')
        _selectedAccountOverride.value = null
        viewModelScope.launch {
            preferences.setDefaultContactAccountKey(key)
            _statusMessage.value = "Default contact account set to $label"
        }
    }

    fun buildAccessibilitySettingsIntent(): Intent {
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    override fun onCleared() {
        callLogObserver?.let { runCatching { app.contentResolver.unregisterContentObserver(it) } }
        contactsObserver?.let { runCatching { app.contentResolver.unregisterContentObserver(it) } }
        audioPlayerManager.stopAll()
        super.onCleared()
    }
}
