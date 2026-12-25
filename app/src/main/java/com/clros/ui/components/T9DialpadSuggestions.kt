package com.clros.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.clros.R
import com.clros.data.BangladeshNumberUtils
import com.clros.data.DialerRepository
import com.clros.data.T9ContactMatch
import com.clros.data.local.CallDirection
import com.clros.data.local.CallLogEntity
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale

/**
 * Live scrollable T9 contact suggestions list displayed directly above the docked DialpadSheet
 * as the user types digits. Styled with Manrope + Geist Mono, Phosphor icons, and theme-aware tokens.
 */
@Composable
fun T9DialpadSuggestionsContent(
    dialedNumber: String,
    matches: List<T9ContactMatch>,
    matchingLogs: List<CallLogEntity>,
    isDialpadOpen: Boolean = true,
    dialpadBottomPaddingDp: Float = 410f,
    onOpenDialpad: () -> Unit = {},
    onClearDial: () -> Unit,
    onCallSuggestion: (number: String, displayName: String?) -> Unit,
    onFillNumber: (String) -> Unit,
    onAddNewContact: (String) -> Unit,
    onScrollToCollapseDialpad: () -> Unit = {},
    collapseOnScroll: Boolean = true,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val normalizedQuery = remember(dialedNumber) { DialerRepository.normalizeDigits(dialedNumber) }
    val collapseOnScrollConnection = remember(onScrollToCollapseDialpad, collapseOnScroll) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (collapseOnScroll && source == NestedScrollSource.UserInput && kotlin.math.abs(available.y) > 0.5f) {
                    onScrollToCollapseDialpad()
                }
                return Offset.Zero
            }
        }
    }

    val extraRecentMatches = remember(matchingLogs, matches) {
        val coveredNumbers = matches
            .map { DialerRepository.canonicalNumberKey(it.matchedPhoneNumber) }
            .filter { it.isNotEmpty() }
            .toSet()
        val seenLogNumbers = HashSet<String>()
        matchingLogs.filter { log ->
            val key = DialerRepository.canonicalNumberKey(log.number)
            key.isNotEmpty() && !coveredNumbers.contains(key) && seenLogNumbers.add(key)
        }
    }

    val hasExactNumberMatch = remember(dialedNumber, matches) {
        dialedNumber.isNotBlank() && matches.any {
            DialerRepository.numbersMatch(it.matchedPhoneNumber, dialedNumber)
        }
    }

    val totalMatchCount = matches.size + extraRecentMatches.size
    val listState = rememberLazyListState()
    var lastAnchoredQuery by remember { mutableStateOf(dialedNumber) }
    var userScrolledAway by remember { mutableStateOf(false) }
    var isProgrammaticTopScroll by remember { mutableStateOf(false) }

    LaunchedEffect(listState) {
        snapshotFlow {
            Triple(
                listState.isScrollInProgress,
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset
            )
        }
            .distinctUntilChanged()
            .collect { (inProgress, index, offset) ->
                if (isProgrammaticTopScroll) return@collect
                if (inProgress) {
                    if (index > 0 || offset > 0) {
                        userScrolledAway = true
                    }
                } else if (index == 0 && offset == 0) {
                    userScrolledAway = false
                } else if (!userScrolledAway && (index > 0 || offset > 0)) {
                    isProgrammaticTopScroll = true
                    try {
                        listState.scrollToItem(0)
                    } finally {
                        isProgrammaticTopScroll = false
                    }
                }
            }
    }

    val topAnchorSignature = remember(dialedNumber, matches, extraRecentMatches) {
        val firstMatchKey = matches.firstOrNull()?.let { "${it.contact.id}:${it.matchedPhoneNumber}" }
        val firstLogId = extraRecentMatches.firstOrNull()?.id
        Triple(dialedNumber, firstMatchKey, firstLogId)
    }

    LaunchedEffect(topAnchorSignature) {
        val queryChanged = lastAnchoredQuery != dialedNumber
        if (queryChanged) {
            lastAnchoredQuery = dialedNumber
            userScrolledAway = false
        }
        if (queryChanged || !userScrolledAway) {
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                isProgrammaticTopScroll = true
                try {
                    listState.scrollToItem(0)
                } finally {
                    isProgrammaticTopScroll = false
                }
            }
        }
    }

    val panelBottomPadding = if (isDialpadOpen) {
        dialpadBottomPaddingDp.coerceAtLeast(0f).dp
    } else {
        0.dp
    }

    Column(
        modifier = modifier
            .padding(bottom = panelBottomPadding)
            .fillMaxSize()
            .clipToBounds()
            .testTag("t9_suggestions_container")
    ) {
        if (!isDialpadOpen) {
            // Compact typed-number pill shown when user scrolls to minimize the dialpad
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = metrics.horizontalGutter,
                        vertical = AppSpacing.s50
                    )
                    .clip(RoundedCornerShape(AppRadius.xl))
                    .pressScale()
                    .clickable(onClick = onOpenDialpad)
                    .testTag("t9_minimized_query_bar"),
                shape = RoundedCornerShape(AppRadius.xl),
                color = c.surface,
                border = BorderStroke(1.dp, c.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = AppSpacing.s100, end = AppSpacing.s25),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                ) {
                    Icon(
                        imageVector = PhosphorIcons.Keypad,
                        contentDescription = stringResource(R.string.t9_minimized_open_dialpad),
                        tint = c.mint,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = dialedNumber,
                        style = t.monoBody,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = c.mintSoft
                    ) {
                        Text(
                            text = stringResource(R.string.t9_minimized_matches_count, totalMatchCount),
                            style = t.caption5,
                            color = c.mintOnSoft,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s25)
                        )
                    }
                    IconButton(
                        onClick = onClearDial,
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale()
                            .testTag("t9_clear_dial_button")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.X,
                            contentDescription = stringResource(R.string.t9_minimized_clear_number),
                            tint = c.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .nestedScroll(collapseOnScrollConnection)
                .testTag("t9_suggestions_list"),
            contentPadding = PaddingValues(
                top = AppSpacing.s50,
                bottom = if (isDialpadOpen && !collapseOnScroll) AppSpacing.s200 else if (isDialpadOpen) AppSpacing.s75 else 112.dp
            )
        ) {
            items(matches, key = { "t9_${it.contact.id}_${it.matchedPhoneNumber}" }) { match ->
                T9ContactSuggestionRow(
                    match = match,
                    onCallClick = { onCallSuggestion(match.matchedPhoneNumber, match.contact.name) },
                    onFillClick = { onFillNumber(match.matchedPhoneNumber) }
                )
                HorizontalDivider(
                    color = c.outline.copy(alpha = 0.65f),
                    modifier = Modifier.padding(start = AppSpacing.s700 + AppSpacing.s75, end = metrics.horizontalGutter)
                )
            }

            if (extraRecentMatches.isNotEmpty()) {
                item(key = "t9_recent_header") {
                    Text(
                        text = stringResource(R.string.t9_recent_matches),
                        style = t.caption3,
                        color = c.inkTertiary,
                        modifier = Modifier.padding(
                            start = metrics.horizontalGutter,
                            end = metrics.horizontalGutter,
                            top = AppSpacing.s100,
                            bottom = AppSpacing.s50
                        )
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
                        color = c.outline.copy(alpha = 0.65f),
                        modifier = Modifier.padding(start = AppSpacing.s700 + AppSpacing.s75, end = metrics.horizontalGutter)
                    )
                }
            }

            if (dialedNumber.length >= 3 && !hasExactNumberMatch) {
                item(key = "t9_add_new_contact") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressScale()
                            .clickable { onAddNewContact(dialedNumber) }
                            .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s100)
                            .testTag("t9_create_new_contact_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(AppSpacing.s500)
                                .clip(CircleShape)
                                .background(c.mintSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.UserPlus,
                                contentDescription = null,
                                tint = c.mintOnSoft,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.s100))
                        Text(
                            text = stringResource(R.string.t9_create_new_contact, dialedNumber),
                            style = t.body2,
                            color = c.mintOnSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (matches.isEmpty() && extraRecentMatches.isEmpty() && dialedNumber.length < 3) {
                item(key = "t9_empty_short_hint") {
                    Text(
                        text = "Keep typing digits or T9 letters (for example 5646 for John)",
                        style = t.caption2,
                        color = c.inkTertiary,
                        modifier = Modifier.padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s200)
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
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val avatarSpec = remember(match.contact.name) {
        CallerAvatarResolver.resolve(isSavedContact = true, displayName = match.contact.name)
    }
    val highlightedName = remember(match.contact.name, match.nameHighlightIndices, c.mintOnSoft, c.mintSoft) {
        buildT9HighlightedText(match.contact.name, match.nameHighlightIndices, c.mintOnSoft, c.mintSoft)
    }
    val highlightedNumber = remember(match.matchedPhoneNumber, match.numberHighlightIndices, c.mintOnSoft, c.mintSoft) {
        buildT9HighlightedText(match.matchedPhoneNumber, match.numberHighlightIndices, c.mintOnSoft, c.mintSoft)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCallClick)
            .padding(start = metrics.horizontalGutter, end = AppSpacing.s75, top = AppSpacing.s100, bottom = AppSpacing.s100)
            .testTag("t9_suggestion_row_${match.contact.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CallerWaveAvatar(
            spec = avatarSpec,
            seedKey = match.contact.name,
            size = AppSpacing.s500,
            photoUri = match.contact.photoUri
        )

        Spacer(modifier = Modifier.width(AppSpacing.s100))

        val carrierBadge = remember(match.matchedPhoneNumber) {
            BangladeshNumberUtils.detectOperatorBadge(match.matchedPhoneNumber)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = highlightedName,
                style = t.body2,
                color = c.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(AppSpacing.s25))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
            ) {
                Text(
                    text = highlightedNumber,
                    style = t.monoBodySm,
                    color = c.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (carrierBadge != null) {
                    Surface(
                        shape = RoundedCornerShape(AppRadius.sm),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Text(
                            text = carrierBadge,
                            style = t.caption5,
                            color = c.inkSecondary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = AppSpacing.s50, vertical = AppSpacing.s25)
                        )
                    }
                }
                if (match.phoneLabel.isNotBlank() && match.contact.phoneNumbers.size > 1) {
                    Surface(
                        shape = RoundedCornerShape(AppRadius.sm),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Text(
                            text = match.phoneLabel,
                            style = t.caption5,
                            color = c.inkSecondary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = AppSpacing.s50, vertical = AppSpacing.s25)
                        )
                    }
                }
            }
        }

        IconButton(
            onClick = onFillClick,
            modifier = Modifier
                .size(AppSpacing.s600)
                .pressScale()
                .testTag("t9_fill_number_${match.contact.id}")
        ) {
            Icon(
                imageVector = PhosphorIcons.ArrowUpLeft,
                contentDescription = stringResource(R.string.t9_insert_number_desc),
                tint = c.inkTertiary,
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
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val numberIndices = remember(log.number, queryDigits) {
        findPhoneDigitHighlightIndices(log.number, queryDigits)
    }
    val highlightedNumber = remember(log.number, numberIndices, c.mintOnSoft, c.mintSoft) {
        buildT9HighlightedText(log.number, numberIndices, c.mintOnSoft, c.mintSoft)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCallClick)
            .padding(start = metrics.horizontalGutter, end = AppSpacing.s75, top = AppSpacing.s100, bottom = AppSpacing.s100)
            .testTag("t9_recent_suggestion_${log.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val logAvatarSpec = remember(log.displayName) {
            CallerAvatarResolver.resolve(
                isSavedContact = !log.displayName.isNullOrBlank(),
                displayName = log.displayName
            )
        }
        CallerWaveAvatar(
            spec = logAvatarSpec,
            seedKey = log.displayName?.takeIf { it.isNotBlank() } ?: log.number,
            size = AppSpacing.s500
        )

        Spacer(modifier = Modifier.width(AppSpacing.s100))

        val carrierBadge = remember(log.number) {
            BangladeshNumberUtils.detectOperatorBadge(log.number)
        }
        val displayStatus = remember(log) {
            BangladeshNumberUtils.displayStatusLabel(log)
        }
        val isMissed = log.callDirection == CallDirection.MISSED

        Column(modifier = Modifier.weight(1f)) {
            if (!log.displayName.isNullOrBlank()) {
                Text(
                    text = log.displayName,
                    style = t.body2,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(AppSpacing.s25))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                ) {
                    Text(
                        text = highlightedNumber,
                        style = t.monoBodySm,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (carrierBadge != null) {
                        Surface(
                            shape = RoundedCornerShape(AppRadius.sm),
                            color = c.surfaceMuted,
                            border = BorderStroke(1.dp, c.outline)
                        ) {
                            Text(
                                text = carrierBadge,
                                style = t.caption5,
                                color = c.inkSecondary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = AppSpacing.s50, vertical = AppSpacing.s25)
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = highlightedNumber,
                    style = t.monoBody,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(AppSpacing.s25))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                ) {
                    if (carrierBadge != null) {
                        Surface(
                            shape = RoundedCornerShape(AppRadius.sm),
                            color = c.surfaceMuted,
                            border = BorderStroke(1.dp, c.outline)
                        ) {
                            Text(
                                text = carrierBadge,
                                style = t.caption5,
                                color = c.inkSecondary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = AppSpacing.s50, vertical = AppSpacing.s25)
                            )
                        }
                    }
                    Text(
                        text = displayStatus,
                        style = t.caption2,
                        color = if (isMissed) c.destructive else c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }

        IconButton(
            onClick = onFillClick,
            modifier = Modifier
                .size(AppSpacing.s600)
                .pressScale()
                .testTag("t9_fill_recent_${log.id}")
        ) {
            Icon(
                imageVector = PhosphorIcons.ArrowUpLeft,
                contentDescription = stringResource(R.string.t9_insert_number_desc),
                tint = c.inkTertiary,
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

private fun buildT9HighlightedText(
    text: String,
    highlightIndices: Set<Int>,
    highlightFg: Color,
    highlightBg: Color
): AnnotatedString {
    if (highlightIndices.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        text.forEachIndexed { idx, ch ->
            if (highlightIndices.contains(idx)) {
                withStyle(
                    SpanStyle(
                        color = highlightFg,
                        fontWeight = FontWeight.SemiBold,
                        background = highlightBg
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
