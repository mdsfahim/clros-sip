package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BangladeshNumberUtils
import com.example.data.ContactItem
import com.example.data.DialerRepository
import com.example.data.T9SearchEngine
import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity
import com.example.sip.AppCallingMode
import com.example.sip.MAX_SIP_ACCOUNTS
import com.example.sip.SipAccountConfig
import com.example.sip.SipAccountRuntimeState
import com.example.sip.SipAccountStatus
import com.example.sip.SipConnectionState
import com.example.telecom.TelecomSimInfo
import com.example.ui.CallHistoryFilter
import com.example.ui.DialerTab
import com.example.ui.DialerUiState
import com.example.ui.components.DialpadSheet
import com.example.ui.components.T9DialpadSuggestionsContent
import com.example.ui.theme.AppMotion
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.avatarColorForName
import com.example.ui.theme.pressScale
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun DialerMainScreen(
    uiState: DialerUiState,
    accountStatus: SipAccountStatus,
    accounts: List<SipAccountConfig>,
    accountStates: List<SipAccountRuntimeState>,
    activeSims: List<TelecomSimInfo>,
    callLogs: List<CallLogEntity>,
    contacts: List<ContactItem>,
    onSelectTab: (DialerTab) -> Unit,
    onSelectCallHistoryFilter: (CallHistoryFilter) -> Unit,
    onToggleEditMode: () -> Unit,
    onToggleLogGroupSelection: (Set<Long>) -> Unit,
    onToggleSelectAllLogs: (Set<Long>) -> Unit,
    onDeleteSelectedLogs: () -> Unit,
    onCallClick: (String, String?) -> Unit,
    onOpenCallDetails: (String) -> Unit,
    onOpenContactDetails: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRequestSyncContacts: () -> Unit,
    onOpenAddContact: (String) -> Unit,
    onEditContact: (ContactItem) -> Unit,
    onDeleteContact: (ContactItem) -> Unit,
    onOpenDialpad: () -> Unit,
    onCloseDialpad: () -> Unit,
    onDialDigit: (Char) -> Unit,
    onDialBackspace: () -> Unit,
    onDialClear: () -> Unit,
    onFillDialpadNumber: (String) -> Unit,
    onCallSimFromDialpad: (TelecomSimInfo?) -> Unit,
    onCallFromDialpad: (Int) -> Unit,
    onAddSipAccountFromDialpad: () -> Unit,
    onDismissSipSwipeHint: () -> Unit,
    onToggleAccountPaused: (String) -> Unit,
    onOpenCallingAccounts: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val context = LocalContext.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }

    var accountPopupExpanded by remember { mutableStateOf(false) }
    val pagerScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = if (uiState.activeTab == DialerTab.PHONE) 0 else 1,
        pageCount = { 2 }
    )

    LaunchedEffect(uiState.activeTab) {
        val targetPage = if (uiState.activeTab == DialerTab.PHONE) 0 else 1
        if (pagerState.currentPage != targetPage) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        val settledTab = if (pagerState.settledPage == 0) DialerTab.PHONE else DialerTab.CONTACTS
        if (settledTab != uiState.activeTab) {
            onSelectTab(settledTab)
        }
    }

    val t9Matches = remember(uiState.dialedNumber, contacts) {
        if (uiState.dialedNumber.isBlank()) emptyList()
        else T9SearchEngine.search(uiState.dialedNumber, contacts)
    }

    val matchedDialContact = remember(t9Matches) {
        t9Matches.firstOrNull()?.let { "${it.contact.name} (${it.matchedPhoneNumber})" }
    }

    val missedCount = remember(callLogs) {
        callLogs.count { it.callDirection == CallDirection.MISSED }
    }

    val filteredCallLogs = remember(callLogs, uiState.dialedNumber, uiState.callHistoryFilter) {
        val byFilter = when (uiState.callHistoryFilter) {
            CallHistoryFilter.ALL -> callLogs
            CallHistoryFilter.MISSED -> callLogs.filter { it.callDirection == CallDirection.MISSED }
            CallHistoryFilter.INCOMING -> callLogs.filter { it.callDirection == CallDirection.INCOMING }
            CallHistoryFilter.OUTGOING -> callLogs.filter { it.callDirection == CallDirection.OUTGOING }
        }
        val query = DialerRepository.normalizeDigits(uiState.dialedNumber)
        val canonicalQuery = BangladeshNumberUtils.canonicalKey(uiState.dialedNumber)
        if (query.isEmpty()) byFilter
        else byFilter.filter { log ->
            DialerRepository.normalizeDigits(log.number).contains(query) ||
                (canonicalQuery.isNotEmpty() && BangladeshNumberUtils.canonicalKey(log.number).contains(canonicalQuery)) ||
                (log.displayName?.contains(uiState.dialedNumber, ignoreCase = true) == true)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // Top Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s75),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (uiState.activeTab == DialerTab.PHONE && callLogs.isNotEmpty()) {
                        TextButton(
                            onClick = onToggleEditMode,
                            modifier = Modifier
                                .heightIn(min = AppSpacing.s600)
                                .pressScale()
                                .testTag("edit_recents_button")
                        ) {
                            Text(
                                text = stringResource(
                                    if (uiState.isEditMode) R.string.action_done else R.string.action_edit
                                ),
                                style = t.buttonMd,
                                color = if (uiState.isEditMode) c.mint else c.inkPrimary
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = t.heading6,
                            color = c.inkPrimary,
                            modifier = Modifier.padding(start = AppSpacing.s50)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                    ) {
                        if (accounts.isEmpty() && uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                            Surface(
                                modifier = Modifier
                                    .pressScale()
                                    .clip(CircleShape)
                                    .clickable(onClick = onOpenCallingAccounts)
                                    .testTag("header_add_sip_pill"),
                                shape = CircleShape,
                                color = c.mintSoft,
                                border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.Plus,
                                        contentDescription = null,
                                        tint = c.mintOnSoft,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.status_add_sip),
                                        style = t.caption3,
                                        color = c.mintOnSoft
                                    )
                                }
                            }
                        } else {
                            Box {
                                SipStatusPill(
                                    state = accountStatus.state,
                                    onClick = { accountPopupExpanded = true }
                                )

                                val runtimeById = remember(accountStates) { accountStates.associateBy { it.id } }

                                DropdownMenu(
                                    expanded = accountPopupExpanded,
                                    onDismissRequest = { accountPopupExpanded = false },
                                    containerColor = c.surface,
                                    shape = RoundedCornerShape(AppRadius.xl),
                                    border = BorderStroke(1.dp, c.outline)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .width(276.dp)
                                            .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "SIP accounts",
                                            style = t.body1,
                                            color = c.inkPrimary
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = c.surfaceMuted,
                                            border = BorderStroke(1.dp, c.outline)
                                        ) {
                                            Text(
                                                text = "${accountStatus.registeredCount}/${accounts.size} online",
                                                style = t.monoCaption,
                                                color = c.inkSecondary,
                                                modifier = Modifier.padding(
                                                    horizontal = AppSpacing.s75,
                                                    vertical = AppSpacing.s25
                                                )
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = c.outline)

                                    accounts.forEachIndexed { idx, acc ->
                                        val runtime = runtimeById[acc.id]
                                        val isPaused = runtime?.isPaused == true
                                        val accState = runtime?.state ?: SipConnectionState.OFFLINE
                                        val dotColor = when {
                                            isPaused -> c.inkTertiary
                                            accState == SipConnectionState.REGISTERED -> c.mint
                                            accState == SipConnectionState.CONNECTING -> c.warning
                                            else -> c.destructive
                                        }
                                        val lineTitle = acc.callLineLabel(idx + 1)
                                        val lineSubtitle = when {
                                            isPaused -> "${acc.username} · Paused"
                                            accState == SipConnectionState.REGISTERED -> "${acc.username} · Online"
                                            accState == SipConnectionState.CONNECTING -> "${acc.username} · Connecting…"
                                            accState == SipConnectionState.ERROR -> "${acc.username} · Failed"
                                            else -> "${acc.username} · Offline"
                                        }

                                        Row(
                                            modifier = Modifier
                                                .width(276.dp)
                                                .padding(
                                                    start = AppSpacing.s200,
                                                    end = AppSpacing.s75,
                                                    top = AppSpacing.s50,
                                                    bottom = AppSpacing.s50
                                                )
                                                .testTag("popup_sip_account_${idx + 1}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = lineTitle,
                                                    style = t.body3,
                                                    color = if (isPaused) c.inkSecondary else c.inkPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = lineSubtitle,
                                                    style = t.monoCaption,
                                                    color = c.inkSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(
                                                onClick = { onToggleAccountPaused(acc.id) },
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .pressScale()
                                                    .testTag("popup_toggle_pause_${idx + 1}")
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isPaused) c.mintSoft else c.surfaceMuted)
                                                        .border(
                                                            width = 1.dp,
                                                            color = if (isPaused) c.mint.copy(alpha = 0.45f) else c.outline,
                                                            shape = CircleShape
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = if (isPaused) PhosphorIcons.Play else PhosphorIcons.Pause,
                                                        contentDescription = if (isPaused) "Resume $lineTitle" else "Pause $lineTitle",
                                                        tint = if (isPaused) c.mintOnSoft else c.inkPrimary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = c.outline)

                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.popup_account_settings),
                                                    style = t.body5,
                                                    color = c.inkPrimary
                                                )
                                                Surface(
                                                    shape = CircleShape,
                                                    color = c.mintSoft
                                                ) {
                                                    Text(
                                                        text = "${accounts.size}/$MAX_SIP_ACCOUNTS",
                                                        style = t.monoCaption,
                                                        color = c.mintOnSoft,
                                                        modifier = Modifier.padding(
                                                            horizontal = AppSpacing.s75,
                                                            vertical = AppSpacing.s25
                                                        )
                                                    )
                                                }
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = PhosphorIcons.UserGear,
                                                contentDescription = null,
                                                tint = c.inkPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        onClick = {
                                            accountPopupExpanded = false
                                            onOpenCallingAccounts()
                                        },
                                        modifier = Modifier.testTag("popup_account_settings")
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .size(AppSpacing.s600)
                                .pressScale()
                                .testTag("open_settings_button")
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.GearSix,
                                contentDescription = stringResource(R.string.settings_title),
                                tint = c.inkPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Top Navigation Tabs: Recents | Contacts
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.s300),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ColorOsTabButton(
                        title = stringResource(R.string.tab_phone),
                        selected = pagerState.currentPage == 0,
                        onClick = {
                            onSelectTab(DialerTab.PHONE)
                            pagerScope.launch { pagerState.animateScrollToPage(0) }
                        },
                        testTag = "tab_phone"
                    )
                    ColorOsTabButton(
                        title = stringResource(R.string.tab_contacts),
                        selected = pagerState.currentPage == 1,
                        onClick = {
                            onSelectTab(DialerTab.CONTACTS)
                            pagerScope.launch { pagerState.animateScrollToPage(1) }
                        },
                        testTag = "tab_contacts"
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.s75))

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("main_sections_pager"),
                    userScrollEnabled = !uiState.isEditMode
                ) { page ->
                    when (page) {
                        0 -> {
                            val showT9Suggestions = uiState.isDialpadOpen && uiState.dialedNumber.isNotEmpty()
                            if (showT9Suggestions) {
                                T9DialpadSuggestionsContent(
                                    dialedNumber = uiState.dialedNumber,
                                    matches = t9Matches,
                                    matchingLogs = filteredCallLogs,
                                    onClearDial = onDialClear,
                                    onCallSuggestion = { number, name ->
                                        onCallClick(number, name)
                                    },
                                    onFillNumber = onFillDialpadNumber,
                                    onAddNewContact = onOpenAddContact
                                )
                            } else {
                                PhoneRecentsTabContent(
                                    logs = filteredCallLogs,
                                    contacts = contacts,
                                    missedCount = missedCount,
                                    activeFilter = uiState.callHistoryFilter,
                                    dialFilterActive = uiState.dialedNumber.isNotEmpty(),
                                    isEditMode = uiState.isEditMode,
                                    selectedIds = uiState.selectedLogIds,
                                    isDialpadOpen = uiState.isDialpadOpen,
                                    onSelectFilter = onSelectCallHistoryFilter,
                                    onClearDialFilter = onDialClear,
                                    onToggleSelectAll = {
                                        onToggleSelectAllLogs(filteredCallLogs.map { it.id }.toSet())
                                    },
                                    onDeleteSelected = onDeleteSelectedLogs,
                                    onToggleSelectLogGroup = onToggleLogGroupSelection,
                                    onCallLogClick = onCallClick,
                                    onCallLogInfoClick = onOpenCallDetails
                                )
                            }
                        }

                        else -> {
                            ContactsTabContent(
                                contacts = contacts,
                                searchQuery = uiState.contactSearchQuery,
                                hasContactsPermission = uiState.hasContactsPermission,
                                onSearchChange = onSearchQueryChange,
                                onRequestSyncContacts = onRequestSyncContacts,
                                onContactClick = onOpenContactDetails,
                                onCallContactClick = onCallClick,
                                onEditContact = onEditContact,
                                onDeleteContact = onDeleteContact
                            )
                        }
                    }
                }
            }

            // Bottom-Right Mint Floating Dialpad Button on Recents Tab
            AnimatedVisibility(
                visible = pagerState.currentPage == 0 && !uiState.isDialpadOpen && !uiState.isEditMode,
                enter = AppMotion.fabEnter(reducedMotion),
                exit = AppMotion.fabExit(reducedMotion),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = AppSpacing.s300, bottom = AppSpacing.s300)
            ) {
                FloatingActionButton(
                    onClick = onOpenDialpad,
                    shape = CircleShape,
                    containerColor = c.mint,
                    contentColor = c.onAccent,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = 2.dp,
                        pressedElevation = 1.dp
                    ),
                    modifier = Modifier
                        .size(AppSpacing.s700)
                        .pressScale()
                        .testTag("open_dialpad_fab")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.Keypad,
                        contentDescription = "Open dialpad",
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            // Bottom-Right Adaptive Circular '+' FAB on Contacts Tab
            AnimatedVisibility(
                visible = pagerState.currentPage == 1,
                enter = AppMotion.fabEnter(reducedMotion),
                exit = AppMotion.fabExit(reducedMotion),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = AppSpacing.s300, bottom = AppSpacing.s300)
            ) {
                Surface(
                    onClick = { onOpenAddContact("") },
                    shape = CircleShape,
                    color = c.surface,
                    contentColor = c.inkPrimary,
                    border = BorderStroke(1.dp, c.outline),
                    modifier = Modifier
                        .size(AppSpacing.s700)
                        .pressScale()
                        .testTag("add_contact_fab")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = PhosphorIcons.Plus,
                            contentDescription = stringResource(R.string.add_contact),
                            tint = c.inkPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            // Slide-Up T9 Dialpad Sheet with Swipeable SIM + SIP Call Pill
            AnimatedVisibility(
                visible = uiState.isDialpadOpen,
                enter = AppMotion.sheetEnter(reducedMotion),
                exit = AppMotion.sheetExit(reducedMotion),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                DialpadSheet(
                    callingMode = uiState.callingMode,
                    dialedNumber = uiState.dialedNumber,
                    matchedContactLabel = matchedDialContact,
                    activeSims = activeSims,
                    accounts = accounts,
                    showSipSwipeHint = uiState.showSipSwipeHint,
                    onDismissSipSwipeHint = onDismissSipSwipeHint,
                    onDigitPress = onDialDigit,
                    onBackspace = onDialBackspace,
                    onClearAll = onDialClear,
                    onCallWithSim = onCallSimFromDialpad,
                    onCallWithAccount = onCallFromDialpad,
                    onAddSipAccountClick = onAddSipAccountFromDialpad,
                    onCollapseClick = onCloseDialpad,
                    onSaveNumberClick = onOpenAddContact
                )
            }
        }
    }
}

