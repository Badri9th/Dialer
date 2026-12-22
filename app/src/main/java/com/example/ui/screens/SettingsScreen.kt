package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneCallback
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.local.AudioQuality
import com.example.data.local.DialerSettings
import com.example.data.local.PrefixMode
import com.example.data.local.RecordingSourceStrategy
import com.example.data.local.SpeakerFallbackMode
import com.example.data.local.ThemeMode
import com.example.data.model.ContactAccount
import com.example.data.model.CountryDialCodes
import com.example.data.model.PermissionsStatus
import com.example.data.model.SimAccountInfo
import com.example.shizuku.ShizukuStatus
import com.example.ui.components.PulsingRecordDot
import com.example.ui.theme.CallAcceptEmerald
import com.example.ui.theme.CallEndCrimson
import com.example.ui.theme.CallMissedAmber
import com.example.ui.theme.RecordDotRed
import com.example.update.UpdateCheckState
import com.example.util.PhoneUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: DialerSettings,
    permissions: PermissionsStatus,
    updateState: UpdateCheckState,
    simAccounts: List<SimAccountInfo>,
    contactAccounts: List<ContactAccount>,
    blockedCount: Int,
    speedDialCount: Int,
    recordingCount: Int,
    totalStorageBytes: Long,
    onGrantPermissions: () -> Unit,
    onGrantInstallPermission: () -> Unit,
    onSetDefaultDialer: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAutoRecordAllChange: (Boolean) -> Unit,
    onAutoAnswerChange: (Boolean) -> Unit,
    onAutoAnswerDelayChange: (Int) -> Unit,
    onBackgroundPopupChange: (Boolean) -> Unit,
    onTestIncomingCall: () -> Unit,
    onPreferredSimChange: (String) -> Unit,
    onOpenBlockedNumbers: () -> Unit,
    onOpenSpeedDials: () -> Unit,
    onAutoPrefixEnabledChange: (Boolean) -> Unit,
    onOpenCountryPicker: () -> Unit,
    onPrefixModeChange: (PrefixMode) -> Unit,
    onCustomPrefixChange: (String) -> Unit,
    onDtmfTonesChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onAudioQualityChange: (AudioQuality) -> Unit,
    accessibilityHelperEnabled: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onRecordingSourceStrategyChange: (RecordingSourceStrategy) -> Unit,
    onSpeakerFallbackModeChange: (SpeakerFallbackMode) -> Unit,
    onBypassAudioEffectsChange: (Boolean) -> Unit,
    onRecordingGainBoostChange: (Float) -> Unit,
    shizukuStatus: ShizukuStatus,
    shizukuLastError: String?,
    onUseShizukuRecordingChange: (Boolean) -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onRetryShizuku: () -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onDefaultContactAccountChange: (String) -> Unit,
    onAutoCheckUpdatesChange: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onDeleteAllRecordings: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var confirmClearAll by remember { mutableStateOf(false) }
    var showAccessibilityGuide by remember { mutableStateOf(false) }
    var showDefaultAccountPicker by remember { mutableStateOf(false) }
    var permissionsExpanded by remember { mutableStateOf(!permissions.allCoreGranted) }
    var customPrefixDraft by remember(settings.customPrefix) { mutableStateOf(settings.customPrefix) }
    val selectedCountry = remember(settings.prefixCountryIso) {
        CountryDialCodes.byIso(settings.prefixCountryIso)
    }
    val activePrefix = remember(settings, selectedCountry) {
        when (settings.prefixMode) {
            PrefixMode.COUNTRY_CODE -> selectedCountry.callingCode
            PrefixMode.TRUNK_ZERO -> selectedCountry.trunkPrefix.ifEmpty { "0" }
            PrefixMode.CUSTOM -> settings.customPrefix.trim()
        }
    }

    val grantedCount = listOf(
        permissions.hasCallPhone,
        permissions.hasReadCallLog,
        permissions.hasReadContacts,
        permissions.hasRecordAudio,
        permissions.hasReadPhoneState,
        permissions.hasNotifications,
    ).count { it }
    val totalPerms = 6

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Hero identity card
                item(key = "hero_card") {
                    HeroIdentityCard(
                        isDefaultDialer = permissions.isDefaultDialer,
                        autoRecordAll = settings.autoRecordAllCalls,
                    )
                }

                // SECTION: PHONE & PERMISSIONS
                item(key = "section_phone") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("PHONE & PERMISSIONS")
                        SettingsGroupCard {
                            SettingsActionRow(
                                icon = Icons.Filled.PhoneAndroid,
                                iconTint = if (permissions.isDefaultDialer) CallAcceptEmerald else MaterialTheme.colorScheme.primary,
                                title = "Default Phone App",
                                subtitle = if (permissions.isDefaultDialer) {
                                    "SwiftDial handles incoming & outgoing calls"
                                } else {
                                    "Required for custom in-call UI & auto-record"
                                },
                                trailing = {
                                    if (permissions.isDefaultDialer) {
                                        StatusPill(text = "Active", tint = CallAcceptEmerald)
                                    } else {
                                        Button(
                                            onClick = onSetDefaultDialer,
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("settings_default_dialer_button"),
                                        ) {
                                            Text("Enable", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                },
                            )

                            InsetDivider()

                            // Collapsible permissions checklist
                            SettingsActionRow(
                                icon = Icons.Filled.Security,
                                iconTint = if (grantedCount == totalPerms) CallAcceptEmerald else CallMissedAmber,
                                title = "Runtime Permissions",
                                subtitle = if (grantedCount == totalPerms) {
                                    "All required permissions granted"
                                } else {
                                    "${totalPerms - grantedCount} permission${if (totalPerms - grantedCount == 1) "" else "s"} still needed"
                                },
                                onClick = { permissionsExpanded = !permissionsExpanded },
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        StatusPill(
                                            text = "$grantedCount/$totalPerms",
                                            tint = if (grantedCount == totalPerms) CallAcceptEmerald else CallMissedAmber,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = if (permissionsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                            contentDescription = if (permissionsExpanded) "Collapse permissions" else "Expand permissions",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                },
                            )

                            AnimatedVisibility(visible = permissionsExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    LinearProgressIndicator(
                                        progress = { grantedCount.toFloat() / totalPerms.toFloat() },
                                        color = if (grantedCount == totalPerms) CallAcceptEmerald else MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(50)),
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    PermissionChecklistItem("Phone Calling", permissions.hasCallPhone)
                                    PermissionChecklistItem("Call History Log", permissions.hasReadCallLog)
                                    PermissionChecklistItem("Contacts Access", permissions.hasReadContacts)
                                    PermissionChecklistItem("Microphone (Recording)", permissions.hasRecordAudio)
                                    PermissionChecklistItem("Phone State Detection", permissions.hasReadPhoneState)
                                    PermissionChecklistItem("Call Notifications", permissions.hasNotifications)

                                    if (grantedCount < totalPerms) {
                                        Spacer(Modifier.height(4.dp))
                                        Button(
                                            onClick = onGrantPermissions,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("settings_grant_permissions_button"),
                                        ) {
                                            Text("Grant Missing Permissions")
                                        }
                                    }
                                }
                            }

                            InsetDivider()

                            SettingsActionRow(
                                icon = Icons.Filled.InstallMobile,
                                iconTint = if (permissions.hasInstallPackages) CallAcceptEmerald else MaterialTheme.colorScheme.secondary,
                                title = "Install APK Updates",
                                subtitle = "Allows installing signed updates from GitHub",
                                trailing = {
                                    if (permissions.hasInstallPackages) {
                                        StatusPill(text = "Allowed", tint = CallAcceptEmerald)
                                    } else {
                                        OutlinedButton(
                                            onClick = onGrantInstallPermission,
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("settings_allow_install_button"),
                                        ) {
                                            Text("Allow", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }

                // SECTION: CALL HANDLING (Auto-Answer & Background Pop-Up)
                item(key = "section_call_handling") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("CALL HANDLING")
                        SettingsGroupCard {
                            SettingsSwitchRow(
                                icon = Icons.Filled.PhoneCallback,
                                iconTint = CallAcceptEmerald,
                                title = "Auto-answer calls",
                                subtitle = "Automatically pick up incoming calls after delay",
                                checked = settings.autoAnswerEnabled,
                                onCheckedChange = onAutoAnswerChange,
                                activeTrackColor = CallAcceptEmerald,
                                testTag = "settings_auto_answer_switch",
                            )

                            AnimatedVisibility(visible = settings.autoAnswerEnabled) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "Pick-up delay",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    SegmentedPillSelector(
                                        options = listOf(
                                            0 to "Instant (0s)",
                                            3 to "3 sec",
                                            5 to "5 sec",
                                        ),
                                        selected = settings.autoAnswerDelaySeconds,
                                        onSelect = onAutoAnswerDelayChange,
                                    )
                                }
                            }

                            InsetDivider()

                            SettingsSwitchRow(
                                icon = Icons.Filled.NotificationsActive,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "Background call pop-up",
                                subtitle = "Show compact pop-up over other apps instead of full screen",
                                checked = settings.backgroundCallPopupEnabled,
                                onCheckedChange = onBackgroundPopupChange,
                                testTag = "settings_background_popup_switch",
                            )

                            // Clean mini preview of the pop-up notification behavior
                            AnimatedVisibility(visible = settings.backgroundCallPopupEnabled) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = "Incoming pop-up",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                StatusPill(text = "Pick up", tint = CallAcceptEmerald)
                                                StatusPill(text = "Hang up", tint = RecordDotRed)
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(
                                                text = "After answering",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                StatusPill(text = "Speaker", tint = MaterialTheme.colorScheme.primary)
                                                StatusPill(text = "Hang up", tint = RecordDotRed)
                                            }
                                        }
                                    }
                                }
                            }

                            InsetDivider()

                            SettingsActionRow(
                                icon = Icons.Filled.VolumeUp,
                                iconTint = CallAcceptEmerald,
                                title = "Test Ring & Call Screen",
                                subtitle = "Preview ringtone, animation, Pick up & Hang up",
                                trailing = {
                                    OutlinedButton(
                                        onClick = onTestIncomingCall,
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("settings_test_ring_button"),
                                    ) {
                                        Text("Preview", style = MaterialTheme.typography.labelLarge)
                                    }
                                },
                            )

                            if (simAccounts.size >= 2) {
                                InsetDivider()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconBadge(
                                            icon = Icons.Filled.SimCard,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = "Default Calling SIM",
                                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                            )
                                            Text(
                                                text = "Ask every time or always dial with one SIM",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    val simOptions = remember(simAccounts) {
                                        listOf(DialerSettings.PREF_SIM_ASK to "Ask") +
                                            simAccounts.map { it.id to "SIM ${it.slotNumber}" }
                                    }
                                    SegmentedPillSelector(
                                        options = simOptions,
                                        selected = settings.preferredSimId,
                                        onSelect = onPreferredSimChange,
                                    )
                                }
                            }

                            InsetDivider()

                            SettingsActionRow(
                                icon = Icons.Filled.Block,
                                iconTint = CallEndCrimson,
                                title = "Blocked Numbers",
                                subtitle = "Reject calls silently without ringing",
                                onClick = onOpenBlockedNumbers,
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        StatusPill(
                                            text = blockedCount.toString(),
                                            tint = if (blockedCount > 0) CallEndCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Filled.ChevronRight,
                                            contentDescription = "Manage blocked numbers",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                            )

                            InsetDivider()

                            SettingsActionRow(
                                icon = Icons.Filled.Speed,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = "Speed Dial Keys (2–9)",
                                subtitle = "Long-press keypad digits to call instantly",
                                onClick = onOpenSpeedDials,
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        StatusPill(
                                            text = "$speedDialCount/8",
                                            tint = if (speedDialCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Filled.ChevronRight,
                                            contentDescription = "Manage speed dial keys",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                            )

                            InsetDivider()

                            SettingsSwitchRow(
                                icon = Icons.Filled.Public,
                                iconTint = Color(0xFF0284C7),
                                title = "Auto-prefix dialing",
                                subtitle = "Add country code or 0 on call if missing",
                                checked = settings.autoPrefixEnabled,
                                onCheckedChange = onAutoPrefixEnabledChange,
                                testTag = "settings_auto_prefix_switch",
                            )

                            AnimatedVisibility(visible = settings.autoPrefixEnabled) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable(onClick = onOpenCountryPicker)
                                            .testTag("settings_prefix_country_button"),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Country",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = "${selectedCountry.iso} · ${selectedCountry.name} (${selectedCountry.callingCode})",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Filled.ChevronRight,
                                                contentDescription = "Choose country",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }

                                    SegmentedPillSelector(
                                        options = listOf(
                                            PrefixMode.COUNTRY_CODE to selectedCountry.callingCode,
                                            PrefixMode.TRUNK_ZERO to (selectedCountry.trunkPrefix.ifEmpty { "0" }),
                                            PrefixMode.CUSTOM to "Custom",
                                        ),
                                        selected = settings.prefixMode,
                                        onSelect = onPrefixModeChange,
                                    )

                                    if (settings.prefixMode == PrefixMode.CUSTOM) {
                                        OutlinedTextField(
                                            value = customPrefixDraft,
                                            onValueChange = {
                                                customPrefixDraft = it
                                                onCustomPrefixChange(it)
                                            },
                                            label = { Text("Custom prefix (e.g. +91 or 0)") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("settings_custom_prefix_input"),
                                        )
                                    }

                                    val previewSample = PhoneUtils.applyAutoPrefix(
                                        rawNumber = "9876543210",
                                        enabled = true,
                                        prefix = activePrefix,
                                    )
                                    Text(
                                        text = "Preview: 9876543210 → $previewSample  (skips +/0/short codes)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                // SECTION: CALL RECORDING
                item(key = "section_recording") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("CALL RECORDING")
                        SettingsGroupCard {
                            // Subtle silent-mode assurance strip
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(RecordDotRed.copy(alpha = 0.09f))
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VolumeOff,
                                    contentDescription = null,
                                    tint = RecordDotRed,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Silent mode always active — no announcement voice or beep is played during calls.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            SettingsSwitchRow(
                                icon = Icons.Filled.FiberManualRecord,
                                iconTint = RecordDotRed,
                                title = "Auto-record all calls",
                                subtitle = "Overrides per-contact rules to capture every call",
                                checked = settings.autoRecordAllCalls,
                                onCheckedChange = onAutoRecordAllChange,
                                activeTrackColor = RecordDotRed,
                                testTag = "settings_auto_record_all_switch",
                            )

                            InsetDivider()

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconBadge(
                                        icon = Icons.Filled.GraphicEq,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Audio Quality",
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        )
                                        Text(
                                            text = "Higher bitrate improves voice clarity on playback",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                SegmentedPillSelector(
                                    options = listOf(
                                        AudioQuality.STANDARD to "Standard · 64k",
                                        AudioQuality.HIGH to "HD · 128k",
                                    ),
                                    selected = settings.audioQuality,
                                    onSelect = onAudioQualityChange,
                                )
                            }

                            InsetDivider()

                            val shizukuTint = when (shizukuStatus) {
                                ShizukuStatus.READY -> CallAcceptEmerald
                                ShizukuStatus.PERMISSION_REQUIRED -> CallMissedAmber
                                ShizukuStatus.BLOCKED_BY_OS -> CallEndCrimson
                                ShizukuStatus.NOT_RUNNING, ShizukuStatus.NOT_INSTALLED -> MaterialTheme.colorScheme.secondary
                            }
                            SettingsSwitchRow(
                                icon = Icons.Filled.AutoAwesome,
                                iconTint = shizukuTint,
                                title = "Shizuku Two-Way (No Root)",
                                subtitle = "Records both sides via VOICE_CALL, including earbuds, when supported by firmware",
                                checked = settings.useShizukuRecording,
                                onCheckedChange = onUseShizukuRecordingChange,
                                activeTrackColor = CallAcceptEmerald,
                                testTag = "settings_shizuku_switch",
                            )

                            AnimatedVisibility(visible = settings.useShizukuRecording) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                StatusPill(
                                                    text = shizukuStatus.label,
                                                    tint = shizukuTint,
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = when (shizukuStatus) {
                                                    ShizukuStatus.READY ->
                                                        "Ready (UID 2000). Falls back automatically if OS blocks a call."
                                                    ShizukuStatus.PERMISSION_REQUIRED ->
                                                        "Shizuku is running. Tap Grant to allow SwiftDial."
                                                    ShizukuStatus.NOT_RUNNING ->
                                                        "Start Shizuku once via Wireless Debugging; stays active on mobile data until reboot."
                                                    ShizukuStatus.NOT_INSTALLED ->
                                                        "Install Shizuku to try rootless internal VOICE_CALL recording."
                                                    ShizukuStatus.BLOCKED_BY_OS ->
                                                        shizukuLastError?.takeIf { it.isNotBlank() }
                                                            ?: "Your firmware blocked UID 2000 call audio. Using speaker fallback instead."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        when (shizukuStatus) {
                                            ShizukuStatus.NOT_INSTALLED -> {
                                                OutlinedButton(
                                                    onClick = onOpenShizukuApp,
                                                    shape = RoundedCornerShape(12.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                    modifier = Modifier.testTag("settings_shizuku_get_button"),
                                                ) {
                                                    Text("Get", style = MaterialTheme.typography.labelLarge)
                                                }
                                            }
                                            ShizukuStatus.NOT_RUNNING -> {
                                                OutlinedButton(
                                                    onClick = onOpenShizukuApp,
                                                    shape = RoundedCornerShape(12.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                    modifier = Modifier.testTag("settings_shizuku_open_button"),
                                                ) {
                                                    Text("Open", style = MaterialTheme.typography.labelLarge)
                                                }
                                            }
                                            ShizukuStatus.PERMISSION_REQUIRED -> {
                                                Button(
                                                    onClick = onRequestShizukuPermission,
                                                    shape = RoundedCornerShape(12.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                    modifier = Modifier.testTag("settings_shizuku_grant_button"),
                                                ) {
                                                    Text("Grant", style = MaterialTheme.typography.labelLarge)
                                                }
                                            }
                                            ShizukuStatus.BLOCKED_BY_OS -> {
                                                OutlinedButton(
                                                    onClick = onRetryShizuku,
                                                    shape = RoundedCornerShape(12.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                    modifier = Modifier.testTag("settings_shizuku_retry_button"),
                                                ) {
                                                    Text("Retry", style = MaterialTheme.typography.labelLarge)
                                                }
                                            }
                                            ShizukuStatus.READY -> {
                                                Icon(
                                                    imageVector = Icons.Filled.CheckCircle,
                                                    contentDescription = "Shizuku ready",
                                                    tint = CallAcceptEmerald,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            InsetDivider()

                            SettingsActionRow(
                                icon = Icons.Filled.AccessibilityNew,
                                iconTint = if (accessibilityHelperEnabled) CallAcceptEmerald else CallMissedAmber,
                                title = "Call Audio Helper (Android 12/13)",
                                subtitle = if (accessibilityHelperEnabled) {
                                    "Enabled · Helps stock Android capture audible call voice"
                                } else {
                                    "Optional · Reads zero screen content or text"
                                },
                                onClick = { showAccessibilityGuide = true },
                                trailing = {
                                    if (accessibilityHelperEnabled) {
                                        StatusPill(text = "Active", tint = CallAcceptEmerald)
                                    } else {
                                        OutlinedButton(
                                            onClick = { showAccessibilityGuide = true },
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("settings_accessibility_helper_button"),
                                        ) {
                                            Text("Enable", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                },
                            )

                            InsetDivider()

                            SettingsSwitchRow(
                                icon = Icons.Filled.Tune,
                                iconTint = CallAcceptEmerald,
                                title = "Bypass echo cancellation",
                                subtitle = "Turns off AEC/NS/AGC so ColorOS stops erasing remote speaker audio",
                                checked = settings.bypassAudioEffects,
                                onCheckedChange = onBypassAudioEffectsChange,
                                activeTrackColor = CallAcceptEmerald,
                                testTag = "settings_bypass_dsp_switch",
                            )

                            InsetDivider()

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconBadge(
                                        icon = Icons.Filled.GraphicEq,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Remote Voice Boost",
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        )
                                        Text(
                                            text = "Soft-limited mic boost lifts quiet speakerphone voices",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                SegmentedPillSelector(
                                    options = listOf(
                                        1.0f to "1x",
                                        2.0f to "2x",
                                        3.0f to "3x",
                                        4.0f to "4x",
                                    ),
                                    selected = listOf(1.0f, 2.0f, 3.0f, 4.0f).minByOrNull {
                                        kotlin.math.abs(it - settings.recordingGainBoost)
                                    } ?: 2.0f,
                                    onSelect = onRecordingGainBoostChange,
                                )
                            }

                            InsetDivider()

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconBadge(
                                        icon = Icons.Filled.Mic,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Audio Source Strategy",
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        )
                                        Text(
                                            text = "You can also switch sources live during a test call",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                SegmentedPillSelector(
                                    options = listOf(
                                        RecordingSourceStrategy.AUTO to "Auto",
                                        RecordingSourceStrategy.UNPROCESSED to "Unproc",
                                        RecordingSourceStrategy.VOICE_RECOGNITION to "Voice Rec",
                                    ),
                                    selected = settings.recordingSourceStrategy,
                                    onSelect = onRecordingSourceStrategyChange,
                                )
                                SegmentedPillSelector(
                                    options = listOf(
                                        RecordingSourceStrategy.CAMCORDER to "Camcorder",
                                        RecordingSourceStrategy.MIC to "Mic",
                                        RecordingSourceStrategy.VOICE_COMMUNICATION to "Comm",
                                    ),
                                    selected = settings.recordingSourceStrategy,
                                    onSelect = onRecordingSourceStrategyChange,
                                )
                            }

                            InsetDivider()

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconBadge(
                                        icon = Icons.Filled.VolumeUp,
                                        tint = MaterialTheme.colorScheme.secondary,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Speakerphone Fallback",
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        )
                                        Text(
                                            text = "Restores your previous audio route when recording stops",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                SegmentedPillSelector(
                                    options = listOf(
                                        SpeakerFallbackMode.OFF to "Off",
                                        SpeakerFallbackMode.IF_SILENT to "If silent",
                                        SpeakerFallbackMode.ALWAYS to "Always",
                                    ),
                                    selected = settings.speakerFallbackMode,
                                    onSelect = onSpeakerFallbackModeChange,
                                )
                            }

                            if (settings.lastRecTimestamp > 0L && settings.lastRecSource.isNotBlank()) {
                                InsetDivider()
                                val dspText = if (settings.lastRecDspBypass) "AEC Off" else "AEC On/NA"
                                val gainText = "${settings.lastRecGain.toInt()}x"
                                SettingsActionRow(
                                    icon = if (settings.lastRecWasSilent) Icons.Filled.WarningAmber else Icons.Filled.CheckCircle,
                                    iconTint = if (settings.lastRecWasSilent) CallMissedAmber else CallAcceptEmerald,
                                    title = "Last Recording Check",
                                    subtitle = if (settings.lastRecWasSilent) {
                                        "${settings.lastRecSource} · $dspText · $gainText · Silent"
                                    } else {
                                        "${settings.lastRecSource} · $dspText · $gainText · Peak ${settings.lastRecPeak}"
                                    },
                                    trailing = {
                                        StatusPill(
                                            text = if (settings.lastRecWasSilent) "Silent" else "Audible",
                                            tint = if (settings.lastRecWasSilent) CallMissedAmber else CallAcceptEmerald,
                                        )
                                    },
                                )
                            }

                            InsetDivider()

                            SettingsActionRow(
                                icon = Icons.Filled.Storage,
                                iconTint = MaterialTheme.colorScheme.secondary,
                                title = "Local Storage",
                                subtitle = "$recordingCount clip${if (recordingCount == 1) "" else "s"} · ${PhoneUtils.formatFileSize(totalStorageBytes)} in private storage",
                                trailing = {
                                    if (recordingCount > 0) {
                                        OutlinedButton(
                                            onClick = { confirmClearAll = true },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error,
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("settings_clear_storage_button"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text("Clear", style = MaterialTheme.typography.labelLarge)
                                        }
                                    } else {
                                        StatusPill(text = "Empty", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                            )
                        }
                        Text(
                            text = "Note: On Android 12/13 (ColorOS / OxygenOS / Realme UI), Shizuku attempts internal VOICE_CALL capture (works on mobile data until reboot once started). If your firmware blocks UID 2000 capture, SwiftDial falls back automatically to speakerphone recording. Always follow local consent laws.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }

                // SECTION: DIALER & APPEARANCE
                item(key = "section_appearance") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("DIALER & APPEARANCE")
                        SettingsGroupCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconBadge(
                                        icon = Icons.Filled.Palette,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "App Theme",
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        )
                                        Text(
                                            text = "Choose how SwiftDial looks across all screens",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                ThemeSegmentedSelector(
                                    selected = settings.themeMode,
                                    onSelect = onThemeModeChange,
                                )
                            }

                            InsetDivider()

                            SettingsSwitchRow(
                                icon = Icons.Filled.AutoAwesome,
                                iconTint = Color(0xFF7C3AED),
                                title = "Material You colors",
                                subtitle = "Adapt accent palette to your wallpaper (Android 12+)",
                                checked = settings.dynamicColor,
                                onCheckedChange = onDynamicColorChange,
                                testTag = "settings_dynamic_color_switch",
                            )

                            InsetDivider()

                            SettingsSwitchRow(
                                icon = Icons.Filled.Dialpad,
                                iconTint = Color(0xFF0D9488),
                                title = "Dialpad DTMF tones",
                                subtitle = "Subtle audio feedback when pressing keypad digits",
                                checked = settings.dtmfKeypadTones,
                                onCheckedChange = onDtmfTonesChange,
                                testTag = "settings_dtmf_switch",
                            )

                            InsetDivider()

                            SettingsSwitchRow(
                                icon = Icons.Filled.Vibration,
                                iconTint = Color(0xFFEA580C),
                                title = "Haptic feedback",
                                subtitle = "Crisp vibration pulse on dialpad taps",
                                checked = settings.hapticFeedback,
                                onCheckedChange = onHapticsChange,
                                testTag = "settings_haptics_switch",
                            )

                            if (contactAccounts.size > 1) {
                                InsetDivider()
                                val currentAccountLabel = contactAccounts
                                    .firstOrNull { it.key == settings.defaultContactAccountKey }
                                    ?.let { acct ->
                                        if (acct.isAll) "All (${acct.contactCount})" else "${acct.label} (${acct.contactCount})"
                                    } ?: "All accounts"
                                SettingsActionRow(
                                    icon = Icons.Filled.Call,
                                    iconTint = MaterialTheme.colorScheme.primary,
                                    title = "Default Contact Account",
                                    subtitle = currentAccountLabel,
                                    onClick = { showDefaultAccountPicker = true },
                                    trailing = {
                                        Icon(
                                            imageVector = Icons.Filled.ChevronRight,
                                            contentDescription = "Choose default contact account",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }

                // SECTION: UPDATES & ABOUT
                item(key = "section_updates") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("UPDATES & RELEASES")
                        SettingsGroupCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconBadge(
                                        icon = Icons.Filled.SystemUpdate,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "GitHub Auto-Updater",
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        )
                                        Text(
                                            text = "Current build: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    val pillPair = when (updateState) {
                                        is UpdateCheckState.UpToDate -> "Up to date" to CallAcceptEmerald
                                        is UpdateCheckState.UpdateAvailable -> "v${updateState.remote.versionName}" to RecordDotRed
                                        is UpdateCheckState.Checking -> "Checking" to MaterialTheme.colorScheme.primary
                                        is UpdateCheckState.Error -> "Error" to MaterialTheme.colorScheme.error
                                        else -> "Ready" to MaterialTheme.colorScheme.primary
                                    }
                                    StatusPill(text = pillPair.first, tint = pillPair.second)
                                }

                                Text(
                                    text = "Automatically checks SwiftDial's latest signed release and prompts you to update with one tap.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                Button(
                                    onClick = onCheckForUpdates,
                                    enabled = updateState !is UpdateCheckState.Checking,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("settings_check_updates_button"),
                                ) {
                                    if (updateState is UpdateCheckState.Checking) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Checking for Updates...")
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Check for Updates")
                                    }
                                }

                                val feedbackText = when (updateState) {
                                    is UpdateCheckState.UpToDate -> "You are running the latest version (v${updateState.currentVersionName})."
                                    is UpdateCheckState.UpdateAvailable -> "New release v${updateState.remote.versionName} is ready to install."
                                    is UpdateCheckState.Error -> updateState.message
                                    else -> null
                                }
                                if (feedbackText != null) {
                                    Text(
                                        text = feedbackText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when (updateState) {
                                            is UpdateCheckState.Error -> MaterialTheme.colorScheme.error
                                            is UpdateCheckState.UpToDate -> CallAcceptEmerald
                                            else -> MaterialTheme.colorScheme.primary
                                        },
                                    )
                                }
                            }

                            InsetDivider()

                            SettingsSwitchRow(
                                icon = Icons.Filled.Refresh,
                                iconTint = MaterialTheme.colorScheme.secondary,
                                title = "Auto-check on launch",
                                subtitle = "Show an update popup when GitHub publishes a new APK",
                                checked = settings.autoCheckUpdatesOnLaunch,
                                onCheckedChange = onAutoCheckUpdatesChange,
                                testTag = "settings_auto_check_updates_switch",
                            )
                        }
                    }
                }

                // Clean footer metadata
                item(key = "footer") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "SwiftDial · v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "On-device call recordings · Zero voice announcements",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        )
                    }
                }
            }
        }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Delete all recordings?") },
            text = { Text("All $recordingCount local call recordings will be permanently removed from this device.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearAll = false
                        onDeleteAllRecordings()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Delete All")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showDefaultAccountPicker) {
        AlertDialog(
            onDismissRequest = { showDefaultAccountPicker = false },
            title = { Text("Default Contact Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Applies to both the Contacts tab and Keypad T9 matches when SwiftDial opens.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    contactAccounts.forEach { account ->
                        val selected = account.key == settings.defaultContactAccountKey
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onDefaultContactAccountChange(account.key)
                                    showDefaultAccountPicker = false
                                }
                                .testTag("settings_account_option_${account.key}"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            ) {
                                Icon(
                                    imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (account.isAll) "All Contacts" else account.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${account.contactCount} contact${if (account.contactCount == 1) "" else "s"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDefaultAccountPicker = false }) {
                    Text("Close")
                }
            },
        )
    }

    if (showAccessibilityGuide) {
        AlertDialog(
            onDismissRequest = { showAccessibilityGuide = false },
            title = { Text("Enable Call Audio Helper") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "On stock Android 12/13, enabling this optional helper lets compatible phones capture audible call audio without root.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "1. Tap Open Settings below.\n2. Find Downloaded apps → SwiftDial Call Audio Helper and turn it ON.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Privacy: Reads zero screen text, passwords, notifications, or UI events.",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = CallAcceptEmerald,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccessibilityGuide = false
                        onOpenAccessibilitySettings()
                    },
                    modifier = Modifier.testTag("accessibility_guide_open_settings"),
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccessibilityGuide = false }) {
                    Text("Close")
                }
            },
        )
    }
}

@Composable
private fun HeroIdentityCard(
    isDefaultDialer: Boolean,
    autoRecordAll: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    ),
                )
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                    ) {
                        PulsingRecordDot(size = 7.dp, color = RecordDotRed)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "SwiftDial",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(
                            text = if (isDefaultDialer) "Default Dialer" else "Not Default",
                            tint = if (isDefaultDialer) CallAcceptEmerald else CallMissedAmber,
                        )
                        StatusPill(
                            text = if (autoRecordAll) "Auto-Rec All" else "Silent Rec",
                            tint = RecordDotRed,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
        ),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}

@Composable
private fun SettingsGroupCard(
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp)),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun InsetDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        thickness = 0.8.dp,
        modifier = Modifier.padding(start = 66.dp, end = 16.dp),
    )
}

@Composable
private fun IconBadge(
    icon: ImageVector,
    tint: Color,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun StatusPill(
    text: String,
    tint: Color,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.14f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = tint,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        IconBadge(icon = icon, tint = iconTint)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        trailing()
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    activeTrackColor: Color = MaterialTheme.colorScheme.primary,
    testTag: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        IconBadge(icon = icon, tint = iconTint)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = activeTrackColor,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun PermissionChecklistItem(label: String, granted: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
    ) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = if (granted) "Granted" else "Needed",
            tint = if (granted) CallAcceptEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (granted) "Allowed" else "Needed",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = if (granted) CallAcceptEmerald else MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun ThemeSegmentedSelector(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
) {
    val options = listOf(
        Triple(ThemeMode.SYSTEM, "System", Icons.Filled.BrightnessAuto),
        Triple(ThemeMode.LIGHT, "Light", Icons.Filled.LightMode),
        Triple(ThemeMode.DARK, "Dark", Icons.Filled.DarkMode),
    )
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { (mode, label, icon) ->
                val isSelected = selected == mode
                val bg by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    label = "theme_seg_bg",
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "theme_seg_fg",
                )
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = bg,
                    shadowElevation = if (isSelected) 1.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(11.dp))
                        .clickable { onSelect(mode) }
                        .testTag("settings_theme_${mode.name.lowercase()}"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(vertical = 10.dp),
                    ) {
                        Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = fg,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> SegmentedPillSelector(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { (value, label) ->
                val isSelected = selected == value
                val bg by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    label = "pill_seg_bg",
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "pill_seg_fg",
                )
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = bg,
                    shadowElevation = if (isSelected) 1.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(11.dp))
                        .clickable { onSelect(value) },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = fg,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
