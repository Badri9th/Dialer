package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.local.AudioQuality
import com.example.data.local.CallRecordingEntity
import com.example.util.PhoneUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ActiveRecordingState(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val amplitudeNormalized: Float = 0f,
    val targetName: String = "",
    val targetNumber: String = "",
    val callType: String = "VOICE_CLIP",
    val audioSourceUsed: String = "",
    val errorMessage: String? = null,
)

/**
 * Silent, zero-announcement call & voice recorder.
 * Intentionally plays NO start/stop audio prompt, NO TTS voice, and NO beep during calls.
 */
class CallRecorderManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startElapsedMs: Long = 0L
    private var tickerJob: Job? = null

    private var activeNumber: String = ""
    private var activeName: String = ""
    private var activeCallType: String = "VOICE_CLIP"
    private var activeAudioSourceName: String = ""

    private val _state = MutableStateFlow(ActiveRecordingState())
    val state: StateFlow<ActiveRecordingState> = _state.asStateFlow()

    private fun recordingsDir(): File {
        val dir = File(context.filesDir, "call_recordings")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
    }

    @Synchronized
    fun startRecording(
        phoneNumber: String,
        contactName: String,
        callType: String,
        quality: AudioQuality = AudioQuality.HIGH,
        preferCallAudio: Boolean = true,
    ): Boolean {
        if (_state.value.isRecording) return true
        if (!hasRecordPermission()) {
            _state.value = ActiveRecordingState(
                errorMessage = "Microphone permission is required to record silently.",
            )
            return false
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeNumber = PhoneUtils.normalizeNumber(phoneNumber).ifEmpty { "clip" }.take(12)
        val file = File(recordingsDir(), "rec_${safeNumber}_$timestamp.m4a")

        // Try best legal/available audio source order without any sound announcement.
        val candidateSources = if (preferCallAudio) {
            listOf(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION to "VOICE_COMMUNICATION",
                MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION",
                MediaRecorder.AudioSource.MIC to "MIC",
            )
        } else {
            listOf(
                MediaRecorder.AudioSource.MIC to "MIC",
                MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION",
            )
        }

        for ((sourceId, sourceName) in candidateSources) {
            val recorder = createRecorder()
            try {
                recorder.apply {
                    setAudioSource(sourceId)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioEncodingBitRate(quality.bitRate)
                    setAudioSamplingRate(quality.sampleRate)
                    setOutputFile(file.absolutePath)
                    prepare()
                    start()
                }
                mediaRecorder = recorder
                outputFile = file
                startElapsedMs = SystemClock.elapsedRealtime()
                activeNumber = phoneNumber
                activeName = contactName.ifBlank { phoneNumber.ifBlank { "Unknown" } }
                activeCallType = callType
                activeAudioSourceName = sourceName

                _state.value = ActiveRecordingState(
                    isRecording = true,
                    elapsedMs = 0L,
                    amplitudeNormalized = 0.05f,
                    targetName = activeName,
                    targetNumber = activeNumber,
                    callType = callType,
                    audioSourceUsed = sourceName,
                    errorMessage = null,
                )
                startTicker()
                return true
            } catch (e: Exception) {
                Log.w("CallRecorderManager", "Failed with audio source $sourceName: ${e.message}")
                runCatching { recorder.reset() }
                runCatching { recorder.release() }
                if (file.exists()) file.delete()
            }
        }

        _state.value = ActiveRecordingState(
            errorMessage = "Audio recorder could not start on this device configuration.",
        )
        return false
    }

    @Synchronized
    fun stopRecording(): CallRecordingEntity? {
        tickerJob?.cancel()
        tickerJob = null

        val recorder = mediaRecorder ?: run {
            _state.value = ActiveRecordingState()
            return null
        }
        val file = outputFile
        val elapsedMs = (SystemClock.elapsedRealtime() - startElapsedMs).coerceAtLeast(0L)
        val number = activeNumber
        val name = activeName
        val callType = activeCallType
        val sourceUsed = activeAudioSourceName

        mediaRecorder = null
        outputFile = null

        var stoppedCleanly = false
        try {
            recorder.stop()
            stoppedCleanly = true
        } catch (e: Exception) {
            Log.w("CallRecorderManager", "MediaRecorder stop warning: ${e.message}")
        } finally {
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
        }

        _state.value = ActiveRecordingState()

        if (!stoppedCleanly || file == null || !file.exists() || file.length() == 0L) {
            file?.takeIf { it.exists() }?.delete()
            return null
        }

        return CallRecordingEntity(
            phoneNumber = number.ifBlank { "Voice Clip" },
            normalizedNumber = PhoneUtils.normalizeNumber(number).ifEmpty { "voice_clip" },
            contactName = name.ifBlank { "Voice Clip" },
            filePath = file.absolutePath,
            durationMs = elapsedMs.coerceAtLeast(500L),
            fileSizeBytes = file.length(),
            createdAt = System.currentTimeMillis(),
            callType = callType,
            audioSourceUsed = sourceUsed,
            isFavorite = false,
        )
    }

    fun clearError() {
        if (_state.value.errorMessage != null) {
            _state.value = _state.value.copy(errorMessage = null)
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (_state.value.isRecording) {
                val elapsed = (SystemClock.elapsedRealtime() - startElapsedMs).coerceAtLeast(0L)
                val amp = runCatching {
                    val raw = mediaRecorder?.maxAmplitude ?: 0
                    (raw / 24000f).coerceIn(0.05f, 1f)
                }.getOrDefault(0.05f)
                _state.value = _state.value.copy(
                    elapsedMs = elapsed,
                    amplitudeNormalized = amp,
                )
                delay(120L)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun createRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            MediaRecorder()
        }
    }
}
