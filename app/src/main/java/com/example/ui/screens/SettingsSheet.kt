package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.local.AudioQuality
import com.example.data.local.DialerSettings
import com.example.data.local.ThemeMode
import com.example.data.model.PermissionsStatus
import com.example.ui.theme.CallAcceptEmerald
import com.example.ui.theme.RecordDotRed
import com.example.update.UpdateCheckState
import com.example.util.PhoneUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: DialerSettings,
    permissions: PermissionsStatus,
    updateState: UpdateCheckState,
    recordingCount: Int,
    totalStorageBytes: Long,
    onGrantPermissions: () -> Unit,
    onGrantInstallPermission: () -> Unit,
    onSetDefaultDialer: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAutoRecordAllChange: (Boolean) -> Unit,
    onDtmfTonesChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onAudioQualityChange: (AudioQuality) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onUpdateUrlChange: (String) -> Unit,
    onAutoCheckUpdatesChange: (Boolean) -> Unit,
    onCheckForUpdates: (String) -> Unit,
    onDeleteAllRecordings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmClearAll by remember { mutableStateOf(false) }
    var urlDraft by remember(settings.updateVersionJsonUrl) { mutableStateOf(settings.updateVersionJsonUrl) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "SwiftDial Settings",
                style = MaterialTheme.typography.headlineMedium,
            )

            // Default Dialer status
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = null,
                        tint = if (permissions.isDefaultDialer) CallAcceptEmerald else MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Default Phone App", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (permissions.isDefaultDialer) {
                                "Active · Handles live calls directly"
                            } else {
                                "Set as default for in-call controls & auto-record"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!permissions.isDefaultDialer) {
                        Button(
                            onClick = onSetDefaultDialer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("settings_default_dialer_button"),
                        ) {
                            Text("Enable")
                        }
                    }
                }
            }

            // Permissions checklist
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Permissions", style = MaterialTheme.typography.titleSmall)
                    PermissionRow("Phone Calling", permissions.hasCallPhone)
                    PermissionRow("Call History Log", permissions.hasReadCallLog)
                    PermissionRow("Contacts Access", permissions.hasReadContacts)
                    PermissionRow("Microphone (Recording)", permissions.hasRecordAudio)
                    PermissionRow("Phone State Detection", permissions.hasReadPhoneState)
                    PermissionRow("Notifications", permissions.hasNotifications)
                    if (!permissions.allCoreGranted || !permissions.hasNotifications) {
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = onGrantPermissions,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_grant_permissions_button"),
                        ) {
                            Text("Grant Missing Permissions")
                        }
                    }
                }
            }

            // Silent Call Recording preferences
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.FiberManualRecord,
                            contentDescription = null,
                            tint = RecordDotRed,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Call Recording (Silent)", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = "No announcement voice, beep, or TTS message is ever played when recording starts or stops.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SettingsToggleRow(
                        title = "Auto-record all calls",
                        subtitle = "Override per-contact rules to record every call silently",
                        checked = settings.autoRecordAllCalls,
                        onCheckedChange = onAutoRecordAllChange,
                        testTag = "settings_auto_record_all_switch",
                    )
                    Text("Audio Quality", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioQuality.entries.forEach { q ->
                            FilterChip(
                                selected = settings.audioQuality == q,
                                onClick = { onAudioQualityChange(q) },
                                label = { Text(q.label) },
                            )
                        }
                    }
                    Text(
                        text = "Note: Two-way call audio capture depends on your Android version, hardware, and region. Always comply with local call-recording laws.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    )
                }
            }

            // Dialer & Appearance
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Keypad & Appearance", style = MaterialTheme.typography.titleSmall)
                    SettingsToggleRow(
                        title = "Dialpad DTMF tones",
                        subtitle = "Soft audio feedback when pressing keypad digits",
                        checked = settings.dtmfKeypadTones,
                        onCheckedChange = onDtmfTonesChange,
                        testTag = "settings_dtmf_switch",
                    )
                    SettingsToggleRow(
                        title = "Haptic feedback",
                        subtitle = "Subtle vibration on key taps",
                        checked = settings.hapticFeedback,
                        onCheckedChange = onHapticsChange,
                        testTag = "settings_haptics_switch",
                    )
                    SettingsToggleRow(
                        title = "Material You dynamic color",
                        subtitle = "Match system wallpaper colors on Android 12+",
                        checked = settings.dynamicColor,
                        onCheckedChange = onDynamicColorChange,
                        testTag = "settings_dynamic_color_switch",
                    )
                    Text("Theme", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                }
            }

            // App Updates (GitHub version.json)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("App Updates (GitHub)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Installed: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it },
                        label = { Text("GitHub version.json URL") },
                        placeholder = { Text("https://raw.githubusercontent.com/user/repo/main/version.json") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_update_url_input"),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onUpdateUrlChange(urlDraft.trim())
                                onCheckForUpdates(urlDraft.trim())
                            },
                            enabled = updateState !is UpdateCheckState.Checking,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_check_updates_button"),
                        ) {
                            if (updateState is UpdateCheckState.Checking) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Checking...")
                            } else {
                                Text("Check for Updates")
                            }
                        }
                        if (!permissions.hasInstallPackages) {
                            OutlinedButton(
                                onClick = onGrantInstallPermission,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("settings_allow_install_button"),
                            ) {
                                Text("Allow Install")
                            }
                        }
                    }

                    val statusText = when (updateState) {
                        is UpdateCheckState.UpToDate -> "You are on the latest version (v${updateState.currentVersionName})."
                        is UpdateCheckState.UpdateAvailable -> "Update v${updateState.remote.versionName} available!"
                        is UpdateCheckState.Error -> updateState.message
                        is UpdateCheckState.Checking -> "Contacting GitHub..."
                        else -> null
                    }
                    if (statusText != null) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = when (updateState) {
                                is UpdateCheckState.Error -> MaterialTheme.colorScheme.error
                                is UpdateCheckState.UpToDate -> CallAcceptEmerald
                                else -> MaterialTheme.colorScheme.primary
                            },
                        )
                    }

                    SettingsToggleRow(
                        title = "Auto-check on launch",
                        subtitle = "Show popup automatically when GitHub has a newer APK",
                        checked = settings.autoCheckUpdatesOnLaunch,
                        onCheckedChange = onAutoCheckUpdatesChange,
                        testTag = "settings_auto_check_updates_switch",
                    )

                    PermissionRow("Install APK Updates", permissions.hasInstallPackages)
                }
            }

            // Storage summary
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Local Recordings Storage", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "$recordingCount clip${if (recordingCount == 1) "" else "s"} · ${PhoneUtils.formatFileSize(totalStorageBytes)} (app-private)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (recordingCount > 0) {
                        OutlinedButton(
                            onClick = { confirmClearAll = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear")
                        }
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
}

@Composable
private fun PermissionRow(label: String, granted: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = if (granted) "Granted" else "Not granted",
            tint = if (granted) CallAcceptEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (granted) "Allowed" else "Needed",
            style = MaterialTheme.typography.labelSmall,
            color = if (granted) CallAcceptEmerald else MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}
