package com.example.ui.screens

import android.os.SystemClock
import android.telecom.CallAudioState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapCalls
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.ActiveRecordingState
import com.example.audio.CallRecorderManager
import com.example.audio.RecordingAudioHealth
import com.example.data.model.QuickSmsReplies
import com.example.telecom.ActiveCallPhase
import com.example.telecom.ActiveCallUiState
import com.example.telecom.CallStateManager
import com.example.telecom.SecondaryCallUiState
import com.example.ui.components.ContactAvatar
import com.example.ui.components.PulsingRecordDot
import com.example.ui.theme.CallAcceptEmerald
import com.example.ui.theme.CallEndCrimson
import com.example.ui.theme.CallMissedAmber
import com.example.ui.theme.RecordDotRed
import com.example.util.PhoneUtils
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveCallScreen(
    callState: ActiveCallUiState,
    recordingState: ActiveRecordingState,
    onMinimize: () -> Unit,
) {
    BackHandler(onBack = onMinimize)
    var showDtmfPad by remember { mutableStateOf(false) }
    var showQuickSmsSheet by remember { mutableStateOf(false) }

    val isRinging = callState.phase == ActiveCallPhase.RINGING
    val isDialing = callState.phase == ActiveCallPhase.DIALING
    val isSpeaker = callState.audioRoute == CallAudioState.ROUTE_SPEAKER
    val isBluetooth = callState.audioRoute == CallAudioState.ROUTE_BLUETOOTH
    val hasBluetooth = (callState.supportedRoutes and CallAudioState.ROUTE_BLUETOOTH) != 0

    val ambientTint = when {
        recordingState.isRecording -> RecordDotRed
        isRinging -> CallAcceptEmerald
        else -> Color(0xFF3B82F6)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF080A0F))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Subtle ambient radial halo behind caller avatar
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ambientTint.copy(alpha = if (isRinging) 0.18f else 0.12f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width / 2f, size.height * 0.30f),
                    radius = size.minDimension * 0.72f,
                ),
                center = Offset(size.width / 2f, size.height * 0.30f),
                radius = size.minDimension * 0.72f,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Minimal top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onMinimize,
                    modifier = Modifier.testTag("active_call_minimize_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Minimize call screen",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(28.dp),
                    )
                }

                AnimatedVisibility(visible = recordingState.isRecording) {
                    val recSuffix = when {
                        recordingState.audioHealth == RecordingAudioHealth.RETRYING_SOURCE -> "Switching…"
                        recordingState.speakerFallbackActive -> "Speaker"
                        else -> "No beep"
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = RecordDotRed.copy(alpha = 0.18f),
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = RecordDotRed.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(50),
                        ),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            PulsingRecordDot(size = 7.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "REC ${PhoneUtils.formatDuration(recordingState.elapsedMs)} · $recSuffix",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFFC2CC),
                            )
                            Spacer(Modifier.width(7.dp))
                            LiveMiniLevelBars(amplitude = recordingState.amplitudeNormalized)
                        }
                    }
                }

                if (callState.isPreview && !recordingState.isRecording) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier.border(
                            width = 0.8.dp,
                            color = Color.White.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(50),
                        ),
                    ) {
                        Text(
                            text = "PREVIEW · TEST RING",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }
            }

            // Live A/B audio source switcher chip (only shown during real call recordings)
            AnimatedVisibility(visible = recordingState.isRecording && !callState.isPreview) {
                val sourceLabel = if (recordingState.usingShizuku) {
                    "SHIZUKU · VOICE_CALL"
                } else {
                    CallRecorderManager.shortSourceName(recordingState.audioSourceUsed)
                }
                val dspLabel = if (!recordingState.usingShizuku && recordingState.dspBypassApplied) " · AEC Off" else ""
                val gainLabel = if (!recordingState.usingShizuku && recordingState.gainBoostUsed > 1.05f) {
                    " · ${recordingState.gainBoostUsed.toInt()}x"
                } else {
                    ""
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .minimumInteractiveComponentSize()
                        .border(
                            width = 0.8.dp,
                            color = Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(50),
                        )
                        .clip(RoundedCornerShape(50))
                        .clickable { CallStateManager.cycleRecordingSource() }
                        .testTag("active_call_switch_source_chip"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "$sourceLabel$dspLabel$gainLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.84f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = "Switch recording audio source",
                            tint = Color(0xFF93C5FD),
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "Switch",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFF93C5FD),
                        )
                    }
                }
            }

            // Blank-audio rescue pill (only appears when Android silences every non-speaker source)
            AnimatedVisibility(
                visible = recordingState.isRecording &&
                    !callState.isPreview &&
                    recordingState.audioHealth == RecordingAudioHealth.SILENT_WARNING,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = CallMissedAmber.copy(alpha = 0.18f),
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .minimumInteractiveComponentSize()
                        .border(
                            width = 1.dp,
                            color = CallMissedAmber.copy(alpha = 0.50f),
                            shape = RoundedCornerShape(50),
                        )
                        .clip(RoundedCornerShape(50))
                        .clickable(enabled = !isSpeaker) {
                            CallStateManager.enableSpeakerForRecording()
                        }
                        .testTag("active_call_silent_rescue_pill"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = "No audio detected",
                            tint = CallMissedAmber,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isSpeaker) {
                                "No audio detected on speaker"
                            } else {
                                "No audio detected · Tap Speaker"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFFDE68A),
                        )
                    }
                }
            }

            // Call Waiting / Secondary Call Banner
            callState.waitingCall?.let { waiting ->
                Spacer(Modifier.height(10.dp))
                WaitingCallBanner(
                    waiting = waiting,
                    onAnswerWaiting = { CallStateManager.answerWaitingCall() },
                    onDeclineWaiting = { CallStateManager.declineWaitingCall() },
                    onSwap = { CallStateManager.swapCalls() },
                    onMerge = { CallStateManager.mergeCalls() },
                )
            }

            Spacer(Modifier.height(26.dp))

            // Caller avatar with subtle minimal breathing ring during ringing/dialing
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(164.dp),
            ) {
                if (isRinging || isDialing) {
                    BreathingHaloRing(
                        color = if (isRinging) CallAcceptEmerald else Color(0xFF60A5FA),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                ContactAvatar(
                    name = callState.contactName,
                    fallbackNumber = callState.phoneNumber,
                    size = 98.dp,
                    showAutoRecordDot = recordingState.isRecording || callState.isAutoRecordMatched,
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = callState.contactName.ifBlank { callState.phoneNumber.ifBlank { "Active Call" } },
                style = MaterialTheme.typography.displayMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.5).sp,
                ),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(6.dp))

            if (callState.phoneNumber.isNotBlank() && callState.contactName != callState.phoneNumber) {
                Text(
                    text = callState.phoneNumber,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.56f),
                    letterSpacing = 0.8.sp,
                )
                Spacer(Modifier.height(8.dp))
            }

            if (!callState.simLabel.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SimCard,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = callState.simLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.68f),
                    )
                }
            }

            CallPhaseTimer(
                phase = callState.phase,
                connectedAtElapsedMs = callState.connectedAtElapsedMs,
            )

            // Auto-answer countdown pill with instant Cancel action
            AnimatedVisibility(visible = isRinging && callState.autoAnswerRemainingSec != null) {
                val sec = callState.autoAnswerRemainingSec ?: 0
                Spacer(Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = CallAcceptEmerald.copy(alpha = 0.16f),
                    modifier = Modifier.border(
                        width = 1.dp,
                        color = CallAcceptEmerald.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(50),
                    ),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    ) {
                        Text(
                            text = "Auto-picking up in ${sec}s",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFBBF7D0),
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .clickable { CallStateManager.cancelAutoAnswer() }
                                .testTag("active_call_cancel_auto_answer_button"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Cancel auto answer",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Cancel", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            if (isRinging) {
                // Quick SMS Reject chip right above Pick up & Hang up dock
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .border(
                            width = 0.8.dp,
                            color = Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50),
                        )
                        .clip(RoundedCornerShape(50))
                        .clickable { showQuickSmsSheet = true }
                        .testTag("active_call_quick_sms_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Message,
                            contentDescription = "Reject with quick message",
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Reply with SMS",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.9f),
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))

                // Ultra-minimal modern Pick up & Hang up dock
                IncomingCallActionDock(
                    onHangUp = { CallStateManager.declineOrEndCall() },
                    onPickUp = { CallStateManager.answerCall() },
                )
            } else if (showDtmfPad) {
                InCallDtmfPad(
                    onDigitDown = { CallStateManager.playDtmf(it) },
                    onDigitUp = { CallStateManager.stopDtmf() },
                    onClose = { showDtmfPad = false },
                )
                Spacer(Modifier.height(20.dp))
                HangUpPillButton(onClick = { CallStateManager.declineOrEndCall() })
            } else {
                // Sleek translucent 2x3 control dock
                Surface(
                    shape = RoundedCornerShape(30.dp),
                    color = Color.White.copy(alpha = 0.06f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 0.8.dp,
                            color = Color.White.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(30.dp),
                        ),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 22.dp, horizontal = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            CallControlButton(
                                icon = if (callState.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                label = "Mute",
                                isActive = callState.isMuted,
                                onClick = { CallStateManager.toggleMute() },
                                modifier = Modifier.testTag("active_call_mute_button"),
                            )
                            CallControlButton(
                                icon = Icons.Filled.Dialpad,
                                label = "Keypad",
                                isActive = false,
                                onClick = { showDtmfPad = true },
                                modifier = Modifier.testTag("active_call_keypad_button"),
                            )
                            CallControlButton(
                                icon = Icons.Filled.VolumeUp,
                                label = "Speaker",
                                isActive = isSpeaker,
                                onClick = { CallStateManager.toggleSpeaker() },
                                modifier = Modifier.testTag("active_call_speaker_button"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            val isHeld = callState.phase == ActiveCallPhase.HOLDING
                            CallControlButton(
                                icon = if (isHeld) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                label = if (isHeld) "Resume" else "Hold",
                                isActive = isHeld,
                                onClick = { CallStateManager.toggleHold() },
                                modifier = Modifier.testTag("active_call_hold_button"),
                            )
                            CallControlButton(
                                icon = if (recordingState.isRecording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord,
                                label = if (recordingState.isRecording) "Stop Rec" else "Record",
                                isActive = recordingState.isRecording,
                                activeColor = RecordDotRed,
                                onClick = { CallStateManager.toggleCallRecording() },
                                modifier = Modifier.testTag("active_call_record_button"),
                            )
                            if (hasBluetooth) {
                                CallControlButton(
                                    icon = Icons.Filled.BluetoothAudio,
                                    label = "Bluetooth",
                                    isActive = isBluetooth,
                                    onClick = {
                                        val next = if (isBluetooth) {
                                            CallAudioState.ROUTE_EARPIECE
                                        } else {
                                            CallAudioState.ROUTE_BLUETOOTH
                                        }
                                        CallStateManager.selectAudioRoute(next)
                                    },
                                    modifier = Modifier.testTag("active_call_bluetooth_button"),
                                )
                            } else {
                                Spacer(Modifier.size(68.dp))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(26.dp))
                HangUpPillButton(onClick = { CallStateManager.declineOrEndCall() })
            }

            Spacer(Modifier.height(14.dp))
        }
    }

    if (showQuickSmsSheet && isRinging) {
        QuickSmsRejectSheet(
            onSelectReply = { text ->
                showQuickSmsSheet = false
                CallStateManager.rejectWithSms(text)
            },
            onDismiss = { showQuickSmsSheet = false },
        )
    }
}

@Composable
private fun WaitingCallBanner(
    waiting: SecondaryCallUiState,
    onAnswerWaiting: () -> Unit,
    onDeclineWaiting: () -> Unit,
    onSwap: () -> Unit,
    onMerge: () -> Unit,
) {
    val isWaitingRinging = waiting.phase == ActiveCallPhase.RINGING
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White.copy(alpha = 0.11f),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isWaitingRinging) CallAcceptEmerald.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(18.dp),
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = waiting.contactName.ifBlank { waiting.phoneNumber },
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                )
                Text(
                    text = if (isWaitingRinging) "Call waiting..." else "On hold",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isWaitingRinging) Color(0xFFBBF7D0) else Color.White.copy(alpha = 0.7f),
                )
            }
            if (isWaitingRinging) {
                IconButton(onClick = onDeclineWaiting, modifier = Modifier.testTag("waiting_call_decline")) {
                    Icon(Icons.Filled.CallEnd, contentDescription = "Decline waiting call", tint = CallEndCrimson)
                }
                IconButton(onClick = onAnswerWaiting, modifier = Modifier.testTag("waiting_call_answer")) {
                    Icon(Icons.Filled.Call, contentDescription = "Hold current and answer", tint = CallAcceptEmerald)
                }
            } else {
                IconButton(onClick = onSwap, modifier = Modifier.testTag("waiting_call_swap")) {
                    Icon(Icons.Filled.SwapCalls, contentDescription = "Swap calls", tint = Color.White)
                }
                IconButton(onClick = onMerge, modifier = Modifier.testTag("waiting_call_merge")) {
                    Icon(Icons.Filled.CallMerge, contentDescription = "Merge calls", tint = Color(0xFF93C5FD))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickSmsRejectSheet(
    onSelectReply: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var customReply by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF121620),
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Decline & reply with SMS",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
            QuickSmsReplies.presets.forEachIndexed { idx, reply ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectReply(reply) }
                        .testTag("quick_sms_preset_$idx"),
                ) {
                    Text(
                        text = reply,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }
            OutlinedTextField(
                value = customReply,
                onValueChange = { customReply = it },
                placeholder = { Text("Write a custom reply...", color = Color.White.copy(alpha = 0.5f)) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = CallAcceptEmerald,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { onSelectReply(customReply.trim()) },
                enabled = customReply.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CallAcceptEmerald),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("quick_sms_send_custom"),
            ) {
                Text("Decline & Send", color = Color.White)
            }
        }
    }
}

