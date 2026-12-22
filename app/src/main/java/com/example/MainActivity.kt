package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ThemeMode
import com.example.telecom.CallStateManager
import com.example.ui.AppTab
import com.example.ui.SwiftDialViewModel
import com.example.ui.components.BlockedNumbersSheet
import com.example.ui.components.CountryPickerSheet
import com.example.ui.components.DualSimPickerDialog
import com.example.ui.components.MiniPlaybackBar
import com.example.ui.components.PermissionSetupBanner
import com.example.ui.components.PulsingRecordDot
import com.example.ui.components.SpeedDialSheet
import com.example.ui.components.UpdatePopupDialog
import com.example.ui.screens.ActiveCallScreen
import com.example.ui.screens.ContactDetailSheet
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.KeypadScreen
import com.example.ui.screens.RecentsScreen
import com.example.ui.screens.RecordingsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceClipRecorderSheet
import com.example.ui.theme.CallAcceptEmerald
import com.example.ui.theme.SwiftDialTheme

class MainActivity : ComponentActivity() {

    private val viewModel: SwiftDialViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            SwiftDialTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.dynamicColor,
            ) {
                SwiftDialApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        CallStateManager.isAppInForeground = true
    }

    override fun onStop() {
        CallStateManager.isAppInForeground = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissionsAndData()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_ACTIVE_CALL, false)) {
            CallStateManager.setMinimized(false)
            return
        }
        val data = intent.data
        if (data != null && data.scheme == "tel") {
            val number = data.schemeSpecificPart.orEmpty()
            if (number.isNotBlank()) {
                viewModel.setDialNumber(number)
                viewModel.selectTab(AppTab.KEYPAD)
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_ACTIVE_CALL = "extra_open_active_call"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwiftDialApp(viewModel: SwiftDialViewModel) {
    val context = LocalContext.current
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val dialQuery by viewModel.dialQuery.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val t9Matches by viewModel.t9Matches.collectAsStateWithLifecycle()
    val recentsFilter by viewModel.recentsFilter.collectAsStateWithLifecycle()
    val recordingsFilter by viewModel.recordingsFilter.collectAsStateWithLifecycle()
    val filteredCallLogs by viewModel.filteredCallLogs.collectAsStateWithLifecycle()
    val filteredContacts by viewModel.filteredContacts.collectAsStateWithLifecycle()
    val contactAccounts by viewModel.contactAccounts.collectAsStateWithLifecycle()
    val activeContactAccountKey by viewModel.activeContactAccountKey.collectAsStateWithLifecycle()
    val filteredRecordings by viewModel.filteredRecordings.collectAsStateWithLifecycle()
    val groupedRecordings by viewModel.groupedRecordingsByContact.collectAsStateWithLifecycle()
    val allRecordings by viewModel.recordings.collectAsStateWithLifecycle()
    val autoRecordNumbers by viewModel.autoRecordNumbers.collectAsStateWithLifecycle()
    val autoRecordRules by viewModel.autoRecordRules.collectAsStateWithLifecycle()
    val blockedNumbers by viewModel.blockedNumbers.collectAsStateWithLifecycle()
    val blockedNumbersSet by viewModel.blockedNumbersSet.collectAsStateWithLifecycle()
    val speedDials by viewModel.speedDials.collectAsStateWithLifecycle()
    val simAccounts by viewModel.simAccounts.collectAsStateWithLifecycle()
    val pendingSimCallNumber by viewModel.pendingSimCallNumber.collectAsStateWithLifecycle()
    val recordedNumbersSet by viewModel.recordedNumbersSet.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val accessibilityHelperEnabled by viewModel.accessibilityHelperEnabled.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    val shizukuLastError by viewModel.shizukuLastError.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activeCallState by viewModel.activeCallState.collectAsStateWithLifecycle()
    val activeRecordingState by viewModel.activeRecordingState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val selectedContact by viewModel.selectedContact.collectAsStateWithLifecycle()
    val showSettings by viewModel.showSettings.collectAsStateWithLifecycle()
    val showVoiceClipDialog by viewModel.showVoiceClipDialog.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()

    var searchExpanded by remember { mutableStateOf(false) }
    var checkedLaunchUpdate by remember { mutableStateOf(false) }
    var showBlockedSheet by remember { mutableStateOf(false) }
    var showSpeedDialSheet by remember { mutableStateOf(false) }
    var showCountryPicker by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshPermissionsAndData()
    }

    val defaultDialerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshPermissionsAndData()
    }

    val installPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.refreshPermissionsAndData()
    }

    val launchPermissions = {
        permissionLauncher.launch(viewModel.requiredRuntimePermissions())
    }
    val launchDefaultDialer = {
        viewModel.buildDefaultDialerIntent()?.let { defaultDialerLauncher.launch(it) }
            ?: viewModel.refreshPermissionsAndData()
    }
    val launchInstallPermission = {
        installPermissionLauncher.launch(viewModel.buildInstallPermissionIntent())
    }

    LaunchedEffect(settings.autoCheckUpdatesOnLaunch) {
        if (!checkedLaunchUpdate && settings.autoCheckUpdatesOnLaunch) {
            checkedLaunchUpdate = true
            viewModel.checkForUpdates(silentOnError = true)
        }
    }

    LaunchedEffect(statusMessage, activeRecordingState.errorMessage, playbackState.errorMessage) {
        val msg = statusMessage ?: activeRecordingState.errorMessage ?: playbackState.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    if (searchExpanded) {
        BackHandler {
            searchExpanded = false
            viewModel.updateSearchQuery("")
        }
    } else if (selectedTab != AppTab.KEYPAD) {
        BackHandler {
            viewModel.selectTab(AppTab.KEYPAD)
        }
    }

    val recordedCounts = remember(allRecordings) {
        allRecordings.groupingBy { it.normalizedNumber }.eachCount()
    }
    val totalStorageBytes = remember(allRecordings) {
        allRecordings.sumOf { it.fileSizeBytes }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(Modifier.weight(1f))
                        AppTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = selectedTab == tab,
                                onClick = {
                                    viewModel.selectTab(tab)
                                    if (tab == AppTab.KEYPAD) {
                                        searchExpanded = false
                                        viewModel.updateSearchQuery("")
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selectedTab == tab),
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                            ),
                            title = {
                                if (searchExpanded && selectedTab != AppTab.KEYPAD) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = viewModel::updateSearchQuery,
                                        placeholder = { Text("Search ${selectedTab.label.lowercase()}...") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("top_search_input"),
                                    )
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = if (selectedTab == AppTab.KEYPAD) "SwiftDial" else selectedTab.label,
                                            style = MaterialTheme.typography.headlineLarge.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                        )
                                        if (activeRecordingState.isRecording) {
                                            Spacer(Modifier.width(10.dp))
                                            PulsingRecordDot(size = 8.dp)
                                        }
                                    }
                                }
                            },
                            actions = {
                                if (selectedTab != AppTab.KEYPAD) {
                                    IconButton(
                                        onClick = {
                                            if (searchExpanded) {
                                                searchExpanded = false
                                                viewModel.updateSearchQuery("")
                                            } else {
                                                searchExpanded = true
                                            }
                                        },
                                        modifier = Modifier.testTag("top_search_toggle_button"),
                                    ) {
                                        Icon(
                                            imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                                            contentDescription = if (searchExpanded) "Close search" else "Search",
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { viewModel.setShowSettings(true) },
                                    modifier = Modifier.testTag("top_settings_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Settings,
                                        contentDescription = "Open settings",
                                    )
                                }
                            },
                        )
                    },
                    bottomBar = {
                        Column {
                            // Minimized active call pill
                            AnimatedVisibility(visible = activeCallState.hasCall && activeCallState.isScreenMinimized) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = CallAcceptEmerald,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { CallStateManager.setMinimized(false) }
                                        .testTag("active_call_return_pill"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    ) {
                                        Icon(Icons.Filled.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Return to call · ${activeCallState.contactName.ifBlank { activeCallState.phoneNumber }}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }

                            MiniPlaybackBar(
                                playbackState = playbackState,
                                onTogglePlayPause = {
                                    if (playbackState.isPlaying) {
                                        viewModel.audioPlayerManager.pause()
                                    } else {
                                        viewModel.audioPlayerManager.resume()
                                    }
                                },
                                onCycleSpeed = { viewModel.audioPlayerManager.cycleSpeed() },
                                onClose = { viewModel.audioPlayerManager.stopAll() },
                            )

                            if (!useNavRail) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                ) {
                                    AppTab.entries.forEach { tab ->
                                        NavigationBarItem(
                                            selected = selectedTab == tab,
                                            onClick = {
                                                viewModel.selectTab(tab)
                                                if (tab == AppTab.KEYPAD) {
                                                    searchExpanded = false
                                                    viewModel.updateSearchQuery("")
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    imageVector = tabIcon(tab, selectedTab == tab),
                                                    contentDescription = tab.label,
                                                )
                                            },
                                            label = { Text(tab.label) },
                                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                                        )
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val showBanner = !settings.dismissPermissionBanner &&
                            (!permissions.allCoreGranted || !permissions.isDefaultDialer)

                        AnimatedVisibility(visible = showBanner && selectedTab != AppTab.KEYPAD) {
                            PermissionSetupBanner(
                                needsPermissions = !permissions.allCoreGranted,
                                needsDefaultDialer = !permissions.isDefaultDialer,
                                onGrantPermissions = launchPermissions,
                                onSetDefaultDialer = launchDefaultDialer,
                                onDismiss = viewModel::dismissPermissionBanner,
                                modifier = Modifier
                                    .widthIn(max = 680.dp)
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .widthIn(max = if (selectedTab == AppTab.KEYPAD) 480.dp else 720.dp),
                        ) {
                            Crossfade(
                                targetState = selectedTab,
                                label = "tab_crossfade",
                            ) { tab ->
                                when (tab) {
                                    AppTab.KEYPAD -> KeypadScreen(
                                        dialQuery = dialQuery,
                                        t9Matches = t9Matches,
                                        autoRecordNumbers = autoRecordNumbers,
                                        speedDials = speedDials,
                                        simAccounts = simAccounts,
                                        preferredSimId = settings.preferredSimId,
                                        activeAutoPrefix = if (settings.autoPrefixEnabled) viewModel.effectivePrefix(settings) else null,
                                        activeContactAccountLabel = contactAccounts
                                            .firstOrNull { it.key == activeContactAccountKey }
                                            ?.takeIf { !it.isAll }
                                            ?.label,
                                        dtmfEnabled = settings.dtmfKeypadTones,
                                        hapticEnabled = settings.hapticFeedback,
                                        onDigitPress = viewModel::appendDialDigit,
                                        onPasteNumber = viewModel::setDialNumber,
                                        onShowMessage = viewModel::showMessage,
                                        onSpeedDialLongPress = viewModel::dialSpeedDial,
                                        onSelectSim = viewModel::setPreferredSimId,
                                        onBackspace = viewModel::backspaceDialDigit,
                                        onClear = viewModel::clearDialQuery,
                                        onCall = { number -> viewModel.placeCall(number) },
                                        onOpenContact = viewModel::openContactDetail,
                                        onToggleAutoRecord = viewModel::toggleContactAutoRecord,
                                    )

                                    AppTab.RECENTS -> RecentsScreen(
                                        logs = filteredCallLogs,
                                        filter = recentsFilter,
                                        hasCallLogPermission = permissions.hasReadCallLog,
                                        recordedNumbersSet = recordedNumbersSet,
                                        autoRecordNumbers = autoRecordNumbers,
                                        blockedNumbersSet = blockedNumbersSet,
                                        onFilterChange = viewModel::setRecentsFilter,
                                        onCall = { number -> viewModel.placeCall(number) },
                                        onMessage = { number -> viewModel.sendSms(number) },
                                        onToggleAutoRecord = viewModel::toggleContactAutoRecord,
                                        onToggleBlock = { number, name, block ->
                                            if (block) {
                                                viewModel.blockNumber(number, name)
                                            } else {
                                                viewModel.unblockNumber(com.example.util.PhoneUtils.normalizeNumber(number), name)
                                            }
                                        },
                                        onOpenDetails = viewModel::openContactDetailByNumber,
                                        onGrantPermission = launchPermissions,
                                    )

                                    AppTab.CONTACTS -> ContactsScreen(
                                        contacts = filteredContacts,
                                        contactAccounts = contactAccounts,
                                        activeAccountKey = activeContactAccountKey,
                                        defaultAccountKey = settings.defaultContactAccountKey,
                                        autoRecordNumbers = autoRecordNumbers,
                                        autoRecordRules = autoRecordRules,
                                        blockedNumbersSet = blockedNumbersSet,
                                        recordedCounts = recordedCounts,
                                        hasContactsPermission = permissions.hasReadContacts,
                                        onSelectAccount = viewModel::selectContactAccount,
                                        onSetDefaultAccount = viewModel::setDefaultContactAccount,
                                        onCall = { number -> viewModel.placeCall(number) },
                                        onMessage = { number -> viewModel.sendSms(number) },
                                        onToggleAutoRecord = viewModel::toggleContactAutoRecord,
                                        onOpenContact = viewModel::openContactDetail,
                                        onOpenNumberDetail = viewModel::openContactDetailByNumber,
                                        onGrantPermission = launchPermissions,
                                    )

                                    AppTab.RECORDINGS -> RecordingsScreen(
                                        recordings = filteredRecordings,
                                        groupedByContact = groupedRecordings,
                                        filter = recordingsFilter,
                                        playbackState = playbackState,
                                        autoRecordNumbers = autoRecordNumbers,
                                        onFilterChange = viewModel::setRecordingsFilter,
                                        onPlayPause = { viewModel.audioPlayerManager.togglePlay(it) },
                                        onSeek = { viewModel.audioPlayerManager.seekTo(it) },
                                        onCycleSpeed = { viewModel.audioPlayerManager.cycleSpeed() },
                                        onToggleFavorite = viewModel::toggleFavoriteRecording,
                                        onShare = viewModel::shareRecording,
                                        onDelete = viewModel::deleteRecording,
                                        onBatchDelete = viewModel::deleteRecordingsBatch,
                                        onToggleAutoRecord = viewModel::toggleContactAutoRecord,
                                        onOpenContactByNumber = viewModel::openContactDetailByNumber,
                                        onOpenVoiceClipRecorder = { viewModel.setShowVoiceClipDialog(true) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Full-screen modern Settings screen
        AnimatedVisibility(
            visible = showSettings,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            SettingsScreen(
                settings = settings,
                permissions = permissions,
                updateState = updateState,
                simAccounts = simAccounts,
                contactAccounts = contactAccounts,
                blockedCount = blockedNumbers.size,
                speedDialCount = speedDials.size,
                recordingCount = allRecordings.size,
                totalStorageBytes = totalStorageBytes,
                onGrantPermissions = launchPermissions,
                onGrantInstallPermission = launchInstallPermission,
                onSetDefaultDialer = launchDefaultDialer,
                onThemeModeChange = viewModel::setThemeMode,
                onAutoRecordAllChange = viewModel::setAutoRecordAllCalls,
                onAutoAnswerChange = viewModel::setAutoAnswerEnabled,
                onAutoAnswerDelayChange = viewModel::setAutoAnswerDelaySeconds,
                onBackgroundPopupChange = viewModel::setBackgroundCallPopupEnabled,
                onTestIncomingCall = { CallStateManager.startPreviewIncomingCall() },
                onPreferredSimChange = viewModel::setPreferredSimId,
                onOpenBlockedNumbers = { showBlockedSheet = true },
                onOpenSpeedDials = { showSpeedDialSheet = true },
                onAutoPrefixEnabledChange = viewModel::setAutoPrefixEnabled,
                onOpenCountryPicker = { showCountryPicker = true },
                onPrefixModeChange = viewModel::setPrefixMode,
                onCustomPrefixChange = viewModel::setCustomPrefix,
                onDtmfTonesChange = viewModel::setDtmfKeypadTones,
                onHapticsChange = viewModel::setHapticFeedback,
                onAudioQualityChange = viewModel::setAudioQuality,
                accessibilityHelperEnabled = accessibilityHelperEnabled,
                onOpenAccessibilitySettings = {
                    runCatching { context.startActivity(viewModel.buildAccessibilitySettingsIntent()) }
                },
                onRecordingSourceStrategyChange = viewModel::setRecordingSourceStrategy,
                onSpeakerFallbackModeChange = viewModel::setSpeakerFallbackMode,
                onBypassAudioEffectsChange = viewModel::setBypassAudioEffects,
                onRecordingGainBoostChange = viewModel::setRecordingGainBoost,
                shizukuStatus = shizukuStatus,
                shizukuLastError = shizukuLastError,
                onUseShizukuRecordingChange = viewModel::setUseShizukuRecording,
                onRequestShizukuPermission = viewModel::requestShizukuPermission,
                onOpenShizukuApp = viewModel::openShizukuAppOrDownload,
                onRetryShizuku = viewModel::resetShizukuBlockedState,
                onDynamicColorChange = viewModel::setDynamicColor,
                onDefaultContactAccountChange = viewModel::setDefaultContactAccount,
                onAutoCheckUpdatesChange = viewModel::setAutoCheckUpdatesOnLaunch,
                onCheckForUpdates = { viewModel.checkForUpdates(silentOnError = false) },
                onDeleteAllRecordings = viewModel::deleteAllRecordings,
                onBack = { viewModel.setShowSettings(false) },
            )
        }

        // Full-screen smooth active call overlay (always above Settings)
        AnimatedVisibility(
            visible = activeCallState.hasCall && !activeCallState.isScreenMinimized,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            ActiveCallScreen(
                callState = activeCallState,
                recordingState = activeRecordingState,
                onMinimize = { CallStateManager.setMinimized(true) },
            )
        }
    }

    // Contact detail & contact-wise recordings modal
    selectedContact?.let { contact ->
        val contactClips = remember(allRecordings, contact.normalizedNumber) {
            allRecordings.filter { it.normalizedNumber == contact.normalizedNumber }
        }
        val isAuto = contact.normalizedNumber in autoRecordNumbers
        val isBlocked = contact.normalizedNumber in blockedNumbersSet
        val assignedDigit = speedDials.entries.firstOrNull {
            it.value.normalizedNumber == contact.normalizedNumber
        }?.key
        ContactDetailSheet(
            contact = contact,
            isAutoRecord = isAuto,
            isBlocked = isBlocked,
            assignedSpeedDialDigit = assignedDigit,
            contactRecordings = contactClips,
            playbackState = playbackState,
            onCall = { number -> viewModel.placeCall(number) },
            onMessage = { number -> viewModel.sendSms(number) },
            onToggleAutoRecord = { enabled ->
                viewModel.toggleContactAutoRecord(contact.phoneNumber, contact.displayName, enabled)
            },
            onToggleBlock = { block ->
                if (block) {
                    viewModel.blockNumber(contact.phoneNumber, contact.displayName)
                } else {
                    viewModel.unblockNumber(contact.normalizedNumber, contact.displayName)
                }
            },
            onAssignSpeedDial = { digit ->
                viewModel.assignSpeedDial(digit, contact.phoneNumber, contact.displayName)
            },
            onClearSpeedDial = { digit ->
                viewModel.clearSpeedDial(digit)
            },
            onPlayPause = { viewModel.audioPlayerManager.togglePlay(it) },
            onSeek = { viewModel.audioPlayerManager.seekTo(it) },
            onCycleSpeed = { viewModel.audioPlayerManager.cycleSpeed() },
            onToggleFavorite = viewModel::toggleFavoriteRecording,
            onShare = viewModel::shareRecording,
            onDelete = viewModel::deleteRecording,
            onDismiss = viewModel::closeContactDetail,
        )
    }

    pendingSimCallNumber?.let { number ->
        DualSimPickerDialog(
            phoneNumber = number,
            simAccounts = simAccounts,
            onSelectSim = viewModel::confirmSimForPendingCall,
            onDismiss = viewModel::dismissSimPicker,
        )
    }

    if (showBlockedSheet) {
        BlockedNumbersSheet(
            blockedNumbers = blockedNumbers,
            onBlockNumber = viewModel::blockNumber,
            onUnblockNumber = viewModel::unblockNumber,
            onDismiss = { showBlockedSheet = false },
        )
    }

    if (showSpeedDialSheet) {
        SpeedDialSheet(
            speedDials = speedDials,
            onAssign = viewModel::assignSpeedDial,
            onClear = viewModel::clearSpeedDial,
            onDismiss = { showSpeedDialSheet = false },
        )
    }

    if (showCountryPicker) {
        CountryPickerSheet(
            selectedIso = settings.prefixCountryIso,
            onSelectCountry = viewModel::setPrefixCountryIso,
            onDismiss = { showCountryPicker = false },
        )
    }

    // Voice clip silent recorder modal for instant real recording + playback testing
    if (showVoiceClipDialog) {
        VoiceClipRecorderSheet(
            recordingState = activeRecordingState,
            hasMicPermission = permissions.hasRecordAudio,
            onRequestPermission = launchPermissions,
            onStartRecording = viewModel::startVoiceClipRecording,
            onStopAndSave = viewModel::stopAndSaveVoiceClip,
            onDismiss = { viewModel.setShowVoiceClipDialog(false) },
        )
    }

    // Pop-up dialog when a newer GitHub APK release is detected
    UpdatePopupDialog(
        state = updateState,
        hasInstallPermission = permissions.hasInstallPackages,
        onDownload = viewModel::downloadUpdate,
        onGrantInstallPermission = launchInstallPermission,
        onInstallApk = { apkFile -> viewModel.installUpdate(apkFile) },
        onDismiss = viewModel::dismissUpdateDialog,
    )
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.KEYPAD -> if (selected) Icons.Filled.Dialpad else Icons.Outlined.Dialpad
    AppTab.RECENTS -> if (selected) Icons.Filled.History else Icons.Outlined.History
    AppTab.CONTACTS -> if (selected) Icons.Filled.Contacts else Icons.Outlined.Contacts
    AppTab.RECORDINGS -> if (selected) Icons.Filled.GraphicEq else Icons.Outlined.GraphicEq
}
