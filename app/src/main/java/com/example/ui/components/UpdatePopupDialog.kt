package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.update.RemoteAppVersion
import com.example.update.UpdateCheckState
import java.io.File

@Composable
fun UpdatePopupDialog(
    state: UpdateCheckState,
    hasInstallPermission: Boolean,
    onDownload: (RemoteAppVersion) -> Unit,
    onGrantInstallPermission: () -> Unit,
    onInstallApk: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    when (state) {
        is UpdateCheckState.UpdateAvailable -> {
            val remote = state.remote
            AlertDialog(
                onDismissRequest = { if (!remote.mandatory) onDismiss() },
                icon = {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp),
                    )
                },
                title = {
                    Text(text = "Update Available · v${remote.versionName}")
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Installed: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) → Latest: v${remote.versionName} (build ${remote.versionCode})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = remote.releaseNotes.ifBlank { "Bug fixes and performance improvements." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                            )
                        }
                        if (remote.apkUrl.isBlank()) {
                            Text(
                                text = "Release metadata found, but apkUrl is empty in version.json.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onDownload(remote) },
                        enabled = remote.apkUrl.startsWith("https://"),
                        modifier = Modifier.testTag("update_popup_download_button"),
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Update Now")
                    }
                },
                dismissButton = {
                    if (!remote.mandatory) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("update_popup_later_button"),
                        ) {
                            Text("Later")
                        }
                    }
                },
            )
        }

        is UpdateCheckState.Downloading -> {
            AlertDialog(
                onDismissRequest = {},
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                title = { Text("Downloading v${state.remote.versionName}") },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LinearProgressIndicator(
                            progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Fetching signed APK from GitHub...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${state.progressPercent}%",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                },
                confirmButton = {},
            )
        }

        is UpdateCheckState.ReadyToInstall -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.InstallMobile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                },
                title = { Text("Ready to Install v${state.remote.versionName}") },
                text = {
                    Text(
                        text = if (hasInstallPermission) {
                            "The signed APK has finished downloading. Tap Install to upgrade SwiftDial."
                        } else {
                            "Allow SwiftDial to install app updates on this device, then tap Install."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    if (hasInstallPermission) {
                        Button(
                            onClick = { onInstallApk(state.apkFile) },
                            modifier = Modifier.testTag("update_popup_install_button"),
                        ) {
                            Text("Install Update")
                        }
                    } else {
                        Button(
                            onClick = onGrantInstallPermission,
                            modifier = Modifier.testTag("update_popup_grant_install_button"),
                        ) {
                            Text("Allow Install")
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                },
            )
        }

        else -> Unit
    }
}
