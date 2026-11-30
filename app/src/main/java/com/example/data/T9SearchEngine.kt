package com.example.data

/**
 * Ranked T9 dialpad search result with exact character highlight indices for both
 * the contact's display name and matched phone number.
 */
data class T9ContactMatch(
    val contact: ContactItem,
    val matchedPhoneNumber: String,
    val phoneLabel: String,
    val nameHighlightIndices: Set<Int> = emptySet(),
    val numberHighlightIndices: Set<Int> = emptySet(),
    val rankScore: Int = 0
)

/**
 * Precomputed immutable T9 index built once per contact list change (off the UI thread) so
 * per-keystroke dialpad searches avoid all per-contact StringBuilder / array allocations.
 */
class T9ContactIndex internal constructor(
    internal val entries: List<IndexedContact>
) {
    internal data class IndexedPhone(
        val rawNumber: String,
        val label: String,
        val digits: String,
        val indexMap: IntArray
    )

    internal data class IndexedContact(
        val contact: ContactItem,
        val lowercaseName: String,
        val nameT9: String,
        val nameOriginalIndices: IntArray,
        val wordInitialPositions: IntArray,
        val initialsT9: String,
        val phones: List<IndexedPhone>
    )

    val isEmpty: Boolean
        get() = entries.isEmpty()

    companion object {
        val EMPTY = T9ContactIndex(emptyList())
    }
}

/**
 * Pure-Kotlin ITU E.161 T9 keypad search engine supporting:
 * 1. Name word-prefix T9 matching (e.g., "324" -> "Fahim" or "Md Fahim")
 * 2. Multi-word initials T9 matching (e.g., "63" -> "Md Fahim")
 * 3. Phone number digit matching across all numbers on multi-number contacts
 * 4. Mid-word T9 name substring matching
 *
 * Uses [buildIndex] + [searchIndexed] for zero-lag background filtering on rapid dialpad typing.
 */
object T9SearchEngine {

    fun charToT9Digit(ch: Char): Char? = when (ch.lowercaseChar()) {
        '0' -> '0'
        '1' -> '1'
        '2', 'a', 'b', 'c' -> '2'
        '3', 'd', 'e', 'f' -> '3'
        '4', 'g', 'h', 'i' -> '4'
        '5', 'j', 'k', 'l' -> '5'
        '6', 'm', 'n', 'o' -> '6'
        '7', 'p', 'q', 'r', 's' -> '7'
        '8', 't', 'u', 'v' -> '8'
        '9', 'w', 'x', 'y', 'z' -> '9'
        else -> null
    }

    fun buildIndex(contacts: List<ContactItem>): T9ContactIndex {
        if (contacts.isEmpty()) return T9ContactIndex.EMPTY
        val indexed = ArrayList<T9ContactIndex.IndexedContact>(contacts.size)
        for (contact in contacts) {
            val name = contact.name
            val t9Builder = StringBuilder(name.length)
            val originalIndices = IntArray(name.length)
            val wordStarts = ArrayList<Int>(4)
            var count = 0
            var prevWasAlphaNum = false
            for (i in name.indices) {
                val digit = charToT9Digit(name[i])
                if (digit != null) {
                    val startOfWord = !prevWasAlphaNum
                    t9Builder.append(digit)
                    originalIndices[count] = i
                    if (startOfWord) {
                        wordStarts.add(count)
                    }
                    count++
                    prevWasAlphaNum = true
                } else {
                    prevWasAlphaNum = false
                }
            }
            val nameT9 = t9Builder.toString()
            val trimmedOriginal = if (count == originalIndices.size) originalIndices else originalIndices.copyOf(count)
            val wordPositions = IntArray(wordStarts.size) { idx -> wordStarts[idx] }
            val initialsBuilder = StringBuilder(wordPositions.size)
            for (pos in wordPositions) {
                initialsBuilder.append(nameT9[pos])
            }

            val rawPhones = contact.phoneNumbers.ifEmpty {
                listOf(ContactPhoneEntry(contact.phoneNumber, "Mobile"))
            }
            val indexedPhones = ArrayList<T9ContactIndex.IndexedPhone>(rawPhones.size)
            for (entry in rawPhones) {
                val raw = entry.number
                val digitsBuilder = StringBuilder(raw.length)
                val map = IntArray(raw.length)
                var dCount = 0
                for (i in raw.indices) {
                    if (raw[i].isDigit()) {
                        digitsBuilder.append(raw[i])
                        map[dCount] = i
                        dCount++
                    }
                }
                indexedPhones.add(
                    T9ContactIndex.IndexedPhone(
                        rawNumber = raw,
                        label = entry.label,
                        digits = digitsBuilder.toString(),
                        indexMap = if (dCount == map.size) map else map.copyOf(dCount)
                    )
                )
            }

            indexed.add(
                T9ContactIndex.IndexedContact(
                    contact = contact,
                    lowercaseName = name.lowercase(),
                    nameT9 = nameT9,
                    nameOriginalIndices = trimmedOriginal,
                    wordInitialPositions = wordPositions,
                    initialsT9 = initialsBuilder.toString(),
                    phones = indexedPhones
                )
            )
        }
        return T9ContactIndex(indexed)
    }

