package com.example.telecom

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import android.util.Log
import com.example.SwiftDialApplication
import com.example.data.local.AudioQuality
import com.example.data.local.SpeakerFallbackMode
import kotlinx.coroutines.CoroutineExceptionHandler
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

data class SecondaryCallUiState(
    val phoneNumber: String = "",
    val contactName: String = "",
    val phase: ActiveCallPhase = ActiveCallPhase.IDLE,
    val isIncoming: Boolean = false,
)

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
    val isPreview: Boolean = false,
    val simLabel: String? = null,
    val waitingCall: SecondaryCallUiState? = null,
)

/**
 * Thread-safe Telecom state hub managing primary & call-waiting calls, silent block rejection,
 * ringtone/vibration playback, auto-answer countdowns, heads-up pop-up notifications,
 * quick SMS reject, and an interactive preview call test.
 */
object CallStateManager {
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.w("CallStateManager", "Unhandled call coroutine error: ${throwable.message}", throwable)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    private var inCallService: InCallService? = null
    private var currentCall: Call? = null
    private var secondaryCall: Call? = null
    private var autoRecordTriggeredForCurrentCall = false
    private var priorAudioRouteBeforeFallback: Int? = null
    private var autoAnswerJob: Job? = null

    @Volatile
    var isAppInForeground: Boolean = false

    private val _callState = MutableStateFlow(ActiveCallUiState())
    val callState: StateFlow<ActiveCallUiState> = _callState.asStateFlow()

    val hasAnyCall: Boolean
        get() = currentCall != null || secondaryCall != null || _callState.value.hasCall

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
        val number = call.details?.handle?.schemeSpecificPart.orEmpty()
        val isIncoming = readCallState(call) == Call.STATE_RINGING
        val initialPhase = mapPhase(readCallState(call))
        val app = SwiftDialApplication.instance

        // Call waiting: another call is already active!
        if (currentCall != null && currentCall != call) {
            secondaryCall = call
            scope.launch {
                if (isIncoming && app.repository.isBlocked(number)) {
                    runCatching { call.reject(false, null) }
                    secondaryCall = null
                    return@launch
                }
                val resolvedName = app.repository.lookupContactName(number)
                    ?: call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
                    ?: number
                _callState.value = _callState.value.copy(
                    waitingCall = SecondaryCallUiState(
                        phoneNumber = number,
                        contactName = resolvedName,
                        phase = initialPhase,
                        isIncoming = isIncoming,
                    ),
                )
                refreshHeadsUpNotification()
            }
            return
        }

        // First / primary call
        currentCall = call
        autoRecordTriggeredForCurrentCall = false
        cancelAutoAnswer()

        val simLabel = resolveSimLabel(call)

