package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DialerRepository
import com.example.data.T9ContactMatch
import com.example.data.local.CallLogEntity
import com.example.ui.theme.BrandMint
import com.example.ui.theme.BrandMintOnSoft
import com.example.ui.theme.BrandMintSoft
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceMuted
import com.example.ui.theme.avatarColorForName

/**
 * Live scrollable T9 contact suggestions list displayed directly above the docked DialpadSheet
 * as the user types digits. Supports highlighted T9 letter and phone digit matches, one-tap
 * calling on the row, and inserting the contact's number into the dialpad via the trailing arrow.
 */
@Composable
fun T9DialpadSuggestionsContent(
    dialedNumber: String,
    matches: List<T9ContactMatch>,
    matchingLogs: List<CallLogEntity>,
    onClearDial: () -> Unit,
    onCallSuggestion: (number: String, displayName: String?) -> Unit,
    onFillNumber: (String) -> Unit,
    onAddNewContact: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val normalizedQuery = remember(dialedNumber) { DialerRepository.normalizeDigits(dialedNumber) }

    // Deduplicate recent call log matches against already-listed contact suggestions
    val extraRecentMatches = remember(matchingLogs, matches) {
        val coveredNumbers = matches
            .map { DialerRepository.normalizeDigits(it.matchedPhoneNumber) }
            .filter { it.isNotEmpty() }
            .toSet()
        val seenLogNumbers = HashSet<String>()
        matchingLogs.filter { log ->
            val norm = DialerRepository.normalizeDigits(log.number)
            norm.isNotEmpty() && !coveredNumbers.contains(norm) && seenLogNumbers.add(norm)
        }.take(6)
    }

    val hasExactNumberMatch = remember(normalizedQuery, matches) {
        normalizedQuery.isNotEmpty() && matches.any {
            DialerRepository.normalizeDigits(it.matchedPhoneNumber) == normalizedQuery
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("t9_suggestions_container")
    ) {
        // Compact Section Header + Clear Action
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (matches.isNotEmpty()) {
                    "${stringResource(R.string.t9_matching_contacts)} (${matches.size})"
                } else {
                    stringResource(R.string.t9_matching_contacts)
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = InkSecondary
            )
            TextButton(
                onClick = onClearDial,
                modifier = Modifier.testTag("t9_clear_dial_button")
            ) {
                Text(
                    text = "Clear",
                    style = MaterialTheme.typography.labelLarge,
                    color = BrandMintOnSoft,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 2.dp, bottom = 410.dp)
        ) {
            // Ranked T9 Contact Suggestions
            items(matches, key = { "t9_${it.contact.id}_${it.matchedPhoneNumber}" }) { match ->
                T9ContactSuggestionRow(
                    match = match,
                    onCallClick = { onCallSuggestion(match.matchedPhoneNumber, match.contact.name) },
                    onFillClick = { onFillNumber(match.matchedPhoneNumber) }
                )
                HorizontalDivider(
                    color = SurfaceDivider.copy(alpha = 0.65f),
                    modifier = Modifier.padding(start = 74.dp, end = 18.dp)
                )
            }

            // Additional matching unknown recent call log numbers
            if (extraRecentMatches.isNotEmpty()) {
                item(key = "t9_recent_header") {
                    Text(
                        text = stringResource(R.string.t9_recent_matches),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = InkTertiary,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
                    )
                }
                items(extraRecentMatches, key = { "t9_log_${it.id}" }) { log ->
                    T9RecentLogSuggestionRow(
                        log = log,
                        queryDigits = normalizedQuery,
                        onCallClick = { onCallSuggestion(log.number, log.displayName) },
                        onFillClick = { onFillNumber(log.number) }
                    )
                    HorizontalDivider(
                        color = SurfaceDivider.copy(alpha = 0.65f),
                        modifier = Modifier.padding(start = 74.dp, end = 18.dp)
                    )
                }
            }

            // Quick "Add <number> to Contacts" Action Row
            if (dialedNumber.length >= 3 && !hasExactNumberMatch) {
                item(key = "t9_add_new_contact") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAddNewContact(dialedNumber) }
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                            .testTag("t9_create_new_contact_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(BrandMintSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PersonAdd,
                                contentDescription = null,
                                tint = BrandMintOnSoft,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = stringResource(R.string.t9_create_new_contact, dialedNumber),
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = BrandMintOnSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Friendly Empty Hint when 1-2 digits match no contacts yet
            if (matches.isEmpty() && extraRecentMatches.isEmpty() && dialedNumber.length < 3) {
                item(key = "t9_empty_short_hint") {
                    Text(
                        text = "Keep typing digits or T9 letters (e.g. 5646 for John)",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkTertiary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun T9ContactSuggestionRow(
    match: T9ContactMatch,
    onCallClick: () -> Unit,
    onFillClick: () -> Unit
) {
    val avatarColor = remember(match.contact.name) { avatarColorForName(match.contact.name) }
    val highlightedName = remember(match.contact.name, match.nameHighlightIndices) {
        buildT9HighlightedText(match.contact.name, match.nameHighlightIndices)
    }
    val highlightedNumber = remember(match.matchedPhoneNumber, match.numberHighlightIndices) {
        buildT9HighlightedText(match.matchedPhoneNumber, match.numberHighlightIndices)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCallClick)
            .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
            .testTag("t9_suggestion_row_${match.contact.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(avatarColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = match.contact.name.trim().firstOrNull()?.uppercase() ?: "#",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = highlightedName,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                color = InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = highlightedNumber,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (match.phoneLabel.isNotBlank() && match.contact.phoneNumbers.size > 1) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = SurfaceMuted
                    ) {
                        Text(
                            text = match.phoneLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = InkSecondary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }

        IconButton(
            onClick = onFillClick,
            modifier = Modifier
                .size(48.dp)
                .testTag("t9_fill_number_${match.contact.id}")
        ) {
            Icon(
                imageVector = Icons.Rounded.NorthWest,
                contentDescription = stringResource(R.string.t9_insert_number_desc),
                tint = InkTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun T9RecentLogSuggestionRow(
    log: CallLogEntity,
    queryDigits: String,
    onCallClick: () -> Unit,
    onFillClick: () -> Unit
) {
    val numberIndices = remember(log.number, queryDigits) {
        findPhoneDigitHighlightIndices(log.number, queryDigits)
    }
    val highlightedNumber = remember(log.number, numberIndices) {
        buildT9HighlightedText(log.number, numberIndices)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCallClick)
            .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
            .testTag("t9_recent_suggestion_${log.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(SurfaceMuted),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = null,
                tint = InkSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            if (!log.displayName.isNullOrBlank()) {
                Text(
                    text = log.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 16.sp,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = highlightedNumber,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = highlightedNumber,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 16.sp,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = log.statusLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(
            onClick = onFillClick,
            modifier = Modifier
                .size(48.dp)
                .testTag("t9_fill_recent_${log.id}")
        ) {
            Icon(
                imageVector = Icons.Rounded.NorthWest,
                contentDescription = stringResource(R.string.t9_insert_number_desc),
                tint = InkTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun findPhoneDigitHighlightIndices(number: String, queryDigits: String): Set<Int> {
    if (queryDigits.isEmpty()) return emptySet()
    val digits = StringBuilder()
    val indexMap = IntArray(number.length)
    var count = 0
    for (i in number.indices) {
        if (number[i].isDigit()) {
            digits.append(number[i])
            indexMap[count] = i
            count++
        }
    }
    val start = digits.toString().indexOf(queryDigits)
    if (start < 0) return emptySet()
    return (start until start + queryDigits.length).map { indexMap[it] }.toSet()
}

private fun buildT9HighlightedText(text: String, highlightIndices: Set<Int>): AnnotatedString {
    if (highlightIndices.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        text.forEachIndexed { idx, ch ->
            if (highlightIndices.contains(idx)) {
                withStyle(
                    SpanStyle(
                        color = BrandMintOnSoft,
                        fontWeight = FontWeight.Bold,
                        background = BrandMintSoft
                    )
                ) {
                    append(ch)
                }
            } else {
                append(ch)
            }
        }
    }
}