    fun search(rawQuery: String, contacts: List<ContactItem>, limit: Int = Int.MAX_VALUE): List<T9ContactMatch> {
        val queryDigits = rawQuery.filter { it.isDigit() }
        if (queryDigits.isEmpty() || contacts.isEmpty()) return emptyList()
        return searchIndexed(queryDigits, buildIndex(contacts), limit)
    }

    fun searchIndexed(
        rawQuery: String,
        index: T9ContactIndex,
        limit: Int = Int.MAX_VALUE
    ): List<T9ContactMatch> {
        val queryDigits = rawQuery.filter { it.isDigit() }
        if (queryDigits.isEmpty() || index.isEmpty) return emptyList()

        val results = ArrayList<Pair<String, T9ContactMatch>>(32)

        for (item in index.entries) {
            val nameMatch = matchIndexedName(item, queryDigits)
            val phoneMatch = matchIndexedPhone(item, queryDigits)
            if (nameMatch == null && phoneMatch == null) continue

            val bestScore = maxOf(nameMatch?.first ?: 0, phoneMatch?.score ?: 0) +
                if (item.contact.isFavorite) 25 else 0

            val chosenNumber = phoneMatch?.rawNumber ?: item.contact.phoneNumber
            val chosenLabel = phoneMatch?.label ?: item.phones.firstOrNull()?.label.orEmpty()

            results.add(
                item.lowercaseName to T9ContactMatch(
                    contact = item.contact,
                    matchedPhoneNumber = chosenNumber,
                    phoneLabel = chosenLabel,
                    nameHighlightIndices = nameMatch?.second ?: emptySet(),
                    numberHighlightIndices = phoneMatch?.highlightIndices ?: emptySet(),
                    rankScore = bestScore
                )
            )
        }

        if (results.size > 1) {
            results.sortWith(
                compareByDescending<Pair<String, T9ContactMatch>> { it.second.rankScore }
                    .thenBy { it.first }
            )
        }

        val capped = results.size.coerceAtMost(limit)
        return List(capped) { results[it].second }
    }