        // Check blocked list quickly before ringing/showing UI for incoming calls.
        if (isIncoming) {
            scope.launch {
                if (app.repository.isBlocked(number)) {
                    runCatching { call.reject(false, null) }
                    if (currentCall == call) {
                        currentCall = null
                        _callState.value = ActiveCallUiState()
                    }
                    return@launch
                }
                presentPrimaryCall(call, number, isIncoming = true, initialPhase = initialPhase, simLabel = simLabel)
            }
        } else {
            presentPrimaryCall(call, number, isIncoming = false, initialPhase = initialPhase, simLabel = simLabel)
        }
    }

    private fun presentPrimaryCall(
        call: Call,
        number: String,
        isIncoming: Boolean,
        initialPhase: ActiveCallPhase,
        simLabel: String?,
    ) {
        val app = SwiftDialApplication.instance
        _callState.value = ActiveCallUiState(
            hasCall = true,
            phase = initialPhase,
            phoneNumber = number,
            contactName = call.details?.callerDisplayName?.takeIf { it.isNotBlank() } ?: number,
            isIncoming = isIncoming,
            connectedAtElapsedMs = if (initialPhase == ActiveCallPhase.ACTIVE) SystemClock.elapsedRealtime() else 0L,
            isScreenMinimized = false,
            isPreview = false,
            simLabel = simLabel,
        )

        if (initialPhase == ActiveCallPhase.RINGING) {
            app.incomingRingerManager.startRinging()
        } else {
            app.incomingRingerManager.stopRinging()
        }

        scope.launch {
            val resolvedName = app.repository.lookupContactName(number)
                ?: _callState.value.contactName.ifBlank { number }
            val contactAuto = app.repository.shouldAutoRecord(number)
            val settings = app.preferences.settingsFlow.first()
            val shouldAutoRec = contactAuto || settings.autoRecordAllCalls

            if (currentCall != call) return@launch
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

    private fun resolveSimLabel(call: Call): String? {
        val handleId = call.details?.accountHandle?.id ?: return null
        val sims = SwiftDialApplication.instance.repository.listSimAccounts()
        if (sims.size < 2) return null
        return sims.firstOrNull { it.id == handleId }?.let { sim ->
            "SIM ${sim.slotNumber} · ${sim.label}"
        }
    }

    /**
     * Launches an explicit test preview of the incoming call screen, device ringtone, vibration,
     * heads-up pop-up notification, and auto-answer countdown without creating fake call logs.
     */
    fun startPreviewIncomingCall() {
        if (_callState.value.hasCall && !_callState.value.isPreview) return
        cancelAutoAnswer()
        val app = SwiftDialApplication.instance

        _callState.value = ActiveCallUiState(
            hasCall = true,
            phase = ActiveCallPhase.RINGING,
            phoneNumber = "Test Preview",
            contactName = "Incoming Call Test",
            isIncoming = true,
            connectedAtElapsedMs = 0L,
            isScreenMinimized = false,
            isPreview = true,
        )
        app.incomingRingerManager.startRinging()

        scope.launch {
            val settings = app.preferences.settingsFlow.first()
            CallNotificationHelper.updateActiveNotification(
                context = app,
                callState = _callState.value,
                isRecording = false,
                useFullScreenIntent = false,
                allowCallStyle = false,
            )
            if (settings.autoAnswerEnabled) {
                startAutoAnswerCountdown(settings.autoAnswerDelaySeconds)
            }
        }
    }

    fun onCallStateChanged(call: Call, newState: Int) {
        val phase = mapPhase(newState)

        if (call == secondaryCall) {
            if (phase == ActiveCallPhase.DISCONNECTED || phase == ActiveCallPhase.IDLE) {
                secondaryCall = null
                _callState.value = _callState.value.copy(waitingCall = null)
            } else {
                _callState.value = _callState.value.copy(
                    waitingCall = _callState.value.waitingCall?.copy(phase = phase),
                )
            }
            refreshHeadsUpNotification()
            return
        }

        if (call != currentCall) return

        if (phase != ActiveCallPhase.RINGING) {
            cancelAutoAnswer()
            SwiftDialApplication.instance.incomingRingerManager.stopRinging()
        } else {
            SwiftDialApplication.instance.incomingRingerManager.startRinging()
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
            if (secondaryCall == null) {
                CallNotificationHelper.cancelCallNotification(SwiftDialApplication.instance)
            }
        }
    }

    fun onCallRemoved(call: Call) {
        val app = SwiftDialApplication.instance

        if (call == secondaryCall) {
            secondaryCall = null
            _callState.value = _callState.value.copy(waitingCall = null)
            refreshHeadsUpNotification()
            return
        }

        if (call != currentCall) return

        cancelAutoAnswer()
        app.incomingRingerManager.stopRinging()
        finishAndSaveRecordingIfActive()

        // Promote secondary call if one is waiting or on hold!
        val next = secondaryCall
        if (next != null) {
            secondaryCall = null
            currentCall = next
            autoRecordTriggeredForCurrentCall = false
            val nextNumber = next.details?.handle?.schemeSpecificPart.orEmpty()
            val nextPhase = mapPhase(readCallState(next))
            val nextName = _callState.value.waitingCall?.contactName?.takeIf { it.isNotBlank() } ?: nextNumber
            _callState.value = ActiveCallUiState(
                hasCall = true,
                phase = nextPhase,
                phoneNumber = nextNumber,
                contactName = nextName,
                isIncoming = readCallState(next) == Call.STATE_RINGING,
                connectedAtElapsedMs = if (nextPhase == ActiveCallPhase.ACTIVE) SystemClock.elapsedRealtime() else 0L,
                isMuted = _callState.value.isMuted,
                audioRoute = _callState.value.audioRoute,
                supportedRoutes = _callState.value.supportedRoutes,
                isScreenMinimized = _callState.value.isScreenMinimized,
                simLabel = resolveSimLabel(next),
                waitingCall = null,
            )
            if (nextPhase == ActiveCallPhase.HOLDING) {
                runCatching { next.unhold() }
            }
            refreshHeadsUpNotification()
            return
        }

        CallNotificationHelper.cancelCallNotification(app)
        currentCall = null
        autoRecordTriggeredForCurrentCall = false
        _callState.value = ActiveCallUiState()
    }

    fun answerWaitingCall() {
        val primary = currentCall
        val waiting = secondaryCall ?: return
        runCatching {
            if (primary != null && readCallState(primary) == Call.STATE_ACTIVE) {
                primary.hold()
            }
            waiting.answer(VideoProfile.STATE_AUDIO_ONLY)
            // Swap references so newly answered call becomes primary.
            secondaryCall = primary
            currentCall = waiting

            val oldState = _callState.value
            val waitingState = oldState.waitingCall
            _callState.value = oldState.copy(
                phoneNumber = waitingState?.phoneNumber.orEmpty(),
                contactName = waitingState?.contactName.orEmpty(),
                phase = ActiveCallPhase.ACTIVE,
                connectedAtElapsedMs = SystemClock.elapsedRealtime(),
                isIncoming = true,
                simLabel = resolveSimLabel(waiting),
                waitingCall = if (primary != null) {
                    SecondaryCallUiState(
                        phoneNumber = oldState.phoneNumber,
                        contactName = oldState.contactName,
                        phase = ActiveCallPhase.HOLDING,
                        isIncoming = oldState.isIncoming,
                    )
                } else {
                    null
                },
            )
            refreshHeadsUpNotification()
        }
    }

    fun declineWaitingCall() {
        val waiting = secondaryCall ?: return
        runCatching {
            if (readCallState(waiting) == Call.STATE_RINGING) {
                waiting.reject(false, null)
            } else {
                waiting.disconnect()
            }
        }
    }

    fun swapCalls() {
        val primary = currentCall ?: return
        val secondary = secondaryCall ?: return
        runCatching {
            if (readCallState(primary) == Call.STATE_ACTIVE) {
                primary.hold()
            }
            if (readCallState(secondary) == Call.STATE_HOLDING) {
                secondary.unhold()
            }
            currentCall = secondary
            secondaryCall = primary

            val old = _callState.value
            val sec = old.waitingCall
            _callState.value = old.copy(
                phoneNumber = sec?.phoneNumber.orEmpty(),
                contactName = sec?.contactName.orEmpty(),
                phase = ActiveCallPhase.ACTIVE,
                isIncoming = sec?.isIncoming ?: false,
                simLabel = resolveSimLabel(secondary),
                waitingCall = SecondaryCallUiState(
                    phoneNumber = old.phoneNumber,
                    contactName = old.contactName,
                    phase = ActiveCallPhase.HOLDING,
                    isIncoming = old.isIncoming,
                ),
            )
            refreshHeadsUpNotification()
        }
    }

    fun mergeCalls() {
        val primary = currentCall ?: return
        val secondary = secondaryCall ?: return
        runCatching {
            primary.conference(secondary)
        }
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
        if (_callState.value.isPreview || autoRecordTriggeredForCurrentCall) return
        val snapshot = _callState.value
        scope.launch {
            val app = SwiftDialApplication.instance
            val settings = app.preferences.settingsFlow.first()
            val contactAuto = app.repository.shouldAutoRecord(snapshot.phoneNumber)
            if (!settings.autoRecordAllCalls && !contactAuto) return@launch
            if (app.recorderManager.state.value.isRecording) return@launch

            autoRecordTriggeredForCurrentCall = true
            startCallRecordingInternal(
                snapshot = snapshot,
                quality = settings.audioQuality,
                strategy = settings.recordingSourceStrategy,
                speakerFallback = settings.speakerFallbackMode,
                bypassAudioEffects = settings.bypassAudioEffects,
                gainBoost = settings.recordingGainBoost,
                useShizuku = settings.useShizukuRecording,
            )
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
            startCallRecordingInternal(
                snapshot = snapshot,
                quality = settings.audioQuality,
                strategy = settings.recordingSourceStrategy,
                speakerFallback = settings.speakerFallbackMode,
                bypassAudioEffects = settings.bypassAudioEffects,
                gainBoost = settings.recordingGainBoost,
                useShizuku = settings.useShizukuRecording,
            )
        }
    }

    /**
     * Live A/B test action: cleanly saves the current segment labeled with its audio source
     * and immediately starts recording the next source on the active call without beeping.
     */
    fun cycleRecordingSource() {
        if (_callState.value.isPreview) return
        val app = SwiftDialApplication.instance
        if (!app.recorderManager.state.value.isRecording) return
        val saved = app.recorderManager.cycleToNextSource()
        val diagnostic = app.recorderManager.consumeLastDiagnostic()
        if (diagnostic != null) {
            scope.launch {
                app.preferences.saveLastRecordingDiagnostic(
                    source = diagnostic.sourceUsed,
                    peakAmplitude = diagnostic.peakAmplitude,
                    wasSilent = diagnostic.wasSilent,
                    dspBypassApplied = diagnostic.dspBypassApplied,
                    gainUsed = diagnostic.gainUsed,
                )
            }
        }
        if (saved != null) {
            scope.launch { app.repository.saveRecording(saved) }
        }
        refreshHeadsUpNotification()
    }

    private suspend fun startCallRecordingInternal(
        snapshot: ActiveCallUiState,
        quality: AudioQuality,
        strategy: com.example.data.local.RecordingSourceStrategy,
        speakerFallback: SpeakerFallbackMode,
        bypassAudioEffects: Boolean,
        gainBoost: Float,
        useShizuku: Boolean,
    ) {
        val app = SwiftDialApplication.instance
        val isRealCall = !snapshot.isPreview
        val shizukuReady = isRealCall && useShizuku && app.shizukuManager.isReady()

        if (isRealCall) {
            // 1. Guarantee FOREGROUND_SERVICE_TYPE_MICROPHONE is active BEFORE recording starts.
            (inCallService as? SwiftInCallService)?.promoteForegroundWithMicrophone(true)

            // Pre-bind Shizuku UserService before starting so VOICE_CALL starts immediately.
            if (shizukuReady) {
                app.shizukuManager.ensureBound(timeoutMs = 2500L)
            }

            // 2. If user chose ALWAYS speakerphone (and Shizuku isn't active), switch route first.
            if (!shizukuReady &&
                speakerFallback == SpeakerFallbackMode.ALWAYS &&
                _callState.value.audioRoute != CallAudioState.ROUTE_SPEAKER
            ) {
                priorAudioRouteBeforeFallback = _callState.value.audioRoute
                selectAudioRoute(CallAudioState.ROUTE_SPEAKER)
            }
        }

        val started = app.recorderManager.startRecording(
            phoneNumber = snapshot.phoneNumber,
            contactName = snapshot.contactName,
            callType = if (snapshot.isPreview) "VOICE_CLIP" else if (snapshot.isIncoming) "INCOMING" else "OUTGOING",
            quality = quality,
            preferCallAudio = isRealCall,
            sourceStrategy = strategy,
            bypassAudioEffects = bypassAudioEffects,
            gainBoost = gainBoost,
            useShizuku = useShizuku,
            onAllSourcesSilent = if (isRealCall && speakerFallback == SpeakerFallbackMode.IF_SILENT) {
                { enableSpeakerForRecording() }
            } else {
                null
            },
        )
        if (started && isRealCall && priorAudioRouteBeforeFallback != null) {
            app.recorderManager.setSpeakerFallbackActive(true)
        } else if (!started && isRealCall) {
            restoreAudioRouteIfNeeded()
            (inCallService as? SwiftInCallService)?.promoteForegroundWithMicrophone(false)
        }
        refreshHeadsUpNotification()
    }

    /**
     * Switches the active call to speakerphone (saving prior route so it restores on stop)
     * and restarts capture cleanly on mic-friendly sources.
     */
    fun enableSpeakerForRecording() {
        if (_callState.value.isPreview) return
        val currentRoute = _callState.value.audioRoute
        if (currentRoute != CallAudioState.ROUTE_SPEAKER) {
            if (priorAudioRouteBeforeFallback == null) {
                priorAudioRouteBeforeFallback = currentRoute
            }
            selectAudioRoute(CallAudioState.ROUTE_SPEAKER)
        }
        SwiftDialApplication.instance.recorderManager.restartForSpeakerFallback()
        refreshHeadsUpNotification()
    }

    @Suppress("DEPRECATION")
    private fun restoreAudioRouteIfNeeded() {
        val prev = priorAudioRouteBeforeFallback ?: return
        priorAudioRouteBeforeFallback = null
        if (_callState.value.hasCall && !_callState.value.isPreview) {
            val service = inCallService ?: return
            runCatching {
                service.setAudioRoute(prev)
                _callState.value = _callState.value.copy(audioRoute = prev)
            }
        }
    }

    private fun finishAndSaveRecordingIfActive() {
        val app = SwiftDialApplication.instance
        val entity = app.recorderManager.stopRecording()
        val diagnostic = app.recorderManager.consumeLastDiagnostic()
        restoreAudioRouteIfNeeded()
        (inCallService as? SwiftInCallService)?.promoteForegroundWithMicrophone(false)

        if (diagnostic != null) {
            scope.launch {
                app.preferences.saveLastRecordingDiagnostic(
                    source = diagnostic.sourceUsed,
                    peakAmplitude = diagnostic.peakAmplitude,
                    wasSilent = diagnostic.wasSilent,
                    dspBypassApplied = diagnostic.dspBypassApplied,
                    gainUsed = diagnostic.gainUsed,
                )
            }
        }
        if (entity != null) {
            scope.launch {
                app.repository.saveRecording(entity)
            }
        }
    }

    fun answerCall() {
        cancelAutoAnswer()
        val app = SwiftDialApplication.instance
        app.incomingRingerManager.stopRinging()

        if (_callState.value.isPreview) {
            _callState.value = _callState.value.copy(
                phase = ActiveCallPhase.ACTIVE,
                connectedAtElapsedMs = SystemClock.elapsedRealtime(),
                autoAnswerRemainingSec = null,
            )
            refreshHeadsUpNotification()
            return
        }
        runCatching { currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY) }
    }

    fun declineOrEndCall() {
        cancelAutoAnswer()
        val app = SwiftDialApplication.instance
        app.incomingRingerManager.stopRinging()

        if (_callState.value.isPreview) {
            finishAndSaveRecordingIfActive()
            CallNotificationHelper.cancelCallNotification(app)
            _callState.value = ActiveCallUiState()
            return
        }

        val call = currentCall ?: return
        runCatching {
            if (readCallState(call) == Call.STATE_RINGING) {
                call.reject(false, null)
            } else {
                call.disconnect()
            }
        }
    }

    /**
     * Rejects the incoming call and opens the default SMS app pre-filled with the quick reply
     * (zero SEND_SMS permission required).
     */
    fun rejectWithSms(message: String) {
        cancelAutoAnswer()
        val app = SwiftDialApplication.instance
        app.incomingRingerManager.stopRinging()
        val number = _callState.value.phoneNumber
        val trimmed = message.trim()

        if (_callState.value.isPreview) {
            CallNotificationHelper.cancelCallNotification(app)
            _callState.value = ActiveCallUiState()
            return
        }

        val call = currentCall
        if (call != null) {
            runCatching {
                call.reject(trimmed.isNotEmpty(), trimmed.ifEmpty { null })
            }.onFailure {
                runCatching { call.reject(false, null) }
            }
        }

        if (number.isNotBlank() && trimmed.isNotEmpty()) {
            runCatching {
                val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
                    putExtra("sms_body", trimmed)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                app.startActivity(smsIntent)
            }
        }
    }

    fun toggleMute() {
        val next = !_callState.value.isMuted
        if (_callState.value.isPreview) {
            _callState.value = _callState.value.copy(isMuted = next)
            return
        }
        val service = inCallService ?: return
        runCatching {
            service.setMuted(next)
            _callState.value = _callState.value.copy(isMuted = next)
        }
    }

    @Suppress("DEPRECATION")
    fun toggleSpeaker() {
        val nextRoute = if (_callState.value.audioRoute == CallAudioState.ROUTE_SPEAKER) {
            CallAudioState.ROUTE_EARPIECE
        } else {
            CallAudioState.ROUTE_SPEAKER
        }
        if (_callState.value.isPreview) {
            _callState.value = _callState.value.copy(audioRoute = nextRoute)
            refreshHeadsUpNotification()
            return
        }
        val service = inCallService ?: return
        runCatching {
            service.setAudioRoute(nextRoute)
            _callState.value = _callState.value.copy(audioRoute = nextRoute)
            refreshHeadsUpNotification()
        }
    }

    @Suppress("DEPRECATION")
    fun selectAudioRoute(route: Int) {
        if (_callState.value.isPreview) {
            _callState.value = _callState.value.copy(audioRoute = route)
            refreshHeadsUpNotification()
            return
        }
        val service = inCallService ?: return
        runCatching {
            service.setAudioRoute(route)
            _callState.value = _callState.value.copy(audioRoute = route)
            refreshHeadsUpNotification()
        }
    }

    fun toggleHold() {
        if (_callState.value.isPreview) {
            val next = if (_callState.value.phase == ActiveCallPhase.HOLDING) {
                ActiveCallPhase.ACTIVE
            } else {
                ActiveCallPhase.HOLDING
            }
            _callState.value = _callState.value.copy(phase = next)
            refreshHeadsUpNotification()
            return
        }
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
        if (_callState.value.isPreview) return
        runCatching { currentCall?.playDtmfTone(digit) }
    }

    fun stopDtmf() {
        if (_callState.value.isPreview) return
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
            val useFullScreen = !state.isPreview && !popupEnabled && !isAppInForeground
            val service = inCallService as? SwiftInCallService
            if (!state.isPreview && service != null) {
                service.refreshForegroundNotification(useFullScreenIntent = useFullScreen)
            } else {
                CallNotificationHelper.updateActiveNotification(
                    context = app,
                    callState = state,
                    isRecording = isRecording,
                    useFullScreenIntent = false,
                    allowCallStyle = false,
                )
            }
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
