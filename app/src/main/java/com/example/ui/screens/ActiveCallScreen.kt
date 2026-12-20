package com.example.ui.screens

import android.os.SystemClock
import android.telecom.CallAudioState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.ActiveRecordingState
import com.example.telecom.ActiveCallPhase
import com.example.telecom.ActiveCallUiState
import com.example.telecom.CallStateManager
import com.example.ui.components.ContactAvatar
import com.example.ui.components.PulsingRecordDot
import com.example.ui.theme.ActiveCallSurface
import com.example.ui.theme.CallAcceptEmerald
import com.example.ui.theme.CallEndCrimson
import com.example.ui.theme.RecordDotRed
import com.example.util.PhoneUtils
import kotlinx.coroutines.delay

@Composable
fun ActiveCallScreen(
    callState: ActiveCallUiState,
    recordingState: ActiveRecordingState,
    onMinimize: () -> Unit,
) {
    BackHandler(onBack = onMinimize)
    var showDtmfPad by remember { mutableStateOf(false) }

    val isSpeaker = callState.audioRoute == CallAudioState.ROUTE_SPEAKER
    val isBluetooth = callState.audioRoute == CallAudioState.ROUTE_BLUETOOTH
    val hasBluetooth = (callState.supportedRoutes and CallAudioState.ROUTE_BLUETOOTH) != 0

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0E172A),
                        ActiveCallSurface,
                        Color(0xFF070A0F),
                    ),
                ),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar: minimize & silent recording pill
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
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(30.dp),
                    )
                }

                AnimatedVisibility(visible = recordingState.isRecording) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = RecordDotRed.copy(alpha = 0.2f),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            PulsingRecordDot(size = 8.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "REC ${PhoneUtils.formatDuration(recordingState.elapsedMs)} · Silent",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFFFB4C0),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.size(48.dp))
            }

            Spacer(Modifier.height(28.dp))

            ContactAvatar(
                name = callState.contactName,
                fallbackNumber = callState.phoneNumber,
                size = 96.dp,
                showAutoRecordDot = recordingState.isRecording || callState.isAutoRecordMatched,
            )

            Spacer(Modifier.height(18.dp))

            Text(
                text = callState.contactName.ifBlank { callState.phoneNumber.ifBlank { "Active Call" } },
                style = MaterialTheme.typography.displayMedium.copy(color = Color.White),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(6.dp))

            if (callState.phoneNumber.isNotBlank() && callState.contactName != callState.phoneNumber) {
                Text(
                    text = callState.phoneNumber,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.65f),
                )
                Spacer(Modifier.height(8.dp))
            }

            CallPhaseTimer(
                phase = callState.phase,
                connectedAtElapsedMs = callState.connectedAtElapsedMs,
            )

            Spacer(Modifier.weight(1f))

            if (showDtmfPad) {
                InCallDtmfPad(
                    onDigitDown = { CallStateManager.playDtmf(it) },
                    onDigitUp = { CallStateManager.stopDtmf() },
                    onClose = { showDtmfPad = false },
                )
                Spacer(Modifier.height(20.dp))
            } else if (callState.phase != ActiveCallPhase.RINGING) {
                // Crisp 2x3 action control grid
                Column(
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxWidth(),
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
                            isActive = showDtmfPad,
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
                            Spacer(Modifier.size(72.dp))
                        }
                    }
                }
                Spacer(Modifier.height(34.dp))
            }

            // Primary call termination / answer controls
            if (callState.phase == ActiveCallPhase.RINGING) {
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
                                .clickable { CallStateManager.declineOrEndCall() }
                                .testTag("active_call_decline_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.CallEnd, contentDescription = "Decline call", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Decline", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            shape = CircleShape,
                            color = CallAcceptEmerald,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .clickable { CallStateManager.answerCall() }
                                .testTag("active_call_answer_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Call, contentDescription = "Answer call", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Answer", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
                    }
                }
            } else {
                Surface(
                    shape = CircleShape,
                    color = CallEndCrimson,
                    modifier = Modifier
                        .width(124.dp)
                        .height(68.dp)
                        .clip(CircleShape)
                        .clickable { CallStateManager.declineOrEndCall() }
                        .testTag("active_call_end_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.CallEnd,
                            contentDescription = "End call",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Isolated composable so the 1-second timer tick only recomposes this tiny text node.
 */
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
        ActiveCallPhase.RINGING -> "Incoming call..."
        ActiveCallPhase.DIALING -> "Calling..."
        ActiveCallPhase.HOLDING -> "On hold"
        ActiveCallPhase.DISCONNECTED -> "Call ended"
        ActiveCallPhase.ACTIVE -> PhoneUtils.formatDuration(elapsedMs)
        ActiveCallPhase.IDLE -> ""
    }

    Text(
        text = label,
        style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.8.sp,
        ),
        color = Color.White.copy(alpha = 0.78f),
    )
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
            color = if (isActive) activeColor else Color.White.copy(alpha = 0.12f),
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isActive && activeColor == Color.White) Color(0xFF0F172A) else Color.White,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.82f),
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
                        color = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier
                            .size(64.dp)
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
            color = Color.White.copy(alpha = 0.14f),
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