@Composable
private fun BreathingHaloRing(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "call_halo")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "call_halo_progress",
    )
    Canvas(modifier = modifier) {
        val baseRadius = size.minDimension * 0.28f
        val maxRadius = size.minDimension * 0.49f
        for (i in 0..2) {
            val p = (progress + i / 3f) % 1f
            val r = baseRadius + (maxRadius - baseRadius) * p
            val a = (1f - p) * 0.50f
            drawCircle(
                color = color.copy(alpha = a),
                radius = r,
                style = Stroke(width = (1.8f - p * 0.7f).dp.toPx()),
            )
        }
    }
}

@Composable
private fun IncomingCallActionDock(
    onHangUp: () -> Unit,
    onPickUp: () -> Unit,
) {
    val pulse = rememberInfiniteTransition(label = "pickup_pulse")
    val scale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pickup_pulse_scale",
    )
    val wobble by pulse.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(220, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pickup_wobble",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(44.dp),
            color = Color.White.copy(alpha = 0.06f),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 0.8.dp,
                    color = Color.White.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(44.dp),
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = CallEndCrimson,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onHangUp)
                            .testTag("active_call_decline_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.CallEnd,
                                contentDescription = "Hang up call",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Hang up",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = CallAcceptEmerald,
                        modifier = Modifier
                            .size(72.dp)
                            .scale(scale)
                            .clip(CircleShape)
                            .clickable(onClick = onPickUp)
                            .testTag("active_call_answer_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Call,
                                contentDescription = "Pick up call",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(30.dp)
                                    .rotate(wobble),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Pick up",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFFBBF7D0),
                    )
                }
            }
        }
    }
}

