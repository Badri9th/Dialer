package com.example.ui.screens

import android.media.AudioManager
import android.media.ToneGenerator
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DialerContact
import com.example.ui.components.ContactAvatar
import com.example.ui.components.SilentRecordBadge
import com.example.ui.theme.CallAcceptEmerald
import com.example.ui.theme.RecordDotRed
import com.example.util.PhoneUtils

private data class DialKey(val digit: String, val letters: String, val tone: Int)

private val keypadRows = listOf(
    listOf(
        DialKey("1", "∞", ToneGenerator.TONE_DTMF_1),
        DialKey("2", "ABC", ToneGenerator.TONE_DTMF_2),
        DialKey("3", "DEF", ToneGenerator.TONE_DTMF_3),
    ),
    listOf(
        DialKey("4", "GHI", ToneGenerator.TONE_DTMF_4),
        DialKey("5", "JKL", ToneGenerator.TONE_DTMF_5),
        DialKey("6", "MNO", ToneGenerator.TONE_DTMF_6),
    ),
    listOf(
        DialKey("7", "PQRS", ToneGenerator.TONE_DTMF_7),
        DialKey("8", "TUV", ToneGenerator.TONE_DTMF_8),
        DialKey("9", "WXYZ", ToneGenerator.TONE_DTMF_9),
    ),
    listOf(
        DialKey("*", "", ToneGenerator.TONE_DTMF_S),
        DialKey("0", "+", ToneGenerator.TONE_DTMF_0),
        DialKey("#", "", ToneGenerator.TONE_DTMF_P),
    ),
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KeypadScreen(
    dialQuery: String,
    t9Matches: List<DialerContact>,
    autoRecordNumbers: Set<String>,
    dtmfEnabled: Boolean,
    hapticEnabled: Boolean,
    onDigitPress: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCall: (String) -> Unit,
    onOpenContact: (DialerContact) -> Unit,
    onToggleAutoRecord: (String, String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val toneGenerator = remember(dtmfEnabled) {
        if (dtmfEnabled) {
            runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 45) }.getOrNull()
        } else {
            null
        }
    }
    DisposableEffect(toneGenerator) {
        onDispose { runCatching { toneGenerator?.release() } }
    }

    val normalizedDial = PhoneUtils.normalizeNumber(dialQuery)
    val isDialAutoRecord = normalizedDial.isNotEmpty() && normalizedDial in autoRecordNumbers

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Live T9 contact match strip
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            reverseLayout = false,
        ) {
            if (dialQuery.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            SilentRecordBadge(text = "Silent recording · Zero announcements")
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Type a number or T9 name to dial instantly",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(t9Matches, key = { it.normalizedNumber }) { contact ->
                    val autoRec = contact.normalizedNumber in autoRecordNumbers
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .combinedClickable(
                                onClick = { onCall(contact.phoneNumber) },
                                onLongClick = { onOpenContact(contact) },
                            )
                            .testTag("t9_match_row_${contact.normalizedNumber}"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            ContactAvatar(
                                name = contact.displayName,
                                fallbackNumber = contact.phoneNumber,
                                size = 40.dp,
                                showAutoRecordDot = autoRec,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = contact.phoneNumber,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            if (autoRec) {
                                SilentRecordBadge(text = "Auto")
                                Spacer(Modifier.width(4.dp))
                            }
                            IconButton(onClick = { onCall(contact.phoneNumber) }) {
                                Icon(
                                    imageVector = Icons.Filled.Call,
                                    contentDescription = "Call ${contact.displayName}",
                                    tint = CallAcceptEmerald,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Dialed number readout
        AnimatedVisibility(visible = dialQuery.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDialAutoRecord) {
                        RecordDotRed.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(
                            onClick = {
                                val matchedName = t9Matches.firstOrNull {
                                    it.normalizedNumber == normalizedDial
                                }?.displayName ?: dialQuery
                                onToggleAutoRecord(dialQuery, matchedName, !isDialAutoRecord)
                            },
                        )
                        .testTag("keypad_toggle_auto_record_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FiberManualRecord,
                            contentDescription = "Toggle silent auto-record for this number",
                            tint = if (isDialAutoRecord) RecordDotRed else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isDialAutoRecord) "Auto-Rec ON" else "Auto-Rec",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDialAutoRecord) RecordDotRed else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
        ) {
            Text(
                text = PhoneUtils.formatDialDisplay(dialQuery),
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = if (dialQuery.length > 13) 24.sp else 32.sp,
                    letterSpacing = 1.sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dial_number_display"),
            )
        }

        Spacer(Modifier.height(6.dp))

        // Precision 3x4 keypad grid
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            keypadRows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                ) {
                    row.forEach { key ->
                        DialKeyButton(
                            digit = key.digit,
                            letters = key.letters,
                            onClick = {
                                if (hapticEnabled) {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                }
                                toneGenerator?.startTone(key.tone, 65)
                                onDigitPress(key.digit)
                            },
                            onLongClick = if (key.digit == "0") {
                                {
                                    if (hapticEnabled) {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    }
                                    onDigitPress("+")
                                }
                            } else null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dial_key_${key.digit}"),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Primary Call action row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Spacer(modifier = Modifier.size(64.dp))

            Surface(
                shape = CircleShape,
                color = CallAcceptEmerald,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = {
                            if (hapticEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            }
                            onCall(dialQuery)
                        },
                    )
                    .testTag("keypad_call_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = "Place call",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            Box(
                modifier = Modifier.size(64.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (dialQuery.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = {
                                    if (hapticEnabled) {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    }
                                    onBackspace()
                                },
                                onLongClick = {
                                    if (hapticEnabled) {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    }
                                    onClear()
                                },
                            )
                            .testTag("keypad_backspace_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                contentDescription = "Delete last digit",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialKeyButton(
    digit: String,
    letters: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(22.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = digit,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 27.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (letters.isNotEmpty()) {
                Text(
                    text = letters,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 1.4.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
