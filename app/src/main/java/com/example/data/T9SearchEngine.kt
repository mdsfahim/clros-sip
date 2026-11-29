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
 * Pure-Kotlin ITU E.161 T9 keypad search engine supporting:
 * 1. Name word-prefix T9 matching (e.g., "324" -> "Fahim" or "Md Fahim")
 * 2. Multi-word initials T9 matching (e.g., "63" -> "Md Fahim")
 * 3. Phone number digit matching across all numbers on multi-number contacts
 * 4. Mid-word T9 name substring matching
 *
 * Returns exact character indices in the original unnormalized strings so the UI can
 * highlight the matched letters and digits cleanly.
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

    fun search(rawQuery: String, contacts: List<ContactItem>, limit: Int = Int.MAX_VALUE): List<T9ContactMatch> {
        val queryDigits = rawQuery.filter { it.isDigit() }
        if (queryDigits.isEmpty() || contacts.isEmpty()) return emptyList()

        val results = mutableListOf<T9ContactMatch>()

        for (contact in contacts) {
            val nameMatch = matchNameT9(contact.name, queryDigits)
            val phoneMatch = matchBestPhone(contact, queryDigits)

            if (nameMatch == null && phoneMatch == null) continue

            val bestScore = maxOf(nameMatch?.first ?: 0, phoneMatch?.third ?: 0) +
                if (contact.isFavorite) 25 else 0

            val chosenNumber = phoneMatch?.first ?: contact.phoneNumber
            val chosenLabel = phoneMatch?.second ?: contact.phoneNumbers.firstOrNull()?.label.orEmpty()

            results.add(
                T9ContactMatch(
                    contact = contact,
                    matchedPhoneNumber = chosenNumber,
                    phoneLabel = chosenLabel,
                    nameHighlightIndices = nameMatch?.second ?: emptySet(),
                    numberHighlightIndices = phoneMatch?.fourth ?: emptySet(),
                    rankScore = bestScore
                )
            )
        }

        return results
            .sortedWith(
                compareByDescending<T9ContactMatch> { it.rankScore }
                    .thenBy { it.contact.name.lowercase() }
            )
            .take(limit)
    }

    /**
     * Matches [queryDigits] against [name] using T9 keypad mapping.
     * Returns Pair(rankScore, matchedCharacterIndices) or null if no match.
     */
    private fun matchNameT9(name: String, queryDigits: String): Pair<Int, Set<Int>>? {
        if (name.isBlank()) return null

        // Build contiguous T9 digit sequence along with original character indices and word boundaries
        val t9Chars = StringBuilder()
        val originalIndices = IntArray(name.length)
        val isWordStart = BooleanArray(name.length)
        val wordInitialPositions = mutableListOf<Int>() // index inside t9Chars

        var count = 0
        var prevWasAlphaNum = false
        for (i in name.indices) {
            val digit = charToT9Digit(name[i])
            if (digit != null) {
                val startOfWord = !prevWasAlphaNum
                t9Chars.append(digit)
                originalIndices[count] = i
                isWordStart[count] = startOfWord
                if (startOfWord) {
                    wordInitialPositions.add(count)
                }
                count++
                prevWasAlphaNum = true
            } else {
                prevWasAlphaNum = false
            }
        }

        if (count < queryDigits.length) return null
        val t9String = t9Chars.toString()

        // 1. Primary word-prefix match (index 0 in name)
        if (t9String.startsWith(queryDigits)) {
            val indices = (0 until queryDigits.length).map { originalIndices[it] }.toSet()
            return 1000 to indices
        }

        // 2. Any subsequent word-prefix match (e.g., "324" in "Md Fahim")
        for (wordPos in wordInitialPositions) {
            if (wordPos > 0 && t9String.startsWith(queryDigits, startIndex = wordPos)) {
                val indices = (wordPos until wordPos + queryDigits.length).map { originalIndices[it] }.toSet()
                return 860 to indices
            }
        }

        // 3. Multi-word initials match (e.g., "63" -> "Md Fahim" or "53" -> "John Doe")
        if (queryDigits.length >= 2 && wordInitialPositions.size >= queryDigits.length) {
            val initialsT9 = buildString {
                wordInitialPositions.forEach { pos -> append(t9String[pos]) }
            }
            val initialsIdx = initialsT9.indexOf(queryDigits)
            if (initialsIdx >= 0) {
                val indices = (initialsIdx until initialsIdx + queryDigits.length)
                    .map { originalIndices[wordInitialPositions[it]] }
                    .toSet()
                return (if (initialsIdx == 0) 780 else 720) to indices
            }
        }

        // 4. General substring match inside T9 name
        val subIdx = t9String.indexOf(queryDigits)
        if (subIdx >= 0) {
            val indices = (subIdx until subIdx + queryDigits.length).map { originalIndices[it] }.toSet()
            return 380 to indices
        }

        return null
    }

    private data class PhoneMatchResult(
        val first: String,
        val second: String,
        val third: Int,
        val fourth: Set<Int>
    )

    /**
     * Checks all phone numbers of [contact] and returns the strongest digit match along with
     * exact character indices in the formatted phone string.
     */
    private fun matchBestPhone(contact: ContactItem, queryDigits: String): PhoneMatchResult? {
        var best: PhoneMatchResult? = null
        val entries = contact.phoneNumbers.ifEmpty {
            listOf(ContactPhoneEntry(contact.phoneNumber, "Mobile"))
        }

        for (entry in entries) {
            val raw = entry.number
            val digitsBuilder = StringBuilder()
            val indexMap = IntArray(raw.length)
            var digitCount = 0

            for (i in raw.indices) {
                if (raw[i].isDigit()) {
                    digitsBuilder.append(raw[i])
                    indexMap[digitCount] = i
                    digitCount++
                }
            }

            if (digitCount < queryDigits.length) continue
            val normalized = digitsBuilder.toString()
            val matchStart = normalized.indexOf(queryDigits)
            if (matchStart < 0) continue

            val highlightIndices = (matchStart until matchStart + queryDigits.length)
                .map { indexMap[it] }
                .toSet()

            val score = when {
                matchStart == 0 -> 680
                normalized.endsWith(queryDigits) -> 600
                else -> 520
            }

            if (best == null || score > best.third) {
                best = PhoneMatchResult(raw, entry.label, score, highlightIndices)
            }
        }

        return best
    }
}
