package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.audio.ActiveRecordingState
import com.example.ui.components.PulsingRecordDot
import com.example.ui.theme.RecordDotRed
import com.example.util.PhoneUtils
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceClipRecorderSheet(
    recordingState: ActiveRecordingState,
    hasMicPermission: Boolean,
    onRequestPermission: () -> Unit,
    onStartRecording: (contactName: String, phoneNumber: String) -> Unit,
    onStopAndSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var contactName by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    val smoothAmp by animateFloatAsState(
        targetValue = recordingState.amplitudeNormalized,
        label = "amp_smooth",
    )

    ModalBottomSheet(
        onDismissRequest = {
            if (recordingState.isRecording) onStopAndSave()
            onDismiss()
        },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (recordingState.isRecording) {
                    PulsingRecordDot(size = 10.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = if (recordingState.isRecording) "Recording Silently..." else "Quick Recorder & Test Clip",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Zero announcement audio · Saved locally for instant playback",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(18.dp))

            if (!recordingState.isRecording) {
                OutlinedTextField(
                    value = contactName,
                    onValueChange = { contactName = it },
                    label = { Text("Label or Contact Name") },
                    placeholder = { Text("e.g. Alex Carter") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clip_contact_name_input"),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = phoneNumber,
                    onValueChange = { phoneNumber = it },
                    label = { Text("Phone Number (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clip_phone_number_input"),
                )
                Spacer(Modifier.height(20.dp))
            } else {
                // Live reactive amplitude meter
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = PhoneUtils.formatDuration(recordingState.elapsedMs),
                            style = MaterialTheme.typography.displayMedium,
                            color = RecordDotRed,
                        )
                        Spacer(Modifier.height(12.dp))
                        val barColor = RecordDotRed
                        val phase = (recordingState.elapsedMs / 90f)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            val count = 24
                            val gap = 6.dp.toPx()
                            val w = (size.width - gap * (count - 1)) / count
                            for (i in 0 until count) {
                                val wave = (0.35f + 0.65f * kotlin.math.abs(sin((phase + i * 0.45f).toDouble())).toFloat())
                                val h = (size.height * wave * (0.28f + smoothAmp * 0.9f)).coerceIn(8f, size.height)
                                drawRoundRect(
                                    color = barColor.copy(alpha = 0.45f + 0.55f * (h / size.height)),
                                    topLeft = Offset(i * (w + gap), (size.height - h) / 2f),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(w / 2f, w / 2f),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Source: ${recordingState.audioSourceUsed.ifBlank { "MIC" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            if (!hasMicPermission && !recordingState.isRecording) {
                Button(
                    onClick = onRequestPermission,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("clip_grant_mic_button"),
                ) {
                    Text("Allow Microphone Permission")
                }
            } else if (recordingState.isRecording) {
                Button(
                    onClick = {
                        onStopAndSave()
                        onDismiss()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = RecordDotRed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("clip_stop_save_button"),
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Stop & Save Clip", color = Color.White)
                }
            } else {
                Button(
                    onClick = {
                        onStartRecording(
                            contactName.trim().ifBlank { "Voice Clip" },
                            phoneNumber.trim(),
                        )
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = RecordDotRed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("clip_start_record_button"),
                ) {
                    Icon(Icons.Filled.FiberManualRecord, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Start Silent Recording", color = Color.White)
                }
            }
        }
    }
}
