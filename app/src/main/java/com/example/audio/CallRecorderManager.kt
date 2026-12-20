package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.local.AudioQuality
import com.example.data.local.CallRecordingEntity
import com.example.data.local.RecordingSourceStrategy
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

enum class RecordingAudioHealth {
    INITIALIZING,
    AUDIBLE,
    RETRYING_SOURCE,
    SILENT_WARNING,
}

data class ActiveRecordingState(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val amplitudeNormalized: Float = 0f,
    val peakAmplitude: Int = 0,
    val targetName: String = "",
    val targetNumber: String = "",
    val callType: String = "VOICE_CLIP",
    val audioSourceUsed: String = "",
    val audioHealth: RecordingAudioHealth = RecordingAudioHealth.INITIALIZING,
    val speakerFallbackActive: Boolean = false,
    val errorMessage: String? = null,
)

data class RecordingDiagnosticResult(
    val sourceUsed: String,
    val peakAmplitude: Int,
    val wasSilent: Boolean,
)

/**
 * Silent, zero-announcement call & voice recorder.
 * Intentionally plays NO start/stop audio prompt, NO TTS voice, and NO beep during calls.
 *
 * Includes Android 12/13 silence detection: monitors both OS client-silenced flags and
 * live amplitude samples, automatically switching audio sources when Android returns zeros.
 */
class CallRecorderManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var sessionStartElapsedMs: Long = 0L
    private var attemptStartElapsedMs: Long = 0L
    private var tickerJob: Job? = null

    private var activeNumber: String = ""
    private var activeName: String = ""
    private var activeCallType: String = "VOICE_CLIP"
    private var activeAudioSourceName: String = ""
    private var activeQuality: AudioQuality = AudioQuality.HIGH
    private var activePreferCallAudio: Boolean = true
    private var candidateQueue: List<Pair<Int, String>> = emptyList()
    private var currentCandidateIndex: Int = 0
    private var peakAmplitudeSeen: Int = 0
    private var speakerFallbackActive: Boolean = false
    private var silenceCallbackFired: Boolean = false
    private var onAllSourcesSilentCallback: (() -> Unit)? = null
    private var lastDiagnostic: RecordingDiagnosticResult? = null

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

    fun consumeLastDiagnostic(): RecordingDiagnosticResult? {
        synchronized(lock) {
            val result = lastDiagnostic
            lastDiagnostic = null
            return result
        }
    }

    fun setSpeakerFallbackActive(active: Boolean) {
        synchronized(lock) {
            speakerFallbackActive = active
            if (_state.value.isRecording) {
                _state.value = _state.value.copy(speakerFallbackActive = active)
            }
        }
    }

    fun startRecording(
        phoneNumber: String,
        contactName: String,
        callType: String,
        quality: AudioQuality = AudioQuality.HIGH,
        preferCallAudio: Boolean = true,
        sourceStrategy: RecordingSourceStrategy = RecordingSourceStrategy.AUTO,
        onAllSourcesSilent: (() -> Unit)? = null,
    ): Boolean {
        synchronized(lock) {
            if (_state.value.isRecording) return true
            if (!hasRecordPermission()) {
                _state.value = ActiveRecordingState(
                    errorMessage = "Microphone permission is required to record silently.",
                )
                return false
            }

            activeNumber = phoneNumber
            activeName = contactName.ifBlank { phoneNumber.ifBlank { "Unknown" } }
            activeCallType = callType
            activeQuality = quality
            activePreferCallAudio = preferCallAudio
            onAllSourcesSilentCallback = onAllSourcesSilent
            silenceCallbackFired = false
            peakAmplitudeSeen = 0
            sessionStartElapsedMs = SystemClock.elapsedRealtime()
            candidateQueue = buildCandidateSources(preferCallAudio, sourceStrategy)
            currentCandidateIndex = 0

            val started = startWithCandidateLocked(fromIndex = 0, isRetry = false)
            if (!started) {
                _state.value = ActiveRecordingState(
                    errorMessage = "Audio recorder could not start on this device configuration.",
                )
            }
            return started
        }
    }

    /**
     * Restarts active call capture from the best mic/call source after speakerphone is turned on,
     * keeping the user's call uninterrupted and silently re-checking audio health.
     */
    fun restartForSpeakerFallback() {
        synchronized(lock) {
            if (!_state.value.isRecording) return
            tickerJob?.cancel()
            tickerJob = null
            releaseActiveRecorderLocked(deleteFile = true)

            speakerFallbackActive = true
            silenceCallbackFired = true // Don't loop speaker fallback twice
            peakAmplitudeSeen = 0
            // When speakerphone is on, MIC / VOICE_RECOGNITION reliably pick up both voices.
            candidateQueue = listOf(
                MediaRecorder.AudioSource.MIC to "MIC",
                MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION",
                MediaRecorder.AudioSource.CAMCORDER to "CAMCORDER",
                MediaRecorder.AudioSource.VOICE_COMMUNICATION to "VOICE_COMMUNICATION",
            )
            currentCandidateIndex = 0
            startWithCandidateLocked(fromIndex = 0, isRetry = true)
        }
    }

    private fun buildCandidateSources(
        preferCallAudio: Boolean,
        strategy: RecordingSourceStrategy,
    ): List<Pair<Int, String>> {
        if (!preferCallAudio) {
            return listOf(
                MediaRecorder.AudioSource.MIC to "MIC",
                MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION",
            )
        }

        val helperEnabled = CallAudioHelperService.isEnabled(context)
        val fullFallback = buildList {
            if (helperEnabled) {
                add(MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION")
                add(MediaRecorder.AudioSource.MIC to "MIC")
                add(MediaRecorder.AudioSource.VOICE_COMMUNICATION to "VOICE_COMMUNICATION")
            } else {
                add(MediaRecorder.AudioSource.VOICE_COMMUNICATION to "VOICE_COMMUNICATION")
                add(MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION")
                add(MediaRecorder.AudioSource.MIC to "MIC")
            }
            add(MediaRecorder.AudioSource.CAMCORDER to "CAMCORDER")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                add(MediaRecorder.AudioSource.UNPROCESSED to "UNPROCESSED")
            }
            add(MediaRecorder.AudioSource.DEFAULT to "DEFAULT")
        }.distinctBy { it.first }

        return when (strategy) {
            RecordingSourceStrategy.AUTO -> fullFallback
            RecordingSourceStrategy.VOICE_RECOGNITION -> listOf(
                MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION",
            ) + fullFallback.filterNot { it.first == MediaRecorder.AudioSource.VOICE_RECOGNITION }
            RecordingSourceStrategy.MIC -> listOf(
                MediaRecorder.AudioSource.MIC to "MIC",
            ) + fullFallback.filterNot { it.first == MediaRecorder.AudioSource.MIC }
            RecordingSourceStrategy.VOICE_COMMUNICATION -> listOf(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION to "VOICE_COMMUNICATION",
            ) + fullFallback.filterNot { it.first == MediaRecorder.AudioSource.VOICE_COMMUNICATION }
        }
    }

    private fun startWithCandidateLocked(fromIndex: Int, isRetry: Boolean): Boolean {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeNumber = PhoneUtils.normalizeNumber(activeNumber).ifEmpty { "clip" }.take(12)

        for (index in fromIndex until candidateQueue.size) {
            val (sourceId, sourceName) = candidateQueue[index]
            val file = File(recordingsDir(), "rec_${safeNumber}_$timestamp.m4a")
            val recorder = createRecorder()
            try {
                recorder.apply {
                    setAudioSource(sourceId)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioEncodingBitRate(activeQuality.bitRate)
                    setAudioSamplingRate(activeQuality.sampleRate)
                    setOutputFile(file.absolutePath)
                    prepare()
                    start()
                }
                mediaRecorder = recorder
                outputFile = file
                attemptStartElapsedMs = SystemClock.elapsedRealtime()
                currentCandidateIndex = index
                activeAudioSourceName = sourceName

                _state.value = ActiveRecordingState(
                    isRecording = true,
                    elapsedMs = (SystemClock.elapsedRealtime() - sessionStartElapsedMs).coerceAtLeast(0L),
                    amplitudeNormalized = 0.05f,
                    peakAmplitude = peakAmplitudeSeen,
                    targetName = activeName,
                    targetNumber = activeNumber,
                    callType = activeCallType,
                    audioSourceUsed = sourceName,
                    audioHealth = if (isRetry) {
                        RecordingAudioHealth.RETRYING_SOURCE
                    } else {
                        RecordingAudioHealth.INITIALIZING
                    },
                    speakerFallbackActive = speakerFallbackActive,
                    errorMessage = null,
                )
                startTicker()
                Log.i("CallRecorderManager", "Started recording silently with $sourceName (attempt ${index + 1}/${candidateQueue.size})")
                return true
            } catch (e: Exception) {
                Log.w("CallRecorderManager", "Failed with audio source $sourceName: ${e.message}")
                runCatching { recorder.reset() }
                runCatching { recorder.release() }
                if (file.exists()) file.delete()
            }
        }
        return false
    }

    private fun releaseActiveRecorderLocked(deleteFile: Boolean) {
        val recorder = mediaRecorder
        val file = outputFile
        mediaRecorder = null
        outputFile = null
        if (recorder != null) {
            runCatching { recorder.stop() }
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
        }
        if (deleteFile && file != null && file.exists()) {
            runCatching { file.delete() }
        }
    }

    fun stopRecording(): CallRecordingEntity? {
        synchronized(lock) {
            tickerJob?.cancel()
            tickerJob = null

            val recorder = mediaRecorder ?: run {
                _state.value = ActiveRecordingState()
                speakerFallbackActive = false
                return null
            }
            val file = outputFile
            val elapsedMs = (SystemClock.elapsedRealtime() - attemptStartElapsedMs).coerceAtLeast(0L)
            val number = activeNumber
            val name = activeName
            val callType = activeCallType
            val sourceUsed = activeAudioSourceName
            val peak = peakAmplitudeSeen
            val wasSilent = activePreferCallAudio && peak <= SILENCE_AMPLITUDE_THRESHOLD

            mediaRecorder = null
            outputFile = null
            onAllSourcesSilentCallback = null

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

            if (activePreferCallAudio) {
                lastDiagnostic = RecordingDiagnosticResult(
                    sourceUsed = sourceUsed,
                    peakAmplitude = peak,
                    wasSilent = wasSilent,
                )
            }

            speakerFallbackActive = false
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
    }

    fun clearError() {
        if (_state.value.errorMessage != null) {
            _state.value = _state.value.copy(errorMessage = null)
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            var attemptMaxAmp = 0
            var silencedStreakTicks = 0
            var audibleConfirmed = false

            while (true) {
                val isRecording = synchronized(lock) { _state.value.isRecording && mediaRecorder != null }
                if (!isRecording) break

                val (rawAmp, attemptElapsed, totalElapsed, clientSilenced) = synchronized(lock) {
                    val raw = runCatching { mediaRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    val aElapsed = (SystemClock.elapsedRealtime() - attemptStartElapsedMs).coerceAtLeast(0L)
                    val tElapsed = (SystemClock.elapsedRealtime() - sessionStartElapsedMs).coerceAtLeast(0L)
                    val silenced = isOurRecordingClientSilenced()
                    Quadruple(raw, aElapsed, tElapsed, silenced)
                }

                if (rawAmp > attemptMaxAmp) {
                    attemptMaxAmp = rawAmp
                }
                if (rawAmp > peakAmplitudeSeen) {
                    peakAmplitudeSeen = rawAmp
                }

                if (rawAmp > SILENCE_AMPLITUDE_THRESHOLD) {
                    audibleConfirmed = true
                    silencedStreakTicks = 0
                } else if (clientSilenced) {
                    silencedStreakTicks++
                }

                val health = when {
                    audibleConfirmed -> RecordingAudioHealth.AUDIBLE
                    !activePreferCallAudio -> RecordingAudioHealth.AUDIBLE
                    attemptElapsed >= SILENCE_CHECK_WINDOW_MS && !audibleConfirmed -> {
                        val hasNext = synchronized(lock) { currentCandidateIndex + 1 < candidateQueue.size }
                        if (hasNext) RecordingAudioHealth.RETRYING_SOURCE else RecordingAudioHealth.SILENT_WARNING
                    }
                    else -> _state.value.audioHealth
                }

                // Trigger automatic silent fallback if Android silenced this source or delivered pure zeros.
                val shouldRetrySource = activePreferCallAudio &&
                    !audibleConfirmed &&
                    (
                        (silencedStreakTicks >= 3 && attemptElapsed >= 600L) ||
                            attemptElapsed >= SILENCE_CHECK_WINDOW_MS
                        )

                if (shouldRetrySource) {
                    var restarted = false
                    var triggerSpeakerCallback: (() -> Unit)? = null

                    synchronized(lock) {
                        val nextIdx = currentCandidateIndex + 1
                        if (nextIdx < candidateQueue.size) {
                            Log.w(
                                "CallRecorderManager",
                                "Source $activeAudioSourceName appears silent (peak=$attemptMaxAmp, silenced=$clientSilenced); switching to ${candidateQueue[nextIdx].second}",
                            )
                            releaseActiveRecorderLocked(deleteFile = true)
                            restarted = startWithCandidateLocked(fromIndex = nextIdx, isRetry = true)
                        } else {
                            // Exhausted all sources for this route; alert UI / auto-speaker fallback.
                            _state.value = _state.value.copy(
                                elapsedMs = totalElapsed,
                                amplitudeNormalized = (rawAmp / 24000f).coerceIn(0.03f, 1f),
                                peakAmplitude = peakAmplitudeSeen,
                                audioHealth = RecordingAudioHealth.SILENT_WARNING,
                            )
                            if (!silenceCallbackFired) {
                                silenceCallbackFired = true
                                triggerSpeakerCallback = onAllSourcesSilentCallback
                            }
                        }
                    }

                    if (restarted) {
                        // New ticker coroutine was started by startWithCandidateLocked.
                        return@launch
                    }
                    triggerSpeakerCallback?.let { cb ->
                        scope.launch { cb() }
                    }
                    delay(TICK_INTERVAL_MS)
                    continue
                }

                synchronized(lock) {
                    if (_state.value.isRecording) {
                        _state.value = _state.value.copy(
                            elapsedMs = totalElapsed,
                            amplitudeNormalized = (rawAmp / 24000f).coerceIn(0.05f, 1f),
                            peakAmplitude = peakAmplitudeSeen,
                            audioHealth = health,
                        )
                    }
                }
                delay(TICK_INTERVAL_MS)
            }
        }
    }

    private fun isOurRecordingClientSilenced(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val configs = audioManager?.activeRecordingConfigurations.orEmpty()
            if (configs.isEmpty()) return@runCatching false
            // If every active config is silenced on this device, our capture is muted by OS policy.
            configs.all { it.isClientSilenced }
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun createRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            MediaRecorder()
        }
    }

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    companion object {
        private const val TICK_INTERVAL_MS = 120L
        private const val SILENCE_CHECK_WINDOW_MS = 1900L
        const val SILENCE_AMPLITUDE_THRESHOLD = 45
    }
}
