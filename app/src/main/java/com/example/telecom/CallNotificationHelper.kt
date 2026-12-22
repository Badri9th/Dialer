package com.example.telecom

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import android.telecom.CallAudioState
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.util.PhoneUtils

object CallNotificationHelper {
    const val CHANNEL_INCOMING_CALLS = "swiftdial_incoming_calls"
    const val CHANNEL_ONGOING_CALLS = "swiftdial_ongoing_calls"
    const val CHANNEL_RECORDING = "swiftdial_silent_recording"
    const val NOTIFICATION_ID_CALL = 4101

    private const val COLOR_EMERALD_ANSWER = 0xFF10B981.toInt()
    private const val COLOR_CRIMSON_DECLINE = 0xFFEF4444.toInt()
    private const val COLOR_CALL_BLUE = 0xFF3B82F6.toInt()

    // Cohesive dual-stop gradients matching SwiftDial's ContactAvatar palette
    private val avatarGradients = listOf(
        0xFF3B82F6.toInt() to 0xFF1D4ED8.toInt(), // Cobalt
        0xFF14B8A6.toInt() to 0xFF0F766E.toInt(), // Teal
        0xFF8B5CF6.toInt() to 0xFF6D28D9.toInt(), // Violet
        0xFFEC4899.toInt() to 0xFFBE185D.toInt(), // Rose
        0xFFF97316.toInt() to 0xFFC2410C.toInt(), // Amber-Orange
        0xFF10B981.toInt() to 0xFF047857.toInt(), // Emerald
        0xFF6366F1.toInt() to 0xFF4338CA.toInt(), // Indigo
    )

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val incomingChannel = NotificationChannel(
                CHANNEL_INCOMING_CALLS,
                "Incoming Calls",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Heads-up incoming call banner with Answer and Decline actions"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(true)
                setSound(null, null) // Avoids double-ringing alongside IncomingRingerManager
            }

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
        }.onFailure {
            Log.w("CallNotificationHelper", "Failed to create notification channels: ${it.message}")
        }
    }

    fun buildCallNotification(
        context: Context,
        callState: ActiveCallUiState,
        isRecording: Boolean,
        useFullScreenIntent: Boolean,
        allowCallStyle: Boolean = true,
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
        val isActive = callState.phase == ActiveCallPhase.ACTIVE
        val channelId = if (isRinging) CHANNEL_INCOMING_CALLS else CHANNEL_ONGOING_CALLS

        val displayName = formatCallerDisplayName(callState.contactName, callState.phoneNumber)
        val hasSeparateNumber = callState.phoneNumber.isNotBlank() &&
            !callState.contactName.equals(callState.phoneNumber, ignoreCase = true)

        val statusLabel = buildString {
            when {
                isRinging && callState.autoAnswerRemainingSec != null ->
                    append("Auto-answer in ${callState.autoAnswerRemainingSec}s")
                isRinging && callState.isPreview -> append("Incoming call · Preview")
                isRinging -> append("Incoming call")
                callState.phase == ActiveCallPhase.DIALING -> append("Calling…")
                isActive && isRecording -> append("Recording silently")
                isActive -> append("Ongoing call")
                callState.phase == ActiveCallPhase.HOLDING -> append("On hold")
                callState.phase == ActiveCallPhase.DISCONNECTED -> append("Call ended")
                else -> append("Call")
            }
            if (!callState.simLabel.isNullOrBlank()) {
                append(" · ")
                append(callState.simLabel.substringBefore(" ·"))
            }
        }

        val avatarBitmap = runCatching {
            createCallerAvatarBitmap(
                name = callState.contactName,
                fallbackNumber = callState.phoneNumber,
                sizePx = 192,
            )
        }.getOrNull()

        val accentColor = when {
            isRinging -> COLOR_EMERALD_ANSWER
            isRecording -> COLOR_CRIMSON_DECLINE
            else -> COLOR_CALL_BLUE
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(if (isRinging) R.drawable.ic_stat_call_ring else R.drawable.ic_stat_call)
            .setColor(accentColor)
            .setContentTitle(displayName)
            .setContentText(if (hasSeparateNumber && isRinging) "${callState.phoneNumber} · $statusLabel" else statusLabel)
            .setOngoing(true)
            .setSilent(!isRinging)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPendingIntent)
            .setOnlyAlertOnce(!isRinging)

        if (avatarBitmap != null) {
            builder.setLargeIcon(avatarBitmap)
        }

        // Android 12–15 strictly requires CallStyle notifications to either belong to an active
        // foregroundServiceType="phoneCall" service or carry a fullScreenIntent.
        // Preview notifications and fallback paths intentionally use standard actions so they
        // never throw IllegalArgumentException on ColorOS / OxygenOS / Realme UI / AOSP.
        val shouldUseCallStyle = allowCallStyle && !callState.isPreview

        if (isRinging) {
            val answerPI = actionPendingIntent(context, CallActionReceiver.ACTION_ANSWER, 101)
            val declinePI = actionPendingIntent(context, CallActionReceiver.ACTION_DECLINE_OR_END, 102)

            val appliedCallStyle = if (shouldUseCallStyle) {
                runCatching {
                    val personBuilder = Person.Builder()
                        .setName(displayName)
                        .setImportant(true)
                    if (avatarBitmap != null) {
                        personBuilder.setIcon(IconCompat.createWithBitmap(avatarBitmap))
                    }
                    val callStyle = NotificationCompat.CallStyle
                        .forIncomingCall(personBuilder.build(), declinePI, answerPI)
                        .setAnswerButtonColorHint(COLOR_EMERALD_ANSWER)
                        .setDeclineButtonColorHint(COLOR_CRIMSON_DECLINE)
                    if (callState.autoAnswerRemainingSec != null) {
                        callStyle.setVerificationText("Auto-answer ${callState.autoAnswerRemainingSec}s")
                    } else if (!callState.simLabel.isNullOrBlank()) {
                        callStyle.setVerificationText(callState.simLabel)
                    }
                    builder.setStyle(callStyle)
                }.isSuccess
            } else {
                false
            }

            if (!appliedCallStyle) {
                builder.addAction(
                    NotificationCompat.Action.Builder(
                        R.drawable.ic_call_decline_action,
                        "Decline",
                        declinePI,
                    ).build(),
                )
                builder.addAction(
                    NotificationCompat.Action.Builder(
                        R.drawable.ic_stat_call,
                        "Answer",
                        answerPI,
                    ).build(),
                )
            }

            if (callState.autoAnswerRemainingSec != null) {
                val cancelAutoPI = actionPendingIntent(context, CallActionReceiver.ACTION_CANCEL_AUTO_ANSWER, 103)
                builder.addAction(
                    NotificationCompat.Action.Builder(
                        R.drawable.ic_call_decline_action,
                        "Cancel Auto",
                        cancelAutoPI,
                    ).build(),
                )
            }

            if (useFullScreenIntent && !callState.isPreview) {
                runCatching { builder.setFullScreenIntent(openPendingIntent, true) }
            }
        } else if (
            isActive ||
            callState.phase == ActiveCallPhase.HOLDING ||
            callState.phase == ActiveCallPhase.DIALING
        ) {
            val isSpeaker = callState.audioRoute == CallAudioState.ROUTE_SPEAKER
            val speakerPI = actionPendingIntent(context, CallActionReceiver.ACTION_TOGGLE_SPEAKER, 104)
            val endPI = actionPendingIntent(context, CallActionReceiver.ACTION_DECLINE_OR_END, 105)

            val appliedCallStyle = if (shouldUseCallStyle) {
                runCatching {
                    val personBuilder = Person.Builder()
                        .setName(displayName)
                        .setImportant(true)
                    if (avatarBitmap != null) {
                        personBuilder.setIcon(IconCompat.createWithBitmap(avatarBitmap))
                    }
                    val callStyle = NotificationCompat.CallStyle
                        .forOngoingCall(personBuilder.build(), endPI)
                        .setDeclineButtonColorHint(COLOR_CRIMSON_DECLINE)
                    if (isRecording) {
                        callStyle.setVerificationText("REC · Silent")
                    } else if (!callState.simLabel.isNullOrBlank()) {
                        callStyle.setVerificationText(callState.simLabel)
                    }
                    builder.setStyle(callStyle)
                }.isSuccess
            } else {
                false
            }

            if (!appliedCallStyle) {
                builder.addAction(
                    NotificationCompat.Action.Builder(
                        R.drawable.ic_call_decline_action,
                        "End",
                        endPI,
                    ).build(),
                )
            }

            builder.addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_call_speaker_action,
                    if (isSpeaker) "Speaker ON" else "Speaker",
                    speakerPI,
                ).build(),
            )

            if (isActive && callState.connectedAtElapsedMs > 0L) {
                val elapsedMs = (SystemClock.elapsedRealtime() - callState.connectedAtElapsedMs).coerceAtLeast(0L)
                builder.setWhen(System.currentTimeMillis() - elapsedMs)
                    .setUsesChronometer(true)
                    .setShowWhen(true)
            } else {
                builder.setShowWhen(false)
            }
        }

        return builder.build()
    }

    /**
     * Converts shouty ALL-CAPS contact labels (e.g. "KALAISELVI SEENIVASAN") into clean
     * Title Case while leaving mixed-case names and phone numbers untouched.
     */
    private fun formatCallerDisplayName(contactName: String, phoneNumber: String): String {
        val raw = contactName.ifBlank { phoneNumber.ifBlank { "Active call" } }.trim()
        val letters = raw.filter { it.isLetter() }
        val isAllUpper = letters.length >= 4 && letters.all { it.isUpperCase() }
        if (!isAllUpper) return raw
        return raw.lowercase().split(Regex("\\s+")).joinToString(" ") { word ->
            word.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
        }
    }

    /**
     * Generates a sharp circular gradient initials avatar so the notification card looks
     * modern and cohesive across Android 12–15 OEM skins.
     */
    private fun createCallerAvatarBitmap(
        name: String,
        fallbackNumber: String,
        sizePx: Int,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = sizePx / 2f

        val key = (name.ifBlank { fallbackNumber }).hashCode()
        val (startColor, endColor) = avatarGradients[(key and 0x7FFFFFFF) % avatarGradients.size]

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, sizePx.toFloat(), sizePx.toFloat(),
                startColor, endColor,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(radius, radius, radius, bgPaint)

        // Subtle luminous inner border for crisp separation on dark notification shades
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.03f
            color = Color.argb(68, 255, 255, 255)
        }
        canvas.drawCircle(radius, radius, radius - ringPaint.strokeWidth / 2f, ringPaint)

        val initials = PhoneUtils.getInitials(name, fallbackNumber)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = sizePx * if (initials.length <= 1) 0.44f else 0.36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.02f
        }
        val fontMetrics = textPaint.fontMetrics
        val baselineY = radius - (fontMetrics.ascent + fontMetrics.descent) / 2f
        canvas.drawText(initials, radius, baselineY, textPaint)

        return bitmap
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
        allowCallStyle: Boolean = false,
    ) {
        if (!callState.hasCall) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val safeCallStyle = allowCallStyle && !callState.isPreview
        val posted = runCatching {
            manager.notify(
                NOTIFICATION_ID_CALL,
                buildCallNotification(
                    context = context,
                    callState = callState,
                    isRecording = isRecording,
                    useFullScreenIntent = useFullScreenIntent,
                    allowCallStyle = safeCallStyle,
                ),
            )
        }
        if (posted.isFailure) {
            val error = posted.exceptionOrNull()
            Log.w("CallNotificationHelper", "Primary call notification failed, falling back: ${error?.message}")
            if (safeCallStyle) {
                runCatching {
                    manager.notify(
                        NOTIFICATION_ID_CALL,
                        buildCallNotification(
                            context = context,
                            callState = callState,
                            isRecording = isRecording,
                            useFullScreenIntent = false,
                            allowCallStyle = false,
                        ),
                    )
                }.onFailure { fallbackErr ->
                    Log.w("CallNotificationHelper", "Fallback call notification failed: ${fallbackErr.message}")
                }
            }
        }
    }

    fun cancelCallNotification(context: Context) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.cancel(NOTIFICATION_ID_CALL)
        }.onFailure {
            Log.w("CallNotificationHelper", "Cancel call notification failed: ${it.message}")
        }
    }
}