@Composable
private fun HangUpPillButton(onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = CallEndCrimson,
        modifier = Modifier
            .width(136.dp)
            .height(66.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("active_call_end_button"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.CallEnd,
                contentDescription = "Hang up call",
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "End",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
        }
    }
}

@Composable
private fun CallPhaseTimer(
    phase: ActiveCallPhase,
    connectedAtElapsedMs: Long,
) {
    var elapsedMs by remember(phase, connectedAtElapsedMs) { mutableLongStateOf(0L) }

    LaunchedEffect(phase, connectedAtElapsedMs) {
        if (phase == ActiveCallPhase.ACTIVE && connectedAtElapsedMs > 0L) {
            while (true) {
                elapsedMs = (SystemClock.elapsedRealtime() - connectedAtElapsedMs).coerceAtLeast(0L)
                delay(1000L)
            }
        }
    }

    val label = when (phase) {
        ActiveCallPhase.RINGING -> "Incoming call"
        ActiveCallPhase.DIALING -> "Calling..."
        ActiveCallPhase.HOLDING -> "On hold"
        ActiveCallPhase.DISCONNECTED -> "Call ended"
        ActiveCallPhase.ACTIVE -> PhoneUtils.formatDuration(elapsedMs)
        ActiveCallPhase.IDLE -> ""
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.08f),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.8.sp,
            ),
            color = Color.White.copy(alpha = 0.88f),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun CallControlButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    activeColor: Color = Color.White,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        Surface(
            shape = CircleShape,
            color = if (isActive) activeColor else Color.White.copy(alpha = 0.10f),
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isActive && activeColor == Color.White) Color(0xFF0F172A) else Color.White,
                    modifier = Modifier.size(25.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.78f),
        )
    }
}

@Composable
private fun InCallDtmfPad(
    onDigitDown: (Char) -> Unit,
    onDigitUp: () -> Unit,
    onClose: () -> Unit,
) {
    val rows = listOf(
        listOf('1', '2', '3'),
        listOf('4', '5', '6'),
        listOf('7', '8', '9'),
        listOf('*', '0', '#'),
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { digit ->
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .clickable {
                                onDigitDown(digit)
                                onDigitUp()
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = digit.toString(),
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = Color.White.copy(alpha = 0.12f),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onClose),
        ) {
            Text(
                text = "Hide keypad",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun LiveMiniLevelBars(amplitude: Float) {
    val level = amplitude.coerceIn(0.08f, 1f)
    val multipliers = listOf(0.55f, 1.0f, 0.72f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.height(12.dp),
    ) {
        multipliers.forEach { mult ->
            val h = (3f + 9f * (level * mult).coerceIn(0f, 1f)).dp
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(h)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFFFFC2CC)),
            )
        }
    }
}
