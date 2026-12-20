package com.example.telecom

import android.os.Build
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import com.example.SwiftDialApplication
import com.example.data.local.AudioQuality
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class ActiveCallPhase {
    IDLE,
    RINGING,
    DIALING,
    ACTIVE,
    HOLDING,
    DISCONNECTED,
}

data class ActiveCallUiState(
    val hasCall: Boolean = false,
    val phase: ActiveCallPhase = ActiveCallPhase.IDLE,
    val phoneNumber: String = "",
    val contactName: String = "",
    val isIncoming: Boolean = false,
    val connectedAtElapsedMs: Long = 0L,
    val isMuted: Boolean = false,
    val audioRoute: Int = CallAudioState.ROUTE_EARPIECE,
    val supportedRoutes: Int = CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER,
    val isScreenMinimized: Boolean = false,
    val isAutoRecordMatched: Boolean = false,
    val autoAnswerRemainingSec: Int? = null,
)

/**
 * Lightweight thread-safe Telecom state hub keeping active call recompositions,
 * auto-answer countdowns, and heads-up pop-up notification actions ultra-fast.
 */
object CallStateManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var inCallService: InCallService? = null
    private var currentCall: Call? = null
    private var autoRecordTriggeredForCurrentCall = false
    private var autoAnswerJob: Job? = null

    @Volatile
    var isAppInForeground: Boolean = false

    private val _callState = MutableStateFlow(ActiveCallUiState())
    val callState: StateFlow<ActiveCallUiState> = _callState.asStateFlow()

    fun attachService(service: InCallService) {
        inCallService = service
    }

    fun detachService() {
        inCallService = null
    }

    fun updateAudioState(audioState: CallAudioState) {
        _callState.value = _callState.value.copy(
            isMuted = audioState.isMuted,
            audioRoute = audioState.route,
            supportedRoutes = audioState.supportedRouteMask,
        )
        refreshHeadsUpNotification()
    }

    fun onCallAdded(call: Call) {
        currentCall = call
        autoRecordTriggeredForCurrentCall = false
        cancelAutoAnswer()

        val number = call.details?.handle?.schemeSpecificPart.orEmpty()
        val isIncoming = readCallState(call) == Call.STATE_RINGING
        val initialPhase = mapPhase(readCallState(call))

        _callState.value = ActiveCallUiState(
            hasCall = true,
            phase = initialPhase,
            phoneNumber = number,
            contactName = call.details?.callerDisplayName?.takeIf { it.isNotBlank() } ?: number,
            isIncoming = isIncoming,
            connectedAtElapsedMs = if (initialPhase == ActiveCallPhase.ACTIVE) SystemClock.elapsedRealtime() else 0L,
            isScreenMinimized = false,
        )

        // Resolve contact name, contact-wise auto-record rule, and auto-answer countdown off main thread.
        scope.launch {
            val app = SwiftDialApplication.instance
            val resolvedName = app.repository.lookupContactName(number)
                ?: _callState.value.contactName.ifBlank { number }
            val contactAuto = app.repository.shouldAutoRecord(number)
            val settings = app.preferences.settingsFlow.first()
            val shouldAutoRec = contactAuto || settings.autoRecordAllCalls

            _callState.value = _callState.value.copy(
                contactName = resolvedName,
                isAutoRecordMatched = shouldAutoRec,
            )
            refreshHeadsUpNotification()

            if (initialPhase == ActiveCallPhase.ACTIVE && shouldAutoRec) {
                triggerSilentAutoRecordIfNeeded()
            } else if (initialPhase == ActiveCallPhase.RINGING && settings.autoAnswerEnabled) {
                startAutoAnswerCountdown(settings.autoAnswerDelaySeconds)
            }
        }
    }

    fun onCallStateChanged(call: Call, newState: Int) {
        if (call != currentCall) return
        val phase = mapPhase(newState)
        if (phase != ActiveCallPhase.RINGING) {
            cancelAutoAnswer()
        }
        val connectedAt = when {
            phase == ActiveCallPhase.ACTIVE && _callState.value.connectedAtElapsedMs == 0L ->
                SystemClock.elapsedRealtime()
            phase == ActiveCallPhase.IDLE || phase == ActiveCallPhase.DISCONNECTED -> 0L
            else -> _callState.value.connectedAtElapsedMs
        }
        _callState.value = _callState.value.copy(
            phase = phase,
            connectedAtElapsedMs = connectedAt,
            autoAnswerRemainingSec = if (phase == ActiveCallPhase.RINGING) _callState.value.autoAnswerRemainingSec else null,
        )
        refreshHeadsUpNotification()

        if (phase == ActiveCallPhase.ACTIVE) {
            triggerSilentAutoRecordIfNeeded()
        } else if (phase == ActiveCallPhase.DISCONNECTED) {
            finishAndSaveRecordingIfActive()
        }
    }

    fun onCallRemoved(call: Call) {
        if (call != currentCall) return
        cancelAutoAnswer()
        finishAndSaveRecordingIfActive()
        currentCall = null
        autoRecordTriggeredForCurrentCall = false
        _callState.value = ActiveCallUiState()
    }

    private fun startAutoAnswerCountdown(delaySeconds: Int) {
        autoAnswerJob?.cancel()
        autoAnswerJob = scope.launch {
            if (delaySeconds <= 0) {
                answerCall()
                return@launch
            }
            for (remaining in delaySeconds downTo 1) {
                if (_callState.value.phase != ActiveCallPhase.RINGING) {
                    _callState.value = _callState.value.copy(autoAnswerRemainingSec = null)
                    return@launch
                }
                _callState.value = _callState.value.copy(autoAnswerRemainingSec = remaining)
                refreshHeadsUpNotification()
                delay(1000L)
            }
            if (_callState.value.phase == ActiveCallPhase.RINGING) {
                _callState.value = _callState.value.copy(autoAnswerRemainingSec = null)
                answerCall()
            }
        }
    }

    fun cancelAutoAnswer() {
        autoAnswerJob?.cancel()
        autoAnswerJob = null
        if (_callState.value.autoAnswerRemainingSec != null) {
            _callState.value = _callState.value.copy(autoAnswerRemainingSec = null)
            refreshHeadsUpNotification()
        }
    }

    private fun triggerSilentAutoRecordIfNeeded() {
        if (autoRecordTriggeredForCurrentCall) return
        val snapshot = _callState.value
        scope.launch {
            val app = SwiftDialApplication.instance
            val settings = app.preferences.settingsFlow.first()
            val contactAuto = app.repository.shouldAutoRecord(snapshot.phoneNumber)
            if (!settings.autoRecordAllCalls && !contactAuto) return@launch
            if (app.recorderManager.state.value.isRecording) return@launch

            autoRecordTriggeredForCurrentCall = true
            // Silent start — ZERO announcement audio, ZERO TTS, ZERO beep.
            app.recorderManager.startRecording(
                phoneNumber = snapshot.phoneNumber,
                contactName = snapshot.contactName,
                callType = if (snapshot.isIncoming) "INCOMING" else "OUTGOING",
                quality = settings.audioQuality,
                preferCallAudio = true,
            )
            refreshHeadsUpNotification()
        }
    }

    fun toggleCallRecording() {
        val app = SwiftDialApplication.instance
        if (app.recorderManager.state.value.isRecording) {
            finishAndSaveRecordingIfActive()
            refreshHeadsUpNotification()
            return
        }
        val snapshot = _callState.value
        scope.launch {
            val settings = app.preferences.settingsFlow.first()
            val quality: AudioQuality = settings.audioQuality
            app.recorderManager.startRecording(
                phoneNumber = snapshot.phoneNumber,
                contactName = snapshot.contactName,
                callType = if (snapshot.isIncoming) "INCOMING" else "OUTGOING",
                quality = quality,
                preferCallAudio = true,
            )
            refreshHeadsUpNotification()
        }
    }

    private fun finishAndSaveRecordingIfActive() {
        val app = SwiftDialApplication.instance
        val entity = app.recorderManager.stopRecording() ?: return
        scope.launch {
            app.repository.saveRecording(entity)
        }
    }

    fun answerCall() {
        cancelAutoAnswer()
        runCatching { currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY) }
    }

    fun declineOrEndCall() {
        cancelAutoAnswer()
        val call = currentCall ?: return
        runCatching {
            if (readCallState(call) == Call.STATE_RINGING) {
                call.reject(false, null)
            } else {
                call.disconnect()
            }
        }
    }

    fun toggleMute() {
        val service = inCallService ?: return
        val next = !_callState.value.isMuted
        runCatching {
            service.setMuted(next)
            _callState.value = _callState.value.copy(isMuted = next)
        }
    }

    @Suppress("DEPRECATION")
    fun toggleSpeaker() {
        val service = inCallService ?: return
        val nextRoute = if (_callState.value.audioRoute == CallAudioState.ROUTE_SPEAKER) {
            CallAudioState.ROUTE_EARPIECE
        } else {
            CallAudioState.ROUTE_SPEAKER
        }
        runCatching {
            service.setAudioRoute(nextRoute)
            _callState.value = _callState.value.copy(audioRoute = nextRoute)
            refreshHeadsUpNotification()
        }
    }

    @Suppress("DEPRECATION")
    fun selectAudioRoute(route: Int) {
        val service = inCallService ?: return
        runCatching {
            service.setAudioRoute(route)
            _callState.value = _callState.value.copy(audioRoute = route)
            refreshHeadsUpNotification()
        }
    }

    fun toggleHold() {
        val call = currentCall ?: return
        runCatching {
            if (_callState.value.phase == ActiveCallPhase.HOLDING) {
                call.unhold()
            } else {
                call.hold()
            }
        }
    }

    fun playDtmf(digit: Char) {
        runCatching { currentCall?.playDtmfTone(digit) }
    }

    fun stopDtmf() {
        runCatching { currentCall?.stopDtmfTone() }
    }

    fun setMinimized(minimized: Boolean) {
        if (_callState.value.hasCall) {
            _callState.value = _callState.value.copy(isScreenMinimized = minimized)
        }
    }

    fun refreshHeadsUpNotification() {
        val app = SwiftDialApplication.instance
        val state = _callState.value
        if (!state.hasCall) return
        val isRecording = app.recorderManager.state.value.isRecording
        scope.launch {
            val popupEnabled = app.preferences.settingsFlow.first().backgroundCallPopupEnabled
            val useFullScreen = !popupEnabled && !isAppInForeground
            CallNotificationHelper.updateActiveNotification(
                context = app,
                callState = state,
                isRecording = isRecording,
                useFullScreenIntent = useFullScreen,
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun readCallState(call: Call): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            call.details?.state ?: Call.STATE_NEW
        } else {
            call.state
        }
    }

    private fun mapPhase(telecomState: Int): ActiveCallPhase {
        return when (telecomState) {
            Call.STATE_RINGING -> ActiveCallPhase.RINGING
            Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_NEW -> ActiveCallPhase.DIALING
            Call.STATE_ACTIVE -> ActiveCallPhase.ACTIVE
            Call.STATE_HOLDING -> ActiveCallPhase.HOLDING
            Call.STATE_DISCONNECTED, Call.STATE_DISCONNECTING -> ActiveCallPhase.DISCONNECTED
            else -> ActiveCallPhase.DIALING
        }
    }
}
