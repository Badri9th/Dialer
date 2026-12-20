package com.example.util

import com.example.data.model.DialerContact

/**
 * Ultra-fast pre-indexed T9 search engine so keypad matching stays instantaneous even
 * with thousands of device contacts.
 */
object T9SearchEngine {

    private val charMap: Map<Char, Char> = mapOf(
        'a' to '2', 'b' to '2', 'c' to '2',
        'd' to '3', 'e' to '3', 'f' to '3',
        'g' to '4', 'h' to '4', 'i' to '4',
        'j' to '5', 'k' to '5', 'l' to '5',
        'm' to '6', 'n' to '6', 'o' to '6',
        'p' to '7', 'q' to '7', 'r' to '7', 's' to '7',
        't' to '8', 'u' to '8', 'v' to '8',
        'w' to '9', 'x' to '9', 'y' to '9', 'z' to '9',
    )

    fun toT9Digits(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text.lowercase()) {
            when {
                ch.isDigit() -> sb.append(ch)
                ch in charMap -> sb.append(charMap[ch])
                ch == ' ' -> sb.append(' ')
            }
        }
        return sb.toString()
    }

    fun match(contacts: List<DialerContact>, rawQuery: String, limit: Int = 8): List<DialerContact> {
        val query = rawQuery.filter { it.isDigit() }
        if (query.isEmpty()) return emptyList()

        val prefixMatches = mutableListOf<DialerContact>()
        val wordMatches = mutableListOf<DialerContact>()
        val numberMatches = mutableListOf<DialerContact>()

        for (contact in contacts) {
            val numberDigits = contact.normalizedNumber
            when {
                contact.t9NameIndex.startsWith(query) -> prefixMatches.add(contact)
                contact.t9NameIndex.contains(" $query") -> wordMatches.add(contact)
                numberDigits.contains(query) || contact.phoneNumber.filter { it.isDigit() }.contains(query) ->
                    numberMatches.add(contact)
                contact.t9NameIndex.contains(query) -> wordMatches.add(contact)
            }
            if (prefixMatches.size + wordMatches.size + numberMatches.size >= limit * 2) break
        }

        return (prefixMatches + wordMatches + numberMatches)
            .distinctBy { it.normalizedNumber }
            .take(limit)
    }
}