    private fun matchIndexedName(
        item: T9ContactIndex.IndexedContact,
        queryDigits: String
    ): Pair<Int, Set<Int>>? {
        val t9String = item.nameT9
        if (t9String.length < queryDigits.length) return null
        val originalIndices = item.nameOriginalIndices

        // 1. Primary word-prefix match (index 0 in name)
        if (t9String.startsWith(queryDigits)) {
            return 1000 to collectRangeIndices(originalIndices, 0, queryDigits.length)
        }

        // 2. Any subsequent word-prefix match (e.g., "324" in "Md Fahim")
        val wordPositions = item.wordInitialPositions
        for (idx in wordPositions.indices) {
            val wordPos = wordPositions[idx]
            if (wordPos > 0 && t9String.startsWith(queryDigits, startIndex = wordPos)) {
                return 860 to collectRangeIndices(originalIndices, wordPos, queryDigits.length)
            }
        }

        // 3. Multi-word initials match (e.g., "63" -> "Md Fahim" or "53" -> "John Doe")
        if (queryDigits.length >= 2 && wordPositions.size >= queryDigits.length) {
            val initialsIdx = item.initialsT9.indexOf(queryDigits)
            if (initialsIdx >= 0) {
                val indices = HashSet<Int>(queryDigits.length * 2)
                for (offset in 0 until queryDigits.length) {
                    indices.add(originalIndices[wordPositions[initialsIdx + offset]])
                }
                return (if (initialsIdx == 0) 780 else 720) to indices
            }
        }

        // 4. General substring match inside T9 name
        val subIdx = t9String.indexOf(queryDigits)
        if (subIdx >= 0) {
            return 380 to collectRangeIndices(originalIndices, subIdx, queryDigits.length)
        }

        return null
    }

    private fun collectRangeIndices(source: IntArray, start: Int, length: Int): Set<Int> {
        val set = HashSet<Int>(length * 2)
        for (i in start until (start + length)) {
            set.add(source[i])
        }
        return set
    }

    private data class PhoneMatchResult(
        val rawNumber: String,
        val label: String,
        val score: Int,
        val highlightIndices: Set<Int>
    )

    private fun matchIndexedPhone(
        item: T9ContactIndex.IndexedContact,
        queryDigits: String
    ): PhoneMatchResult? {
        var best: PhoneMatchResult? = null
        for (phone in item.phones) {
            if (phone.digits.length < queryDigits.length) continue
            val matchStart = phone.digits.indexOf(queryDigits)
            if (matchStart < 0) continue

            val score = when {
                matchStart == 0 -> 680
                phone.digits.endsWith(queryDigits) -> 600
                else -> 520
            }

            if (best == null || score > best.score) {
                val highlightIndices = collectRangeIndices(phone.indexMap, matchStart, queryDigits.length)
                best = PhoneMatchResult(phone.rawNumber, phone.label, score, highlightIndices)
            }
        }
        return best
    }
}

/**
 * Safely extracts a dialable phone number from device clipboard text while rejecting URLs,
 * OTP/verification sentences, emails, or arbitrary multi-word prose.
 */
object ClipboardPhoneParser {
    private val ALLOWED_PHONE_CHARS = setOf('+', '-', ' ', '(', ')', '.', '*', '#', '\u00A0')

    fun extractPhoneNumber(rawClipboardText: String?): String? {
        val trimmed = rawClipboardText?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.length > 40) return null
        if (trimmed.contains('\n') || trimmed.contains('\r')) return null
        if (trimmed.contains("://") || trimmed.contains('@')) return null

        // Strip common "tel:" prefix if copied from a link
        val cleanedInput = trimmed.removePrefix("tel:").removePrefix("TEL:").trim()
        if (cleanedInput.isEmpty()) return null

        // Reject if it contains letters (e.g., "OTP 123456" or "Call me at 017...")
        if (cleanedInput.any { !it.isDigit() && it !in ALLOWED_PHONE_CHARS }) return null

        val leadingPlus = cleanedInput.startsWith("+")
        val dialable = buildString {
            if (leadingPlus) append('+')
            for (ch in cleanedInput) {
                if (ch.isDigit() || ch == '*' || ch == '#') {
                    append(ch)
                }
            }
        }.take(24)

        val digitCount = dialable.count { it.isDigit() }
        // Accept standard local/international phone numbers & short codes (5..18 digits)
        if (digitCount !in 5..18) return null
        // Reject pure date-like strings such as "2026-11-30" or "30.11.2026"
        if (Regex("""^\d{4}[-/.]\d{2}[-/.]\d{2}$""").matches(cleanedInput) ||
            Regex("""^\d{2}[-/.]\d{2}[-/.]\d{4}$""").matches(cleanedInput)
        ) {
            return null
        }
        return dialable
    }
}
