package com.example.telecom

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telecom.CallAudioState
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

object CallNotificationHelper {
    const val CHANNEL_INCOMING_CALLS = "swiftdial_incoming_calls"
    const val CHANNEL_ONGOING_CALLS = "swiftdial_ongoing_calls"
    const val CHANNEL_RECORDING = "swiftdial_silent_recording"
    const val NOTIFICATION_ID_CALL = 4101

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        // Incoming heads-up channel — sound/vibration handled deterministically by IncomingRingerManager
        // (no setSound(null) forced on ongoing silence flags, high priority pop-up over other apps).
        val incomingChannel = NotificationChannel(
            CHANNEL_INCOMING_CALLS,
            "Incoming Calls",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Heads-up incoming call alerts with Pick up and Hang up actions"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
            setSound(null, null) // Avoids double-ringing alongside IncomingRingerManager
        }

        // Ongoing call channel — strictly silent so active calls & recording have ZERO beeps/prompts.
        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING_CALLS,
            context.getString(R.string.notification_channel_calls),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_calls_desc)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val recChannel = NotificationChannel(
            CHANNEL_RECORDING,
            context.getString(R.string.notification_channel_recording),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notification_channel_recording_desc)
            setSound(null, null)
            enableVibration(false)
        }

        manager.createNotificationChannel(incomingChannel)
        manager.createNotificationChannel(ongoingChannel)
        manager.createNotificationChannel(recChannel)
    }

    fun buildCallNotification(
        context: Context,
        callState: ActiveCallUiState,
        isRecording: Boolean,
        useFullScreenIntent: Boolean,
    ): Notification {
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_ACTIVE_CALL, true)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val isRinging = callState.phase == ActiveCallPhase.RINGING
        val channelId = if (isRinging) CHANNEL_INCOMING_CALLS else CHANNEL_ONGOING_CALLS

        val statusLabel = when {
            isRinging && callState.autoAnswerRemainingSec != null ->
                "Auto-answering in ${callState.autoAnswerRemainingSec}s..."
            isRinging && callState.isPreview -> "Incoming call (Test Preview)"
            isRinging -> "Incoming call"
            callState.phase == ActiveCallPhase.DIALING -> "Calling..."
            callState.phase == ActiveCallPhase.ACTIVE -> if (isRecording) "Ongoing · Silent rec" else "Ongoing call"
            callState.phase == ActiveCallPhase.HOLDING -> "On hold"
            callState.phase == ActiveCallPhase.DISCONNECTED -> "Call ended"
            else -> "Call"
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(
                if (isRinging) android.R.drawable.sym_call_incoming else android.R.drawable.sym_call_outgoing,
            )
            .setContentTitle(callState.contactName.ifBlank { callState.phoneNumber.ifBlank { "Active call" } })
            .setContentText(statusLabel)
            .setSubText(
                if (callState.phoneNumber.isNotBlank() && callState.contactName != callState.phoneNumber) {
                    callState.phoneNumber
                } else {
                    null
                },
            )
            .setOngoing(true)
            .setSilent(!isRinging)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPendingIntent)

        if (isRinging) {
            val answerPI = actionPendingIntent(context, CallActionReceiver.ACTION_ANSWER, 101)
            val declinePI = actionPendingIntent(context, CallActionReceiver.ACTION_DECLINE_OR_END, 102)
            builder.addAction(
                NotificationCompat.Action.Builder(
                    android.R.drawable.ic_menu_call,
                    "Pick up",
                    answerPI,
                ).build(),
            )
            builder.addAction(
                NotificationCompat.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Hang up",
                    declinePI,
                ).build(),
            )
            if (callState.autoAnswerRemainingSec != null) {
                val cancelAutoPI = actionPendingIntent(context, CallActionReceiver.ACTION_CANCEL_AUTO_ANSWER, 103)
                builder.addAction(
                    NotificationCompat.Action.Builder(
                        android.R.drawable.ic_menu_revert,
                        "Cancel Auto",
                        cancelAutoPI,
                    ).build(),
                )
            }
            if (useFullScreenIntent) {
                builder.setFullScreenIntent(openPendingIntent, true)
            }
        } else if (
            callState.phase == ActiveCallPhase.ACTIVE ||
            callState.phase == ActiveCallPhase.HOLDING ||
            callState.phase == ActiveCallPhase.DIALING
        ) {
            val isSpeaker = callState.audioRoute == CallAudioState.ROUTE_SPEAKER
            val speakerPI = actionPendingIntent(context, CallActionReceiver.ACTION_TOGGLE_SPEAKER, 104)
            val endPI = actionPendingIntent(context, CallActionReceiver.ACTION_DECLINE_OR_END, 105)
            builder.addAction(
                NotificationCompat.Action.Builder(
                    android.R.drawable.ic_lock_silent_mode_off,
                    if (isSpeaker) "Speaker ON" else "Speaker",
                    speakerPI,
                ).build(),
            )
            builder.addAction(
                NotificationCompat.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Hang up",
                    endPI,
                ).build(),
            )
            if (callState.phase == ActiveCallPhase.ACTIVE && callState.connectedAtElapsedMs > 0L) {
                builder.setUsesChronometer(true)
            }
        }

        return builder.build()
    }

    private fun actionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, CallActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun updateActiveNotification(
        context: Context,
        callState: ActiveCallUiState,
        isRecording: Boolean,
        useFullScreenIntent: Boolean,
    ) {
        if (!callState.hasCall) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.notify(
            NOTIFICATION_ID_CALL,
            buildCallNotification(context, callState, isRecording, useFullScreenIntent),
        )
    }

    fun cancelCallNotification(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.cancel(NOTIFICATION_ID_CALL)
    }
}
