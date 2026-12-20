package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.PlaybackState
import com.example.data.model.ContactRecordingGroup
import com.example.data.model.RecordingUiItem
import com.example.ui.RecordingsFilter
import com.example.ui.components.ContactAvatar
import com.example.ui.components.RecordingCard
import com.example.ui.components.SilentRecordBadge
import com.example.ui.theme.RecordDotRed
import com.example.util.PhoneUtils

@Composable
fun RecordingsScreen(
    recordings: List<RecordingUiItem>,
    groupedByContact: List<ContactRecordingGroup>,
    filter: RecordingsFilter,
    playbackState: PlaybackState,
    autoRecordNumbers: Set<String>,
    onFilterChange: (RecordingsFilter) -> Unit,
    onPlayPause: (RecordingUiItem) -> Unit,
    onSeek: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleFavorite: (RecordingUiItem) -> Unit,
    onShare: (RecordingUiItem) -> Unit,
    onDelete: (RecordingUiItem) -> Unit,
    onToggleAutoRecord: (String, String, Boolean) -> Unit,
    onOpenContactByNumber: (String, String?) -> Unit,
    onOpenVoiceClipRecorder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalDurationMs = remember(recordings) { recordings.sumOf { it.durationMs } }
    val totalSizeBytes = remember(recordings) { recordings.sumOf { it.fileSizeBytes } }
    var expandedGroup by remember { mutableStateOf<String?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact stats & silent indicator header
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    StatColumn(label = "Clips", value = recordings.size.toString())
                    StatColumn(label = "Duration", value = PhoneUtils.formatDuration(totalDurationMs))
                    StatColumn(label = "Storage", value = PhoneUtils.formatFileSize(totalSizeBytes))
                    SilentRecordBadge(text = "Silent")
                }
            }

            // Filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RecordingsFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { onFilterChange(option) },
                        label = { Text(option.label) },
                        modifier = Modifier.testTag("recordings_filter_${option.name.lowercase()}"),
                    )
                }
            }

            if (recordings.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_empty_recordings),
                        contentDescription = "No recordings illustration",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth(0.82f)
                            .height(145.dp)
                            .clip(RoundedCornerShape(22.dp)),
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = if (filter == RecordingsFilter.STARRED) {
                            "No starred recordings"
                        } else {
                            "No call recordings yet"
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Turn on Auto-Record for any contact, tap Record during calls, or capture a test clip with inline playback controls.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = onOpenVoiceClipRecorder,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("empty_record_clip_button"),
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Record Clip Now")
                    }
                }
            } else if (filter == RecordingsFilter.BY_CONTACT) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(groupedByContact, key = { it.normalizedNumber }) { group ->
                        val isExpanded = expandedGroup == group.normalizedNumber || groupedByContact.size == 1
                        val isAuto = group.normalizedNumber in autoRecordNumbers

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            expandedGroup = if (isExpanded) null else group.normalizedNumber
                                        }
                                        .padding(vertical = 4.dp),
                                ) {
                                    ContactAvatar(
                                        name = group.displayName,
                                        fallbackNumber = group.phoneNumber,
                                        size = 42.dp,
                                        showAutoRecordDot = isAuto,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = group.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${group.recordings.size} clip${if (group.recordings.size == 1) "" else "s"} · ${PhoneUtils.formatDuration(group.totalDurationMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = isAuto,
                                        onCheckedChange = { enabled ->
                                            onToggleAutoRecord(group.phoneNumber, group.displayName, enabled)
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = RecordDotRed,
                                        ),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = if (isExpanded) "Collapse contact clips" else "Expand contact clips",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                AnimatedVisibility(visible = isExpanded) {
                                    Column(
                                        modifier = Modifier.padding(top = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        group.recordings.forEach { rec ->
                                            RecordingCard(
                                                recording = rec,
                                                playbackState = playbackState,
                                                onPlayPause = { onPlayPause(rec) },
                                                onSeek = onSeek,
                                                onCycleSpeed = onCycleSpeed,
                                                onToggleFavorite = { onToggleFavorite(rec) },
                                                onShare = { onShare(rec) },
                                                onDelete = { onDelete(rec) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(recordings, key = { it.id }) { rec ->
                        RecordingCard(
                            recording = rec,
                            playbackState = playbackState,
                            onPlayPause = { onPlayPause(rec) },
                            onSeek = onSeek,
                            onCycleSpeed = onCycleSpeed,
                            onToggleFavorite = { onToggleFavorite(rec) },
                            onShare = { onShare(rec) },
                            onDelete = { onDelete(rec) },
                            onOpenContact = { onOpenContactByNumber(rec.phoneNumber, rec.contactName) },
                        )
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = onOpenVoiceClipRecorder,
            icon = { Icon(Icons.Filled.Mic, contentDescription = null) },
            text = { Text("Record Clip") },
            containerColor = RecordDotRed,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("recordings_record_clip_fab"),
        )
    }
}

@Composable
private fun StatColumn(label: String, value: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
