package com.example.telecom

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.SwiftDialApplication
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SwiftInCallService : InCallService() {

    private val serviceExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.w("SwiftInCallService", "Unhandled service coroutine error: ${throwable.message}", throwable)
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + serviceExceptionHandler)

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            super.onStateChanged(call, state)
            CallStateManager.onCallStateChanged(call, state)
            updateForegroundNotification(useFullScreenIntent = false)
        }
    }

    override fun onCreate() {
        super.onCreate()
        CallStateManager.attachService(this)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        runCatching { call.registerCallback(callCallback) }
        val number = call.details?.handle?.schemeSpecificPart.orEmpty()
        CallStateManager.onCallAdded(call)

        serviceScope.launch {
            val app = SwiftDialApplication.instance
            // Skip waking the screen for blocked incoming numbers.
            val state = CallStateManager.callState.value
            val isIncoming = state.phase == ActiveCallPhase.RINGING
            if (isIncoming && app.repository.isBlocked(number)) {
                return@launch
            }

            val popupEnabled = app.preferences.settingsFlow.first().backgroundCallPopupEnabled
            val shouldPopFullScreen = !isIncoming || CallStateManager.isAppInForeground || !popupEnabled

            updateForegroundNotification(useFullScreenIntent = shouldPopFullScreen && !CallStateManager.isAppInForeground)

            if (shouldPopFullScreen && state.hasCall) {
                val intent = Intent(this@SwiftInCallService, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(MainActivity.EXTRA_OPEN_ACTIVE_CALL, true)
                }
                runCatching { startActivity(intent) }
            }
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        runCatching { call.unregisterCallback(callCallback) }
        CallStateManager.onCallRemoved(call)
        if (!CallStateManager.hasAnyCall) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        }
    }

    @Deprecated("Deprecated in Android API 34, kept for broad Telecom compatibility")
    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)
        CallStateManager.updateAudioState(audioState)
    }

    override fun onDestroy() {
        CallStateManager.detachService()
        super.onDestroy()
    }

    /**
     * Synchronously promotes this InCallService to include FOREGROUND_SERVICE_TYPE_MICROPHONE
     * BEFORE MediaRecorder.start() runs so Android 12/13 never silences call recording.
     */
    fun promoteForegroundWithMicrophone(includeMicrophone: Boolean) {
        refreshForegroundNotification(
            useFullScreenIntent = false,
            forceIncludeMicrophone = includeMicrophone,
        )
    }

    fun refreshForegroundNotification(
        useFullScreenIntent: Boolean,
        forceIncludeMicrophone: Boolean = false,
    ) {
        updateForegroundNotification(
            useFullScreenIntent = useFullScreenIntent,
            forceIncludeMicrophone = forceIncludeMicrophone,
        )
    }

    private fun updateForegroundNotification(
        useFullScreenIntent: Boolean,
        forceIncludeMicrophone: Boolean = false,
    ) {
        val state = CallStateManager.callState.value
        if (!state.hasCall || state.isPreview) return
        val isRecording = forceIncludeMicrophone || SwiftDialApplication.instance.recorderManager.state.value.isRecording

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        val includeMicType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && isRecording && hasMic

        // Attempt 1: Full CallStyle notification via startForeground (preferred for Android 12+).
        val primaryStarted = startForegroundSafely(
            state = state,
            isRecording = isRecording,
            useFullScreenIntent = useFullScreenIntent,
            allowCallStyle = true,
            includeMicType = includeMicType,
        )
        if (primaryStarted) return

        // Attempt 2: Retry without MICROPHONE FGS type in case Android rejected mic promotion.
        if (includeMicType) {
            val phoneOnlyStarted = startForegroundSafely(
                state = state,
                isRecording = isRecording,
                useFullScreenIntent = useFullScreenIntent,
                allowCallStyle = true,
                includeMicType = false,
            )
            if (phoneOnlyStarted) return
        }

        // Attempt 3: Standard high-priority call notification via startForeground (no CallStyle).
        val standardFgStarted = startForegroundSafely(
            state = state,
            isRecording = isRecording,
            useFullScreenIntent = useFullScreenIntent,
            allowCallStyle = false,
            includeMicType = false,
        )
        if (standardFgStarted) return

        // Attempt 4: Non-foreground standard notification fallback so user still sees controls.
        CallNotificationHelper.updateActiveNotification(
            context = this,
            callState = state,
            isRecording = isRecording,
            useFullScreenIntent = false,
            allowCallStyle = false,
        )
    }

    private fun startForegroundSafely(
        state: ActiveCallUiState,
        isRecording: Boolean,
        useFullScreenIntent: Boolean,
        allowCallStyle: Boolean,
        includeMicType: Boolean,
    ): Boolean {
        return runCatching {
            val notification = CallNotificationHelper.buildCallNotification(
                context = this,
                callState = state,
                isRecording = isRecording,
                useFullScreenIntent = useFullScreenIntent,
                allowCallStyle = allowCallStyle,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                if (includeMicType) {
                    type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
                startForeground(CallNotificationHelper.NOTIFICATION_ID_CALL, notification, type)
            } else {
                startForeground(CallNotificationHelper.NOTIFICATION_ID_CALL, notification)
            }
        }.onFailure { err ->
            Log.w(
                "SwiftInCallService",
                "startForeground failed (callStyle=$allowCallStyle, mic=$includeMicType): ${err.message}",
            )
        }.isSuccess
    }
}
