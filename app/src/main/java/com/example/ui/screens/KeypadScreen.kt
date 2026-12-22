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
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.example.data.local.DialerSettings
import com.example.data.local.SpeedDialEntity
import com.example.data.model.DialerContact
import com.example.data.model.SimAccountInfo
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
    speedDials: Map<Int, SpeedDialEntity>,
    simAccounts: List<SimAccountInfo>,
    preferredSimId: String,
    activeAutoPrefix: String?,
    activeContactAccountLabel: String? = null,
    dtmfEnabled: Boolean,
    hapticEnabled: Boolean,
    onDigitPress: (String) -> Unit,
    onPasteNumber: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onSpeedDialLongPress: (Int) -> Unit,
    onSelectSim: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCall: (String) -> Unit,
    onOpenContact: (DialerContact) -> Unit,
    onToggleAutoRecord: (String, String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var showPasteMenu by remember { mutableStateOf(false) }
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
                            if (!activeContactAccountLabel.isNullOrBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Account: $activeContactAccountLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            } else {
                if (!activeContactAccountLabel.isNullOrBlank()) {
                    item(key = "t9_account_hint") {
                        Text(
                            text = "Searching in $activeContactAccountLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }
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

        // Dual-SIM quick switcher (only shown when 2+ SIMs detected)
        if (simAccounts.size >= 2) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.SimCard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                val askSelected = preferredSimId == DialerSettings.PREF_SIM_ASK
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (askSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .combinedClickable(onClick = { onSelectSim(DialerSettings.PREF_SIM_ASK) })
                        .testTag("keypad_sim_ask"),
                ) {
                    Text(
                        text = "Ask",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (askSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                simAccounts.forEach { sim ->
                    val selected = preferredSimId == sim.id
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .combinedClickable(onClick = { onSelectSim(sim.id) })
                            .testTag("keypad_sim_${sim.slotNumber}"),
                    ) {
                        Text(
                            text = "SIM ${sim.slotNumber}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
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

        val dashedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
        val handlePaste = {
            val clipText = clipboard.getText()?.text.orEmpty()
            val sanitized = PhoneUtils.sanitizeDialInput(clipText)
            if (sanitized.isNotEmpty()) {
                if (hapticEnabled) {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                }
                onPasteNumber(sanitized)
            } else {
                onShowMessage("Clipboard has no phone number to paste")
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .drawBehind {
                        drawRoundRect(
                            color = dashedBorderColor,
                            cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
                            style = Stroke(
                                width = 1.4.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f), 0f),
                            ),
                        )
                    }
                    .clip(RoundedCornerShape(20.dp))
                    .combinedClickable(
                        onClick = {
                            if (dialQuery.isEmpty()) {
                                val hasDigits = PhoneUtils.sanitizeDialInput(
                                    clipboard.getText()?.text.orEmpty(),
                                ).isNotEmpty()
                                if (hasDigits) {
                                    handlePaste()
                                }
                            }
                        },
                        onLongClick = {
                            if (hapticEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            }
                            showPasteMenu = true
                        },
                    )
                    .padding(horizontal = 16.dp)
                    .testTag("dial_number_display"),
            ) {
                if (dialQuery.isEmpty()) {
                    Icon(
                        imageVector = Icons.Filled.ContentPaste,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (!activeAutoPrefix.isNullOrBlank()) {
                            "Paste or enter number ($activeAutoPrefix auto)"
                        } else {
                            "Paste or enter number"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = PhoneUtils.formatDialDisplay(dialQuery),
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontSize = if (dialQuery.length > 13) 24.sp else 30.sp,
                            letterSpacing = 1.sp,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.StartEllipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            DropdownMenu(
                expanded = showPasteMenu,
                onDismissRequest = { showPasteMenu = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Paste") },
                    leadingIcon = {
                        Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    onClick = {
                        showPasteMenu = false
                        handlePaste()
                    },
                    modifier = Modifier.testTag("keypad_menu_paste"),
                )
                if (dialQuery.isNotEmpty()) {
                    DropdownMenuItem(
                        text = { Text("Copy") },
                        leadingIcon = {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showPasteMenu = false
                            clipboard.setText(AnnotatedString(dialQuery))
                            onShowMessage("Number copied")
                        },
                        modifier = Modifier.testTag("keypad_menu_copy"),
                    )
                    DropdownMenuItem(
                        text = { Text("Clear") },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            showPasteMenu = false
                            onClear()
                        },
                        modifier = Modifier.testTag("keypad_menu_clear"),
                    )
                }
            }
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
                        val speedDigit = key.digit.toIntOrNull()?.takeIf { it in 2..9 }
                        val hasSpeedDial = speedDigit != null && speedDials.containsKey(speedDigit)
                        DialKeyButton(
                            digit = key.digit,
                            letters = key.letters,
                            hasSpeedDial = hasSpeedDial,
                            onClick = {
                                if (hapticEnabled) {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                }
                                toneGenerator?.startTone(key.tone, 65)
                                onDigitPress(key.digit)
                            },
                            onLongClick = when {
                                key.digit == "0" -> {
                                    {
                                        if (hapticEnabled) {
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        }
                                        onDigitPress("+")
                                    }
                                }
                                speedDigit != null -> {
                                    {
                                        if (hapticEnabled) {
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        }
                                        onSpeedDialLongPress(speedDigit)
                                    }
                                }
                                else -> null
                            },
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
    hasSpeedDial: Boolean,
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
        Box(modifier = Modifier.fillMaxSize()) {
            if (hasSpeedDial) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 12.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(CallAcceptEmerald),
                )
            }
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
}