@Composable
private fun SipStatusPill(
    state: SipConnectionState,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val (bgColor, textColor, dotColor) = when (state) {
        SipConnectionState.REGISTERED -> Triple(c.mintSoft, c.mintOnSoft, c.mint)
        SipConnectionState.CONNECTING -> Triple(c.warningSoft, c.warning, c.warning)
        SipConnectionState.OFFLINE, SipConnectionState.ERROR -> Triple(c.destructiveSoft, c.destructive, c.destructive)
    }

    Surface(
        modifier = Modifier
            .pressScale()
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("sip_status_pill"),
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            Box(
                modifier = Modifier
                    .size(AppSpacing.s75)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = stringResource(R.string.status_sip_pill),
                style = t.caption3,
                color = textColor
            )
        }
    }
}

@Composable
private fun ColorOsTabButton(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val textColor by animateColorAsState(
        targetValue = if (selected) c.mint else c.inkSecondary,
        animationSpec = AppMotion.stateSpec(),
        label = "tab_text_color"
    )
    val indicatorColor by animateColorAsState(
        targetValue = if (selected) c.mint else Color.Transparent,
        animationSpec = AppMotion.stateSpec(),
        label = "tab_indicator_color"
    )

    Column(
        modifier = Modifier
            .heightIn(min = AppSpacing.s600)
            .pressScale()
            .clip(RoundedCornerShape(AppRadius.lg))
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s75)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = title,
            style = if (selected) t.heading6 else t.title1,
            color = textColor
        )
        Spacer(modifier = Modifier.height(AppSpacing.s50))
        Box(
            modifier = Modifier
                .width(AppSpacing.s400)
                .height(3.dp)
                .clip(CircleShape)
                .background(indicatorColor)
        )
    }
}

