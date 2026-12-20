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
import kotlinx.coroutines.SupervisorJob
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
)

/**
 * Lightweight thread-safe Telecom state hub keeping active call recompositions
 * ultra-fast and decoupled from UI lifecycle.
 */
object CallStateManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var inCallService: InCallService? = null
    private var currentCall: Call? = null
    private var autoRecordTriggeredForCurrentCall = false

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
    }

    fun onCallAdded(call: Call) {
        currentCall = call
        autoRecordTriggeredForCurrentCall = false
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

        // Resolve contact name and contact-wise auto-record rule off the main thread.
        scope.launch {
            val app = SwiftDialApplication.instance
            val resolvedName = app.repository.lookupContactName(number)
                ?: _callState.value.contactName.ifBlank { number }
            val contactAuto = app.repository.shouldAutoRecord(number)
            val globalAuto = app.preferences.settingsFlow.first().autoRecordAllCalls
            val shouldAuto = contactAuto || globalAuto
            _callState.value = _callState.value.copy(
                contactName = resolvedName,
                isAutoRecordMatched = shouldAuto,
            )
            if (initialPhase == ActiveCallPhase.ACTIVE && shouldAuto) {
                triggerSilentAutoRecordIfNeeded()
            }
        }
    }

    fun onCallStateChanged(call: Call, newState: Int) {
        if (call != currentCall) return
        val phase = mapPhase(newState)
        val connectedAt = when {
            phase == ActiveCallPhase.ACTIVE && _callState.value.connectedAtElapsedMs == 0L ->
                SystemClock.elapsedRealtime()
            phase == ActiveCallPhase.IDLE || phase == ActiveCallPhase.DISCONNECTED -> 0L
            else -> _callState.value.connectedAtElapsedMs
        }
        _callState.value = _callState.value.copy(
            phase = phase,
            connectedAtElapsedMs = connectedAt,
        )

        if (phase == ActiveCallPhase.ACTIVE) {
            triggerSilentAutoRecordIfNeeded()
        } else if (phase == ActiveCallPhase.DISCONNECTED) {
            finishAndSaveRecordingIfActive()
        }
    }

    fun onCallRemoved(call: Call) {
        if (call != currentCall) return
        finishAndSaveRecordingIfActive()
        currentCall = null
        autoRecordTriggeredForCurrentCall = false
        _callState.value = ActiveCallUiState()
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
        }
    }

    fun toggleCallRecording() {
        val app = SwiftDialApplication.instance
        if (app.recorderManager.state.value.isRecording) {
            finishAndSaveRecordingIfActive()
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
        runCatching { currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY) }
    }

    fun declineOrEndCall() {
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
        }
    }

    @Suppress("DEPRECATION")
    fun selectAudioRoute(route: Int) {
        val service = inCallService ?: return
        runCatching {
            service.setAudioRoute(route)
            _callState.value = _callState.value.copy(audioRoute = route)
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
        runCatching {
            currentCall?.playDtmfTone(digit)
        }
    }

    fun stopDtmf() {
        runCatching {
            currentCall?.stopDtmfTone()
        }
    }

    fun setMinimized(minimized: Boolean) {
        if (_callState.value.hasCall) {
            _callState.value = _callState.value.copy(isScreenMinimized = minimized)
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
