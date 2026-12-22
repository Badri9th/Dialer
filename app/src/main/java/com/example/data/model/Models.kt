package com.example.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class ContactAccount(
    val key: String,
    val label: String,
    val accountType: String,
    val contactCount: Int,
) {
    val isAll: Boolean get() = key == ALL_KEY
    val isGoogle: Boolean get() = accountType.equals("com.google", ignoreCase = true)

    companion object {
        const val ALL_KEY = "ALL"

        fun makeKey(accountType: String, accountName: String): String =
            "${accountType.trim()}|${accountName.trim()}"

        fun friendlyLabel(accountType: String, accountName: String): String {
            val typeLower = accountType.lowercase()
            val name = accountName.trim()
            return when {
                typeLower == "com.google" && name.isNotBlank() -> name
                name.isBlank() ||
                    typeLower.contains("local") ||
                    typeLower.contains("phone") ||
                    typeLower.contains("device") ||
                    typeLower == "vnd.sec.contact.phone" -> "Phone"
                typeLower.contains("sim") || typeLower.contains("icc") || typeLower.contains("usim") ->
                    if (name.contains("sim", ignoreCase = true)) name else "SIM · $name"
                typeLower.contains("whatsapp") -> "WhatsApp"
                typeLower.contains("telegram") -> "Telegram"
                name.isNotBlank() -> name
                else -> accountType.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            }
        }
    }
}

@Immutable
data class DialerContact(
    val id: Long,
    val displayName: String,
    val phoneNumber: String,
    val normalizedNumber: String,
    val phoneTypeLabel: String,
    val isStarred: Boolean,
    val t9NameIndex: String,
    val photoUri: String? = null,
    val accountKeys: Set<String> = emptySet(),
)

enum class CallDirection {
    INCOMING,
    OUTGOING,
    MISSED,
    REJECTED,
    BLOCKED,
}

@Immutable
data class CallLogEntry(
    val id: Long,
    val phoneNumber: String,
    val normalizedNumber: String,
    val cachedName: String?,
    val direction: CallDirection,
    val timestampMs: Long,
    val durationSeconds: Long,
)

@Immutable
data class RecordingUiItem(
    val id: Long,
    val phoneNumber: String,
    val normalizedNumber: String,
    val contactName: String,
    val filePath: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val createdAt: Long,
    val callType: String,
    val audioSourceUsed: String,
    val isFavorite: Boolean,
)

@Immutable
data class ContactRecordingGroup(
    val normalizedNumber: String,
    val displayName: String,
    val phoneNumber: String,
    val recordings: List<RecordingUiItem>,
    val totalDurationMs: Long,
)

@Immutable
data class PermissionsStatus(
    val hasCallPhone: Boolean = false,
    val hasReadCallLog: Boolean = false,
    val hasReadContacts: Boolean = false,
    val hasRecordAudio: Boolean = false,
    val hasReadPhoneState: Boolean = false,
    val hasNotifications: Boolean = true,
    val hasInstallPackages: Boolean = true,
    val isDefaultDialer: Boolean = false,
) {
    val allCoreGranted: Boolean
        get() = hasCallPhone && hasReadCallLog && hasReadContacts && hasRecordAudio && hasReadPhoneState
}

@Immutable
data class SimAccountInfo(
    val id: String,
    val label: String,
    val slotNumber: Int,
    val carrierHint: String = "",
    val accentColorArgb: Int? = null,
)

object QuickSmsReplies {
    val presets: List<String> = listOf(
        "Can't talk right now. I'll call you back.",
        "In a meeting — text me if urgent.",
        "On my way!",
        "Please call me back later.",
    )
}

@Immutable
data class CountryDialCode(
    val iso: String,
    val name: String,
    val callingCode: String,
    val trunkPrefix: String = "0",
)

object CountryDialCodes {
    val all: List<CountryDialCode> = listOf(
        CountryDialCode("IN", "India", "+91", "0"),
        CountryDialCode("US", "United States", "+1", "1"),
        CountryDialCode("CA", "Canada", "+1", "1"),
        CountryDialCode("GB", "United Kingdom", "+44", "0"),
        CountryDialCode("AE", "United Arab Emirates", "+971", "0"),
        CountryDialCode("AU", "Australia", "+61", "0"),
        CountryDialCode("SA", "Saudi Arabia", "+966", "0"),
        CountryDialCode("SG", "Singapore", "+65", ""),
        CountryDialCode("MY", "Malaysia", "+60", "0"),
        CountryDialCode("PK", "Pakistan", "+92", "0"),
        CountryDialCode("BD", "Bangladesh", "+880", "0"),
        CountryDialCode("NP", "Nepal", "+977", "0"),
        CountryDialCode("LK", "Sri Lanka", "+94", "0"),
        CountryDialCode("DE", "Germany", "+49", "0"),
        CountryDialCode("FR", "France", "+33", "0"),
        CountryDialCode("IT", "Italy", "+39", ""),
        CountryDialCode("ES", "Spain", "+34", ""),
        CountryDialCode("NL", "Netherlands", "+31", "0"),
        CountryDialCode("JP", "Japan", "+81", "0"),
        CountryDialCode("KR", "South Korea", "+82", "0"),
        CountryDialCode("CN", "China", "+86", "0"),
        CountryDialCode("ID", "Indonesia", "+62", "0"),
        CountryDialCode("PH", "Philippines", "+63", "0"),
        CountryDialCode("TH", "Thailand", "+66", "0"),
        CountryDialCode("VN", "Vietnam", "+84", "0"),
        CountryDialCode("BR", "Brazil", "+55", "0"),
        CountryDialCode("MX", "Mexico", "+52", "0"),
        CountryDialCode("ZA", "South Africa", "+27", "0"),
        CountryDialCode("NG", "Nigeria", "+234", "0"),
        CountryDialCode("KE", "Kenya", "+254", "0"),
        CountryDialCode("EG", "Egypt", "+20", "0"),
        CountryDialCode("RU", "Russia", "+7", "8"),
        CountryDialCode("TR", "Turkey", "+90", "0"),
        CountryDialCode("NZ", "New Zealand", "+64", "0"),
        CountryDialCode("IE", "Ireland", "+353", "0"),
        CountryDialCode("CH", "Switzerland", "+41", "0"),
        CountryDialCode("SE", "Sweden", "+46", "0"),
        CountryDialCode("QA", "Qatar", "+974", ""),
        CountryDialCode("KW", "Kuwait", "+965", ""),
        CountryDialCode("OM", "Oman", "+968", ""),
    )

    fun byIso(iso: String): CountryDialCode {
        return all.firstOrNull { it.iso.equals(iso, ignoreCase = true) } ?: all.first()
    }
}


