package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CallDirection
import com.example.data.model.CallLogEntry
import com.example.ui.RecentsFilter
import com.example.ui.components.ContactAvatar
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SilentRecordBadge
import com.example.ui.components.SwipeCallMessageRow
import com.example.ui.theme.CallAcceptEmerald
import com.example.ui.theme.CallEndCrimson
import com.example.ui.theme.RecordDotRed
import com.example.util.PhoneUtils

@Composable
fun RecentsScreen(
    logs: List<CallLogEntry>,
    filter: RecentsFilter,
    hasCallLogPermission: Boolean,
    recordedNumbersSet: Set<String>,
    autoRecordNumbers: Set<String>,
    blockedNumbersSet: Set<String>,
    onFilterChange: (RecentsFilter) -> Unit,
    onCall: (String) -> Unit,
    onMessage: (String) -> Unit,
    onToggleAutoRecord: (String, String, Boolean) -> Unit,
    onToggleBlock: (String, String, Boolean) -> Unit,
    onOpenDetails: (String, String?) -> Unit,
    onGrantPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expandedId by remember { mutableStateOf<Long?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RecentsFilter.entries.forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = { onFilterChange(option) },
                    label = { Text(option.label) },
                    modifier = Modifier.testTag("recents_filter_${option.name.lowercase()}"),
                )
            }
        }

        if (!hasCallLogPermission) {
            EmptyStateView(
                icon = Icons.Filled.History,
                title = "Call log access needed",
                subtitle = "Grant call log permission so SwiftDial can show your recent and missed calls cleanly.",
                actionLabel = "Grant Permissions",
                onAction = onGrantPermission,
            )
            return@Column
        }

        if (logs.isEmpty()) {
            EmptyStateView(
                icon = Icons.Filled.History,
                title = "No recent calls yet",
                subtitle = if (filter == RecentsFilter.ALL) {
                    "Calls placed or received on this device will appear here instantly."
                } else {
                    "No ${filter.label.lowercase()} calls match this filter."
                },
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(logs, key = { it.id }) { entry ->
                val isExpanded = expandedId == entry.id
                val hasRecording = entry.normalizedNumber in recordedNumbersSet
                val isAutoRec = entry.normalizedNumber in autoRecordNumbers
                val isBlocked = entry.normalizedNumber in blockedNumbersSet
                val displayName = entry.cachedName ?: entry.phoneNumber
                val isMissed = entry.direction == CallDirection.MISSED || entry.direction == CallDirection.REJECTED

                SwipeCallMessageRow(
                    onSwipeCall = { onCall(entry.phoneNumber) },
                    onSwipeMessage = { onMessage(entry.phoneNumber) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isExpanded) {
                            MaterialTheme.colorScheme.surfaceContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { expandedId = if (isExpanded) null else entry.id }
                            .testTag("recent_call_row_${entry.id}"),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                ContactAvatar(
                                    name = entry.cachedName,
                                    fallbackNumber = entry.phoneNumber,
                                    size = 44.dp,
                                    showAutoRecordDot = isAutoRec,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isMissed || isBlocked) CallEndCrimson else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (isBlocked) {
                                            Spacer(Modifier.width(6.dp))
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = CallEndCrimson.copy(alpha = 0.14f),
                                            ) {
                                                Text(
                                                    text = "Blocked",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CallEndCrimson,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        } else if (hasRecording) {
                                            Spacer(Modifier.width(6.dp))
                                            SilentRecordBadge(text = "REC")
                                        }
                                    }
                                Spacer(Modifier.height(2.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = when (entry.direction) {
                                            CallDirection.INCOMING -> Icons.AutoMirrored.Filled.CallReceived
                                            CallDirection.OUTGOING -> Icons.AutoMirrored.Filled.CallMade
                                            else -> Icons.AutoMirrored.Filled.CallMissed
                                        },
                                        contentDescription = entry.direction.name,
                                        tint = when (entry.direction) {
                                            CallDirection.MISSED, CallDirection.REJECTED, CallDirection.BLOCKED -> CallEndCrimson
                                            CallDirection.OUTGOING -> MaterialTheme.colorScheme.primary
                                            CallDirection.INCOMING -> CallAcceptEmerald
                                        },
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    val durationPart = if (entry.durationSeconds > 0) {
                                        " · ${PhoneUtils.formatCallSeconds(entry.durationSeconds)}"
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = "${PhoneUtils.formatRelativeTime(entry.timestampMs)}$durationPart",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onCall(entry.phoneNumber) },
                                modifier = Modifier.testTag("recent_call_button_${entry.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Call,
                                    contentDescription = "Call $displayName",
                                    tint = CallAcceptEmerald,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                TextButton(onClick = { onMessage(entry.phoneNumber) }) {
                                    Icon(Icons.Filled.Message, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Text")
                                }
                                TextButton(
                                    onClick = { onToggleAutoRecord(entry.phoneNumber, displayName, !isAutoRec) },
                                ) {
                                    Icon(
                                        Icons.Filled.FiberManualRecord,
                                        contentDescription = null,
                                        tint = if (isAutoRec) RecordDotRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isAutoRec) "Auto ON" else "Rec")
                                }
                                TextButton(
                                    onClick = { onToggleBlock(entry.phoneNumber, displayName, !isBlocked) },
                                    modifier = Modifier.testTag("recent_block_button_${entry.id}"),
                                ) {
                                    Icon(
                                        Icons.Filled.Block,
                                        contentDescription = null,
                                        tint = if (isBlocked) CallAcceptEmerald else CallEndCrimson,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (isBlocked) "Unblock" else "Block",
                                        color = if (isBlocked) CallAcceptEmerald else CallEndCrimson,
                                    )
                                }
                                TextButton(onClick = { onOpenDetails(entry.phoneNumber, entry.cachedName) }) {
                                    Icon(
                                        if (hasRecording) Icons.Filled.GraphicEq else Icons.Filled.Person,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (hasRecording) "Clips" else "Info")
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}
