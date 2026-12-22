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
import com.example.shizuku.ShizukuManager
import com.example.shizuku.ShizukuStartResult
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
    val dspBypassApplied: Boolean = false,
    val gainBoostUsed: Float = 1.0f,
    val usingRawEngine: Boolean = false,
    val usingShizuku: Boolean = false,
    val errorMessage: String? = null,
)

data class RecordingDiagnosticResult(
    val sourceUsed: String,
    val peakAmplitude: Int,
    val wasSilent: Boolean,
    val dspBypassApplied: Boolean,
    val gainUsed: Float,
)

/**
 * Silent, zero-announcement call & voice recorder.
 * Intentionally plays NO start/stop audio prompt, NO TTS voice, and NO beep during calls.
 *
 * Uses RawCallAudioEngine (AudioRecord + AEC/NS/AGC bypass + PCM gain boost) for real calls
 * with graceful MediaRecorder fallback, plus live source cycling for A/B testing during calls.
 */
class CallRecorderManager(
    private val context: Context,
    private val shizukuManager: ShizukuManager? = null,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    private var rawEngine: RawCallAudioEngine? = null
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
    private var activeBypassEffects: Boolean = true
    private var activeGainBoost: Float = 1.0f
    private var activeDspBypassApplied: Boolean = false
    private var activeUsingRawEngine: Boolean = false
    private var activeUsingShizuku: Boolean = false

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
        bypassAudioEffects: Boolean = true,
        gainBoost: Float = 2.0f,
        useShizuku: Boolean = true,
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
            activeBypassEffects = preferCallAudio && bypassAudioEffects
            activeGainBoost = if (preferCallAudio) gainBoost.coerceIn(1.0f, 4.0f) else 1.0f
            activeUsingShizuku = false
            onAllSourcesSilentCallback = onAllSourcesSilent
            silenceCallbackFired = false
            peakAmplitudeSeen = 0
            sessionStartElapsedMs = SystemClock.elapsedRealtime()
            candidateQueue = buildCandidateSources(preferCallAudio, sourceStrategy)
            currentCandidateIndex = 0

            // 0. If enabled & ready on a real call, try Shizuku privileged VOICE_CALL first
            //    so both sides record cleanly even over earbuds/Bluetooth.
            if (preferCallAudio && useShizuku && shizukuManager?.isReady() == true) {
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
                val safeNumber = PhoneUtils.normalizeNumber(activeNumber).ifEmpty { "clip" }.take(12)
                val shizukuFile = File(recordingsDir(), "rec_${safeNumber}_shizuku_$timestamp.m4a")
                when (val res = shizukuManager.startVoiceCallRecordingSync(
                    outputFile = shizukuFile,
                    sampleRate = activeQuality.sampleRate,
                    bitRate = activeQuality.bitRate,
                )) {
                    is ShizukuStartResult.Started -> {
                        rawEngine = null
                        mediaRecorder = null
                        outputFile = shizukuFile
                        attemptStartElapsedMs = SystemClock.elapsedRealtime()
                        currentCandidateIndex = -1
                        activeAudioSourceName = res.sourceLabel
                        activeDspBypassApplied = false
                        activeUsingRawEngine = false
                        activeUsingShizuku = true
                        publishRecordingStartedLocked(res.sourceLabel, isRetry = false)
                        return true
                    }
                    is ShizukuStartResult.Blocked -> {
                        Log.w("CallRecorderManager", "Shizuku VOICE_CALL blocked by OS: ${res.reason}; falling back to RawCallAudioEngine")
                        if (shizukuFile.exists()) runCatching { shizukuFile.delete() }
                    }
                    is ShizukuStartResult.Failed -> {
                        Log.w("CallRecorderManager", "Shizuku VOICE_CALL failed: ${res.reason}; falling back to RawCallAudioEngine")
                        if (shizukuFile.exists()) runCatching { shizukuFile.delete() }
                    }
                }
            }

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
     * Live A/B test helper: cleanly saves the current call recording segment (tagged with its exact
     * source name), advances to the next compatible audio source, and immediately starts a fresh
     * silent segment on the same call without dropping or beeping.
     */
    fun cycleToNextSource(): CallRecordingEntity? {
        synchronized(lock) {
            if (!_state.value.isRecording || !activePreferCallAudio || candidateQueue.isEmpty()) {
                return null
            }
            tickerJob?.cancel()
            tickerJob = null

            val savedEntity = finishActiveSegmentLocked()
            val nextIdx = if (currentCandidateIndex < 0) 0 else (currentCandidateIndex + 1) % candidateQueue.size
            peakAmplitudeSeen = 0
            silenceCallbackFired = false
            startWithCandidateLocked(fromIndex = nextIdx, isRetry = true)
            return savedEntity
        }
    }

    /**
     * Restarts active call capture from mic-friendly sources after speakerphone is turned on,
     * keeping the user's call uninterrupted and silently re-checking audio health.
     */
    fun restartForSpeakerFallback() {
        synchronized(lock) {
            if (!_state.value.isRecording) return
            tickerJob?.cancel()
            tickerJob = null
            releaseActiveCaptureLocked(deleteFile = true)

            speakerFallbackActive = true
            silenceCallbackFired = true
            peakAmplitudeSeen = 0
            candidateQueue = buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    add(MediaRecorder.AudioSource.UNPROCESSED to "UNPROCESSED")
                }
                add(MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION")
                add(MediaRecorder.AudioSource.CAMCORDER to "CAMCORDER")
                add(MediaRecorder.AudioSource.MIC to "MIC")
                add(MediaRecorder.AudioSource.VOICE_COMMUNICATION to "VOICE_COMMUNICATION")
            }.distinctBy { it.first }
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

        val fullFallback = buildList {
            // ColorOS / OxygenOS / Realme UI: prioritize raw / recognition paths first so OEM
            // VOICE_COMMUNICATION echo cancellers don't strip remote speakerphone audio.
            add(MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                add(MediaRecorder.AudioSource.UNPROCESSED to "UNPROCESSED")
            }
            add(MediaRecorder.AudioSource.CAMCORDER to "CAMCORDER")
            add(MediaRecorder.AudioSource.MIC to "MIC")
            add(MediaRecorder.AudioSource.VOICE_COMMUNICATION to "VOICE_COMMUNICATION")
        }.distinctBy { it.first }

        return when (strategy) {
            RecordingSourceStrategy.AUTO -> fullFallback
            RecordingSourceStrategy.UNPROCESSED -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    listOf(MediaRecorder.AudioSource.UNPROCESSED to "UNPROCESSED") +
                        fullFallback.filterNot { it.first == MediaRecorder.AudioSource.UNPROCESSED }
                } else {
                    fullFallback
                }
            }
            RecordingSourceStrategy.VOICE_RECOGNITION -> listOf(
                MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION",
            ) + fullFallback.filterNot { it.first == MediaRecorder.AudioSource.VOICE_RECOGNITION }
            RecordingSourceStrategy.CAMCORDER -> listOf(
                MediaRecorder.AudioSource.CAMCORDER to "CAMCORDER",
            ) + fullFallback.filterNot { it.first == MediaRecorder.AudioSource.CAMCORDER }
            RecordingSourceStrategy.MIC -> listOf(
                MediaRecorder.AudioSource.MIC to "MIC",
            ) + fullFallback.filterNot { it.first == MediaRecorder.AudioSource.MIC }
            RecordingSourceStrategy.VOICE_COMMUNICATION -> listOf(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION to "VOICE_COMMUNICATION",
            ) + fullFallback.filterNot { it.first == MediaRecorder.AudioSource.VOICE_COMMUNICATION }
        }
    }

    private fun startWithCandidateLocked(fromIndex: Int, isRetry: Boolean): Boolean {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val safeNumber = PhoneUtils.normalizeNumber(activeNumber).ifEmpty { "clip" }.take(12)

        for (index in fromIndex until candidateQueue.size) {
            val (sourceId, sourceName) = candidateQueue[index]
            val shortTag = shortSourceName(sourceName).lowercase(Locale.US)
            val file = File(recordingsDir(), "rec_${safeNumber}_${shortTag}_$timestamp.m4a")

            // 1. For real calls, prefer RawCallAudioEngine (AEC/NS/AGC bypass + PCM gain boost)
            if (activePreferCallAudio) {
                val engine = RawCallAudioEngine()
                val rawOk = engine.start(
                    audioSource = sourceId,
                    requestedSampleRate = activeQuality.sampleRate,
                    bitRate = activeQuality.bitRate,
                    output = file,
                    bypassAudioEffects = activeBypassEffects,
                    gainBoost = activeGainBoost,
                )
                if (rawOk) {
                    rawEngine = engine
                    mediaRecorder = null
                    outputFile = file
                    attemptStartElapsedMs = SystemClock.elapsedRealtime()
                    currentCandidateIndex = index
                    activeAudioSourceName = sourceName
                    activeDspBypassApplied = engine.dspBypassApplied
                    activeUsingRawEngine = true
                    activeUsingShizuku = false
                    publishRecordingStartedLocked(sourceName, isRetry)
                    return true
                }
                if (file.exists()) file.delete()
            }

            // 2. Graceful fallback to MediaRecorder (used for voice clips & incompatible codecs)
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
                rawEngine = null
                mediaRecorder = recorder
                outputFile = file
                attemptStartElapsedMs = SystemClock.elapsedRealtime()
                currentCandidateIndex = index
                activeAudioSourceName = sourceName
                activeDspBypassApplied = false
                activeUsingRawEngine = false
                activeUsingShizuku = false
                publishRecordingStartedLocked(sourceName, isRetry)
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

    private fun publishRecordingStartedLocked(sourceName: String, isRetry: Boolean) {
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
            dspBypassApplied = activeDspBypassApplied,
            gainBoostUsed = if (activeUsingShizuku) 1.0f else activeGainBoost,
            usingRawEngine = activeUsingRawEngine,
            usingShizuku = activeUsingShizuku,
            errorMessage = null,
        )
        startTicker()
    }

    private fun releaseActiveCaptureLocked(deleteFile: Boolean) {
        val engine = rawEngine
        val recorder = mediaRecorder
        val file = outputFile
        val wasShizuku = activeUsingShizuku
        rawEngine = null
        mediaRecorder = null
        outputFile = null
        activeUsingShizuku = false
        if (wasShizuku) {
            runCatching { shizukuManager?.stopVoiceCallRecording() }
        }
        if (engine != null) {
            runCatching { engine.stop() }
        }
        if (recorder != null) {
            runCatching { recorder.stop() }
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
        }
        if (deleteFile && file != null && file.exists()) {
            runCatching { file.delete() }
        }
    }

    private fun finishActiveSegmentLocked(): CallRecordingEntity? {
        val engine = rawEngine
        val recorder = mediaRecorder
        val wasShizuku = activeUsingShizuku
        val file = outputFile ?: return null
        val elapsedMs = (SystemClock.elapsedRealtime() - attemptStartElapsedMs).coerceAtLeast(0L)
        val number = activeNumber
        val name = activeName
        val callType = activeCallType
        val sourceUsed = activeAudioSourceName
        val peak = peakAmplitudeSeen
        val dspBypass = activeDspBypassApplied
        val gain = if (wasShizuku) 1.0f else activeGainBoost
        val wasSilent = activePreferCallAudio && peak <= SILENCE_AMPLITUDE_THRESHOLD

        rawEngine = null
        mediaRecorder = null
        outputFile = null
        activeUsingShizuku = false

        var stoppedCleanly = false
        if (wasShizuku) {
            stoppedCleanly = runCatching {
                shizukuManager?.stopVoiceCallRecording() == true
            }.getOrDefault(false)
        } else if (engine != null) {
            stoppedCleanly = runCatching { engine.stop() }.getOrDefault(false)
        } else if (recorder != null) {
            try {
                recorder.stop()
                stoppedCleanly = true
            } catch (e: Exception) {
                Log.w("CallRecorderManager", "MediaRecorder stop warning: ${e.message}")
            } finally {
                runCatching { recorder.reset() }
                runCatching { recorder.release() }
            }
        }

        if (activePreferCallAudio) {
            lastDiagnostic = RecordingDiagnosticResult(
                sourceUsed = sourceUsed,
                peakAmplitude = peak,
                wasSilent = wasSilent,
                dspBypassApplied = dspBypass,
                gainUsed = gain,
            )
        }

        if (!stoppedCleanly || !file.exists() || file.length() == 0L) {
            if (file.exists()) runCatching { file.delete() }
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

    fun stopRecording(): CallRecordingEntity? {
        synchronized(lock) {
            tickerJob?.cancel()
            tickerJob = null

            if (!activeUsingShizuku && rawEngine == null && mediaRecorder == null) {
                _state.value = ActiveRecordingState()
                speakerFallbackActive = false
                return null
            }
            onAllSourcesSilentCallback = null
            val entity = finishActiveSegmentLocked()
            speakerFallbackActive = false
            _state.value = ActiveRecordingState()
            return entity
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
                val active = synchronized(lock) {
                    _state.value.isRecording && (activeUsingShizuku || rawEngine != null || mediaRecorder != null)
                }
                if (!active) break

                val (rawAmp, attemptElapsed, totalElapsed, clientSilenced) = synchronized(lock) {
                    val raw = when {
                        activeUsingShizuku -> shizukuManager?.pollPeakAmplitude() ?: 0
                        rawEngine != null -> rawEngine?.currentPeakAmplitude ?: 0
                        else -> runCatching { mediaRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    }
                    val aElapsed = (SystemClock.elapsedRealtime() - attemptStartElapsedMs).coerceAtLeast(0L)
                    val tElapsed = (SystemClock.elapsedRealtime() - sessionStartElapsedMs).coerceAtLeast(0L)
                    val silenced = if (activeUsingShizuku) false else isOurRecordingClientSilenced()
                    Quadruple(raw, aElapsed, tElapsed, silenced)
                }

                if (rawAmp > attemptMaxAmp) attemptMaxAmp = rawAmp
                if (rawAmp > peakAmplitudeSeen) peakAmplitudeSeen = rawAmp

                if (rawAmp > SILENCE_AMPLITUDE_THRESHOLD) {
                    audibleConfirmed = true
                    silencedStreakTicks = 0
                } else if (clientSilenced) {
                    silencedStreakTicks++
                }

                val silenceWindow = if (activeUsingShizuku) SHIZUKU_SILENCE_CHECK_WINDOW_MS else SILENCE_CHECK_WINDOW_MS

                val health = when {
                    audibleConfirmed -> RecordingAudioHealth.AUDIBLE
                    !activePreferCallAudio -> RecordingAudioHealth.AUDIBLE
                    attemptElapsed >= silenceWindow && !audibleConfirmed -> {
                        val hasNext = synchronized(lock) { currentCandidateIndex + 1 < candidateQueue.size }
                        if (hasNext) RecordingAudioHealth.RETRYING_SOURCE else RecordingAudioHealth.SILENT_WARNING
                    }
                    else -> _state.value.audioHealth
                }

                val shouldRetrySource = activePreferCallAudio &&
                    !audibleConfirmed &&
                    (
                        (silencedStreakTicks >= 3 && attemptElapsed >= 600L) ||
                            attemptElapsed >= silenceWindow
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
                            releaseActiveCaptureLocked(deleteFile = true)
                            restarted = startWithCandidateLocked(fromIndex = nextIdx, isRetry = true)
                        } else {
                            _state.value = _state.value.copy(
                                elapsedMs = totalElapsed,
                                amplitudeNormalized = (rawAmp / 22000f).coerceIn(0.03f, 1f),
                                peakAmplitude = peakAmplitudeSeen,
                                audioHealth = RecordingAudioHealth.SILENT_WARNING,
                            )
                            if (!silenceCallbackFired) {
                                silenceCallbackFired = true
                                triggerSpeakerCallback = onAllSourcesSilentCallback
                            }
                        }
                    }

                    if (restarted) return@launch
                    triggerSpeakerCallback?.let { cb -> scope.launch { cb() } }
                    delay(TICK_INTERVAL_MS)
                    continue
                }

                synchronized(lock) {
                    if (_state.value.isRecording) {
                        _state.value = _state.value.copy(
                            elapsedMs = totalElapsed,
                            amplitudeNormalized = (rawAmp / 22000f).coerceIn(0.05f, 1f),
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
        private const val SHIZUKU_SILENCE_CHECK_WINDOW_MS = 3200L
        const val SILENCE_AMPLITUDE_THRESHOLD = 45

        fun shortSourceName(source: String): String {
            val upper = source.uppercase(Locale.US)
            return when {
                upper.startsWith("SHIZUKU") -> "SHIZUKU"
                upper == "UNPROCESSED" -> "UNPROC"
                upper == "VOICE_RECOGNITION" -> "VOICE_REC"
                upper == "VOICE_COMMUNICATION" -> "COMM"
                upper == "CAMCORDER" -> "CAMCORDER"
                upper == "MIC" -> "MIC"
                else -> source.ifBlank { "MIC" }
            }
        }
    }
}