private data class DailyCallGroup(
    val groupKey: String,
    val latestLog: CallLogEntity,
    val matchedContact: ContactItem?,
    val callCount: Int,
    val allLogIds: Set<Long>
)

@Composable
private fun PhoneRecentsTabContent(
    logs: List<CallLogEntity>,
    contacts: List<ContactItem>,
    missedCount: Int,
    activeFilter: CallHistoryFilter,
    dialFilterActive: Boolean,
    isEditMode: Boolean,
    selectedIds: Set<Long>,
    isDialpadOpen: Boolean,
    onSelectFilter: (CallHistoryFilter) -> Unit,
    onClearDialFilter: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onToggleSelectLogGroup: (Set<Long>) -> Unit,
    onCallLogClick: (String, String?) -> Unit,
    onCallLogInfoClick: (String) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val timeFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val dateHeaderFormatter = remember { SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()) }

    val contactByCanonicalKey = remember(contacts) {
        val lookup = HashMap<String, ContactItem>(contacts.size * 2)
        contacts.forEach { contact ->
            contact.phoneNumbers.forEach { entry ->
                val key = BangladeshNumberUtils.canonicalKey(entry.number)
                if (key.isNotEmpty() && !lookup.containsKey(key)) {
                    lookup[key] = contact
                }
            }
        }
        lookup
    }

    // Group by calendar day, then consolidate calls for the same saved contact (across all of
    // its phone numbers) or same canonical phone number into 1 single row per calendar day.
    val groupedByDate = remember(logs, contactByCanonicalKey) {
        val todayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val yesterdayStart = todayStart - 86_400_000L

        val dayBuckets = LinkedHashMap<String, MutableList<CallLogEntity>>()
        logs.forEach { log ->
            val label = when {
                log.timestampMillis >= todayStart -> "Today"
                log.timestampMillis >= yesterdayStart -> "Yesterday"
                else -> dateHeaderFormatter.format(Date(log.timestampMillis))
            }
            dayBuckets.getOrPut(label) { mutableListOf() }.add(log)
        }

        val consolidated = LinkedHashMap<String, List<DailyCallGroup>>()
        dayBuckets.forEach { (dateLabel, dayLogs) ->
            val entityBuckets = LinkedHashMap<String, MutableList<CallLogEntity>>()
            val matchedContactsByBucket = HashMap<String, ContactItem?>()

            dayLogs.forEach { log ->
                val canonical = BangladeshNumberUtils.canonicalKey(log.number)
                val matchedContact = if (canonical.isNotEmpty()) contactByCanonicalKey[canonical] else null
                val bucketKey = when {
                    matchedContact != null -> "contact:${matchedContact.id}"
                    canonical.isNotEmpty() -> "num:$canonical"
                    else -> "raw:${log.number.trim()}"
                }
                entityBuckets.getOrPut(bucketKey) { mutableListOf() }.add(log)
                if (!matchedContactsByBucket.containsKey(bucketKey)) {
                    matchedContactsByBucket[bucketKey] = matchedContact
                }
            }

            consolidated[dateLabel] = entityBuckets.map { (bucketKey, items) ->
                val latest = items.maxByOrNull { it.timestampMillis } ?: items.first()
                DailyCallGroup(
                    groupKey = "$dateLabel|$bucketKey",
                    latestLog = latest,
                    matchedContact = matchedContactsByBucket[bucketKey],
                    callCount = items.size,
                    allLogIds = items.map { it.id }.toSet()
                )
            }
        }
        consolidated
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Call History Filter Tabs
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = AppSpacing.s75),
            contentPadding = PaddingValues(horizontal = metrics.horizontalGutter),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            items(CallHistoryFilter.entries) { filter ->
                val selected = filter == activeFilter
                val label = when (filter) {
                    CallHistoryFilter.ALL -> stringResource(R.string.filter_all)
                    CallHistoryFilter.MISSED -> if (missedCount > 0) {
                        "${stringResource(R.string.filter_missed)} ($missedCount)"
                    } else {
                        stringResource(R.string.filter_missed)
                    }
                    CallHistoryFilter.INCOMING -> stringResource(R.string.filter_incoming)
                    CallHistoryFilter.OUTGOING -> stringResource(R.string.filter_outgoing)
                }
                Surface(
                    modifier = Modifier
                        .heightIn(min = AppSpacing.s500)
                        .pressScale()
                        .clip(CircleShape)
                        .clickable { onSelectFilter(filter) }
                        .testTag("history_filter_${filter.name.lowercase()}"),
                    shape = CircleShape,
                    color = when {
                        selected && filter == CallHistoryFilter.MISSED -> c.destructiveSoft
                        selected -> c.mintSoft
                        else -> c.surfaceMuted
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = when {
                            selected && filter == CallHistoryFilter.MISSED -> c.destructive.copy(alpha = 0.45f)
                            selected -> c.mint
                            else -> c.outline
                        }
                    )
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = if (selected) t.caption3 else t.caption4,
                            color = when {
                                selected && filter == CallHistoryFilter.MISSED -> c.destructive
                                selected -> c.mintOnSoft
                                else -> c.inkSecondary
                            }
                        )
                    }
                }
            }
        }

        // Edit Mode Bulk Action Bar
        AnimatedVisibility(visible = isEditMode) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = c.mintSoft
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s75),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onToggleSelectAll) {
                        Text(
                            text = if (selectedIds.size == logs.size && logs.isNotEmpty()) "Deselect all" else "Select all",
                            style = t.buttonSm,
                            color = c.mintOnSoft
                        )
                    }
                    Text(
                        text = "${selectedIds.size} selected",
                        style = t.monoCaption,
                        color = c.inkSecondary
                    )
                    TextButton(
                        onClick = onDeleteSelected,
                        enabled = selectedIds.isNotEmpty()
                    ) {
                        Text(
                            text = "Delete",
                            style = t.buttonSm,
                            color = if (selectedIds.isNotEmpty()) c.destructive else c.inkTertiary
                        )
                    }
                }
            }
        }

        if (dialFilterActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Matching recent calls",
                    style = t.caption2,
                    color = c.inkSecondary
                )
                Text(
                    text = "Clear",
                    style = t.buttonXsm,
                    color = c.mintOnSoft,
                    modifier = Modifier.clickable(onClick = onClearDialFilter)
                )
            }
        }

        if (logs.isEmpty()) {
            val emptyTitle = when {
                dialFilterActive -> "No matching calls"
                activeFilter == CallHistoryFilter.MISSED -> "No missed calls"
                activeFilter == CallHistoryFilter.INCOMING -> "No incoming calls"
                activeFilter == CallHistoryFilter.OUTGOING -> "No outgoing calls"
                else -> stringResource(R.string.empty_recents_title)
            }
            val emptySubtitle = when {
                dialFilterActive -> "No recent call logs match the entered digits."
                activeFilter != CallHistoryFilter.ALL -> "Switch filters above to view other call history."
                else -> stringResource(R.string.empty_recents_subtitle)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppSpacing.s400, vertical = AppSpacing.s600),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = AppSpacing.s600)
                ) {
                    Box(
                        modifier = Modifier
                            .size(AppSpacing.s700)
                            .clip(CircleShape)
                            .background(c.mintSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Keypad,
                            contentDescription = null,
                            tint = c.mint,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.s200))
                    Text(
                        text = emptyTitle,
                        style = t.title3,
                        color = c.inkPrimary
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.s75))
                    Text(
                        text = emptySubtitle,
                        style = t.body6,
                        color = c.inkSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = AppSpacing.s25,
                    bottom = if (isDialpadOpen) 380.dp else 112.dp
                )
            ) {
                groupedByDate.forEach { (dateHeader, dayGroups) ->
                    item(key = "date_header_$dateHeader") {
                        Text(
                            text = dateHeader,
                            style = t.caption3,
                            color = c.inkSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = metrics.horizontalGutter,
                                    end = metrics.horizontalGutter,
                                    top = AppSpacing.s75,
                                    bottom = AppSpacing.s25
                                )
                                .testTag("call_history_date_header_$dateHeader")
                        )
                    }
                    items(dayGroups, key = { it.groupKey }) { group ->
                        val log = group.latestLog
                        val isSelected = group.allLogIds.isNotEmpty() && group.allLogIds.all { selectedIds.contains(it) }
                        val resolvedName = group.matchedContact?.name?.takeIf { it.isNotBlank() }
                            ?: log.displayName?.takeIf { it.isNotBlank() }
                        val hasDisplayName = !resolvedName.isNullOrBlank()
                        val title = resolvedName ?: log.number
                        val displayStatus = remember(log) { BangladeshNumberUtils.displayStatusLabel(log) }
                        val carrierBadge = remember(log.number) { BangladeshNumberUtils.detectOperatorBadge(log.number) }
                        val subtitle = if (hasDisplayName) log.number else displayStatus
                        val isMissed = log.callDirection == CallDirection.MISSED

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isEditMode) {
                                        onToggleSelectLogGroup(group.allLogIds)
                                    } else {
                                        onCallLogClick(log.number, resolvedName)
                                    }
                                }
                                .padding(
                                    start = metrics.horizontalGutter,
                                    end = AppSpacing.s75,
                                    top = 6.dp,
                                    bottom = 6.dp
                                )
                                .testTag("call_log_row_${log.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isEditMode) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) c.mint else Color.Transparent)
                                        .border(
                                            width = 1.5.dp,
                                            color = if (isSelected) c.mint else c.outline,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = PhosphorIcons.Check,
                                            contentDescription = "Selected",
                                            tint = c.onAccent,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            } else {
                                val dirIcon = when (log.callDirection) {
                                    CallDirection.OUTGOING -> PhosphorIcons.PhoneOutgoing
                                    CallDirection.INCOMING -> PhosphorIcons.PhoneIncoming
                                    CallDirection.MISSED -> PhosphorIcons.PhoneMissed
                                }
                                Icon(
                                    imageVector = dirIcon,
                                    contentDescription = log.callDirection.name,
                                    tint = if (isMissed) c.destructive else c.inkTertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(AppSpacing.s100))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                                ) {
                                    Text(
                                        text = title,
                                        style = if (hasDisplayName) t.body3 else t.monoBodySm,
                                        color = if (isMissed) c.destructive else c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (group.callCount > 1) {
                                        Text(
                                            text = "(${group.callCount})",
                                            style = t.monoCaption,
                                            color = if (isMissed) c.destructive else c.inkSecondary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                                ) {
                                    val isSimLog = log.id < 0L
                                    Surface(
                                        shape = RoundedCornerShape(AppRadius.sm),
                                        color = if (isSimLog) c.surfaceMuted else c.mintSoft
                                    ) {
                                        Text(
                                            text = if (isSimLog) "SIM ${log.accountSlot}" else "SIP ${log.accountSlot}",
                                            style = t.monoCaption,
                                            color = if (isSimLog) c.inkSecondary else c.mintOnSoft,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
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
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = subtitle,
                                        style = if (hasDisplayName) t.monoCaption else t.caption5,
                                        color = if (!hasDisplayName && isMissed) c.destructive else c.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(AppSpacing.s50))

                            Text(
                                text = timeFormatter.format(Date(log.timestampMillis)),
                                style = t.monoCaption,
                                color = c.inkTertiary
                            )

                            if (!isEditMode) {
                                IconButton(
                                    onClick = { onCallLogInfoClick(log.number) },
                                    modifier = Modifier
                                        .size(AppSpacing.s600)
                                        .pressScale()
                                        .testTag("call_log_info_${log.id}")
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.Info,
                                        contentDescription = "Call details for $title",
                                        tint = c.inkPrimary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactsTabContent(
    contacts: List<ContactItem>,
    searchQuery: String,
    hasContactsPermission: Boolean,
    onSearchChange: (String) -> Unit,
    onRequestSyncContacts: () -> Unit,
    onContactClick: (String) -> Unit,
    onCallContactClick: (String, String?) -> Unit,
    onEditContact: (ContactItem) -> Unit,
    onDeleteContact: (ContactItem) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val metrics = LocalAppDisplayMetrics.current
    var multiNumberPickerContact by remember { mutableStateOf<ContactItem?>(null) }

    val filtered = remember(contacts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        val qDigits = DialerRepository.normalizeDigits(q)
        val qCanonical = BangladeshNumberUtils.canonicalKey(q)
        if (q.isEmpty()) contacts
        else contacts.filter { item ->
            item.name.lowercase().contains(q) ||
                item.phoneNumbers.any { entry ->
                    entry.number.lowercase().contains(q) ||
                        (qDigits.isNotEmpty() && DialerRepository.normalizeDigits(entry.number).contains(qDigits)) ||
                        (qCanonical.isNotEmpty() && BangladeshNumberUtils.canonicalKey(entry.number).contains(qCanonical))
                }
        }
    }

    val grouped = remember(filtered) {
        filtered.groupBy { item ->
            val first = item.name.trim().firstOrNull()?.uppercaseChar() ?: '#'
            if (first in 'A'..'Z') first.toString() else "#"
        }.toSortedMap()
    }

    val sectionPositions = remember(grouped) {
        val map = mutableMapOf<String, Int>()
        var idx = 0
        grouped.forEach { (letter, list) ->
            map[letter] = idx
            idx += 1 + list.size
        }
        map
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75)
                .testTag("contacts_search_input"),
            textStyle = t.body6,
            placeholder = {
                Text(
                    text = stringResource(R.string.search_contacts_placeholder),
                    style = t.body6,
                    color = c.inkTertiary
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = PhosphorIcons.MagnifyingGlass,
                    contentDescription = "Search contacts",
                    tint = c.inkSecondary,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(
                            imageVector = PhosphorIcons.X,
                            contentDescription = "Clear search",
                            tint = c.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(AppRadius.xl),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = c.surface,
                unfocusedContainerColor = c.surfaceMuted,
                focusedBorderColor = c.mint,
                unfocusedBorderColor = c.outline,
                focusedTextColor = c.inkPrimary,
                unfocusedTextColor = c.inkPrimary,
                cursorColor = c.mint
            )
        )

        if (!hasContactsPermission) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75)
                    .pressScale()
                    .clip(RoundedCornerShape(AppRadius.xl))
                    .clickable(onClick = onRequestSyncContacts)
                    .testTag("sync_device_contacts_banner"),
                shape = RoundedCornerShape(AppRadius.xl),
                color = c.mintSoft,
                border = BorderStroke(1.dp, c.mint.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.AddressBook,
                            contentDescription = null,
                            tint = c.mintOnSoft,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Tap to sync Android device contacts",
                            style = t.caption1,
                            color = c.mintOnSoft
                        )
                    }
                    Text(
                        text = "Sync",
                        style = t.buttonSm,
                        color = c.mintOnSoft
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(AppSpacing.s400),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = AppSpacing.s500)
                ) {
                    Box(
                        modifier = Modifier
                            .size(AppSpacing.s700)
                            .clip(CircleShape)
                            .background(c.surfaceMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.AddressBook,
                            contentDescription = null,
                            tint = c.inkSecondary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.s200))
                    Text(
                        text = if (searchQuery.isNotBlank()) "No matching contacts" else stringResource(R.string.empty_contacts_title),
                        style = t.title3,
                        color = c.inkPrimary
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.s75))
                    Text(
                        text = if (searchQuery.isNotBlank()) "Try a different name or phone number." else stringResource(R.string.empty_contacts_subtitle),
                        style = t.body6,
                        color = c.inkSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(end = AppSpacing.s300),
                    contentPadding = PaddingValues(top = AppSpacing.s50, bottom = 112.dp)
                ) {
                    grouped.forEach { (letter, sectionContacts) ->
                        item(key = "header_$letter") {
                            Text(
                                text = letter,
                                style = t.caption3,
                                color = c.inkSecondary,
                                modifier = Modifier.padding(
                                    start = metrics.horizontalGutter,
                                    top = AppSpacing.s100,
                                    bottom = AppSpacing.s50
                                )
                            )
                        }
                        items(sectionContacts, key = { it.id }) { contact ->
                            val avatarColor = remember(contact.name) { avatarColorForName(contact.name) }
                            val initial = contact.name.trim().firstOrNull()?.uppercase() ?: "?"
                            var cardMenuExpanded by remember(contact.id) { mutableStateOf(false) }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onContactClick(contact.id) }
                                    .padding(
                                        start = metrics.horizontalGutter,
                                        end = AppSpacing.s100,
                                        top = AppSpacing.s100,
                                        bottom = AppSpacing.s100
                                    )
                                    .testTag("contact_row_${contact.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(metrics.listAvatarSize)
                                        .clip(CircleShape)
                                        .background(avatarColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = initial,
                                        style = t.title2,
                                        color = c.onAccent
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s100))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                    ) {
                                        Text(
                                            text = contact.name,
                                            style = t.body2,
                                            color = c.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (!contact.isDeviceContact) {
                                            Surface(
                                                shape = RoundedCornerShape(AppRadius.sm),
                                                color = c.mintSoft
                                            ) {
                                                Text(
                                                    text = "SIP",
                                                    style = t.monoCaption,
                                                    color = c.mintOnSoft,
                                                    modifier = Modifier.padding(horizontal = AppSpacing.s50, vertical = AppSpacing.s25)
                                                )
                                            }
                                        }
                                    }
                                    val extraCount = (contact.phoneNumbers.size - 1).coerceAtLeast(0)
                                    Text(
                                        text = if (extraCount > 0) "${contact.phoneNumber}  +$extraCount more" else contact.phoneNumber,
                                        style = t.monoCaption,
                                        color = c.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (contact.isFavorite) {
                                    Icon(
                                        imageVector = PhosphorIcons.StarFill,
                                        contentDescription = "Favorite",
                                        tint = c.favoriteGold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(AppSpacing.s75))
                                }

                                Box(
                                    modifier = Modifier
                                        .size(AppSpacing.s600)
                                        .pressScale()
                                        .clip(CircleShape)
                                        .background(c.mintSoft)
                                        .clickable {
                                            if (contact.phoneNumbers.size > 1) {
                                                multiNumberPickerContact = contact
                                            } else {
                                                onCallContactClick(contact.phoneNumber, contact.name)
                                            }
                                        }
                                        .testTag("contact_call_${contact.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.PhoneFilled,
                                        contentDescription = "Quick call ${contact.name}",
                                        tint = c.mintOnSoft,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                if (!contact.isDeviceContact) {
                                    Box {
                                        IconButton(
                                            onClick = { cardMenuExpanded = true },
                                            modifier = Modifier
                                                .size(AppSpacing.s600)
                                                .pressScale()
                                                .testTag("contact_menu_${contact.id}")
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.DotsThreeVertical,
                                                contentDescription = "More actions for ${contact.name}",
                                                tint = c.inkSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = cardMenuExpanded,
                                            onDismissRequest = { cardMenuExpanded = false },
                                            containerColor = c.surface,
                                            shape = RoundedCornerShape(AppRadius.xl),
                                            border = BorderStroke(1.dp, c.outline)
                                        ) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = stringResource(R.string.edit_contact),
                                                        style = t.body5,
                                                        color = c.inkPrimary
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = PhosphorIcons.PencilSimple,
                                                        contentDescription = null,
                                                        tint = c.inkPrimary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    cardMenuExpanded = false
                                                    onEditContact(contact)
                                                },
                                                modifier = Modifier.testTag("contact_menu_edit_${contact.id}")
                                            )
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = stringResource(R.string.action_delete),
                                                        style = t.body5,
                                                        color = c.destructive
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = PhosphorIcons.Trash,
                                                        contentDescription = null,
                                                        tint = c.destructive,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    cardMenuExpanded = false
                                                    onDeleteContact(contact)
                                                },
                                                modifier = Modifier.testTag("contact_menu_delete_${contact.id}")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Vertical Alphabet Quick-Jump Rail
                val letters = remember(grouped) { grouped.keys.toList() }
                if (letters.size > 1) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = AppSpacing.s50, top = AppSpacing.s200, bottom = 100.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        letters.forEach { letter ->
                            Text(
                                text = letter,
                                style = t.caption5,
                                color = c.inkTertiary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        val targetIdx = sectionPositions[letter] ?: 0
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(targetIdx)
                                        }
                                    }
                                    .padding(horizontal = AppSpacing.s50, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    multiNumberPickerContact?.let { targetContact ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { multiNumberPickerContact = null },
            sheetState = sheetState,
            containerColor = c.surface,
            contentColor = c.inkPrimary,
            shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl),
            modifier = Modifier.testTag("contacts_choose_number_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AppSpacing.s300, vertical = AppSpacing.s100),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Text(
                    text = stringResource(R.string.choose_number_title),
                    style = t.heading6,
                    color = c.inkPrimary
                )
                Text(
                    text = targetContact.name,
                    style = t.caption5,
                    color = c.inkSecondary
                )
                Spacer(modifier = Modifier.height(AppSpacing.s25))

                targetContact.phoneNumbers.forEachIndexed { idx, entry ->
                    val subtitle = remember(entry) {
                        BangladeshNumberUtils.formatNumberSubtitle(entry.label, entry.number)
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadius.xl))
                            .pressScale()
                            .clickable {
                                multiNumberPickerContact = null
                                onCallContactClick(entry.number, targetContact.name)
                            }
                            .testTag("contacts_choose_number_option_$idx"),
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.number,
                                    style = t.monoBody,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = subtitle,
                                    style = t.caption5,
                                    color = c.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(c.mintSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.PhoneFilled,
                                    contentDescription = "Call ${entry.number}",
                                    tint = c.mintOnSoft,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}
