package com.example.telecom

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.SwiftDialApplication

class SwiftInCallService : InCallService() {

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            super.onStateChanged(call, state)
            CallStateManager.onCallStateChanged(call, state)
            updateForegroundNotification()
        }
    }

    override fun onCreate() {
        super.onCreate()
        CallStateManager.attachService(this)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        call.registerCallback(callCallback)
        CallStateManager.onCallAdded(call)
        updateForegroundNotification()

        // Bring up our ultra-fast in-call UI smoothly without any audio prompts.
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_ACTIVE_CALL, true)
        }
        runCatching { startActivity(intent) }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        call.unregisterCallback(callCallback)
        CallStateManager.onCallRemoved(call)
        stopForeground(STOP_FOREGROUND_REMOVE)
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

    private fun updateForegroundNotification() {
        val state = CallStateManager.callState.value
        if (!state.hasCall) return
        val statusLabel = when (state.phase) {
            ActiveCallPhase.RINGING -> "Incoming call"
            ActiveCallPhase.DIALING -> "Dialing..."
            ActiveCallPhase.ACTIVE -> "Ongoing call"
            ActiveCallPhase.HOLDING -> "On hold"
            ActiveCallPhase.DISCONNECTED -> "Ending call"
            ActiveCallPhase.IDLE -> "Call"
        }
        val isRecording = SwiftDialApplication.instance.recorderManager.state.value.isRecording
        val notification = CallNotificationHelper.buildCallNotification(
            context = this,
            displayName = state.contactName,
            statusLabel = statusLabel,
            isRecording = isRecording,
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                val hasMic = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && isRecording && hasMic) {
                    type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
                startForeground(CallNotificationHelper.NOTIFICATION_ID_CALL, notification, type)
            } else {
                startForeground(CallNotificationHelper.NOTIFICATION_ID_CALL, notification)
            }
        }
    }
}
