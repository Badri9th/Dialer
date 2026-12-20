package com.example.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Handles interactive call notification actions (Answer, Hang up, Speaker, Cancel Auto-Answer)
 * directly in the background without forcing the user out of their active app.
 */
class CallActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ANSWER -> CallStateManager.answerCall()
            ACTION_DECLINE_OR_END -> CallStateManager.declineOrEndCall()
            ACTION_TOGGLE_SPEAKER -> CallStateManager.toggleSpeaker()
            ACTION_CANCEL_AUTO_ANSWER -> CallStateManager.cancelAutoAnswer()
        }
    }

    companion object {
        const val ACTION_ANSWER = "com.example.telecom.ACTION_ANSWER"
        const val ACTION_DECLINE_OR_END = "com.example.telecom.ACTION_DECLINE_OR_END"
        const val ACTION_TOGGLE_SPEAKER = "com.example.telecom.ACTION_TOGGLE_SPEAKER"
        const val ACTION_CANCEL_AUTO_ANSWER = "com.example.telecom.ACTION_CANCEL_AUTO_ANSWER"
    }
}
