package com.example.audio

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager

/**
 * Privacy-minimal optional Accessibility Service helper for stock Android 12/13 call-audio
 * compatibility on direct APK installs.
 *
 * Intentionally reads NO window content, NO notifications, NO text, and NO UI events.
 */
class CallAudioHelperService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally no-op: this helper never reads screen content or user input.
    }

    override fun onInterrupt() {
        // Intentionally no-op.
    }

    override fun onDestroy() {
        isConnected = false
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isConnected: Boolean = false
            private set

        fun isEnabled(context: Context): Boolean {
            if (isConnected) return true
            val component = ComponentName(context, CallAudioHelperService::class.java)
            val flattened = component.flattenToString()
            val shortFlattened = component.flattenToShortString()

            val enabledViaManager = runCatching {
                val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
                manager?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                    ?.any { info ->
                        val id = info.id
                        id.equals(flattened, ignoreCase = true) ||
                            id.equals(shortFlattened, ignoreCase = true) ||
                            (info.resolveInfo?.serviceInfo?.packageName == context.packageName &&
                                info.resolveInfo?.serviceInfo?.name == CallAudioHelperService::class.java.name)
                    } == true
            }.getOrDefault(false)

            if (enabledViaManager) return true

            return runCatching {
                val raw = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                ).orEmpty()
                raw.split(':').any { entry ->
                    entry.equals(flattened, ignoreCase = true) ||
                        entry.equals(shortFlattened, ignoreCase = true)
                }
            }.getOrDefault(false)
        }
    }
}
