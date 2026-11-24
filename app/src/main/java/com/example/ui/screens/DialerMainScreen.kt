package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ContactItem
import com.example.data.DialerRepository
import com.example.data.T9ContactMatch
import com.example.data.T9SearchEngine
import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity
import com.example.sip.AppCallingMode
import com.example.sip.MAX_SIP_ACCOUNTS
import com.example.sip.SipAccountConfig
import com.example.sip.SipAccountStatus
import com.example.sip.SipConnectionState
import com.example.telecom.TelecomSimInfo
import com.example.ui.CallHistoryFilter
import com.example.ui.DialerTab
import com.example.ui.DialerUiState
import com.example.ui.components.DialpadSheet
import com.example.ui.components.T9DialpadSuggestionsContent
import com.example.ui.theme.BrandMint
import com.example.ui.theme.BrandMintOnSoft
import com.example.ui.theme.BrandMintSoft
import com.example.ui.theme.CallHangupRed
import com.example.ui.theme.FavoriteGold
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusGreenBg
import com.example.ui.theme.StatusRed
import com.example.ui.theme.StatusRedBg
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceLight
import com.example.ui.theme.SurfaceMuted
import com.example.ui.theme.SurfaceWhite
import com.example.ui.theme.avatarColorForName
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
    activeSims: List<TelecomSimInfo>,
    callLogs: List<CallLogEntity>,
    contacts: List<ContactItem>,
    onSelectTab: (DialerTab) -> Unit,
    onSelectCallHistoryFilter: (CallHistoryFilter) -> Unit,
    onToggleEditMode: () -> Unit,
    onToggleLogSelection: (Long) -> Unit,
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
    onToggleSipOnline: () -> Unit,
    onOpenCallingAccounts: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var accountPopupExpanded by remember { mutableStateOf(false) }
    val pagerScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = if (uiState.activeTab == DialerTab.PHONE) 0 else 1,
        pageCount = { 2 }
    )

    // Sync ViewModel activeTab changes into the HorizontalPager
    LaunchedEffect(uiState.activeTab) {
        val targetPage = if (uiState.activeTab == DialerTab.PHONE) 0 else 1
        if (pagerState.currentPage != targetPage) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    // Sync user horizontal swipes back into ViewModel activeTab (collapses dialpad on Contacts)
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
        if (query.isEmpty()) byFilter
        else byFilter.filter { log ->
            DialerRepository.normalizeDigits(log.number).contains(query) ||
                (log.displayName?.contains(uiState.dialedNumber, ignoreCase = true) == true)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceLight)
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
                // Top Header Bar: Left Edit | Right Account Status Pill (3-option popup) + Settings Gear
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (uiState.activeTab == DialerTab.PHONE && callLogs.isNotEmpty()) {
                        TextButton(
                            onClick = onToggleEditMode,
                            modifier = Modifier.testTag("edit_recents_button")
                        ) {
                            Text(
                                text = stringResource(
                                    if (uiState.isEditMode) R.string.action_done else R.string.action_edit
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (uiState.isEditMode) BrandMint else InkPrimary
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = InkPrimary,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Account Status Pill (or "Add SIP" quick action when in Default Dialer mode with 0 SIP accounts)
                        if (accounts.isEmpty() && uiState.callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) {
                            Surface(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onOpenCallingAccounts)
                                    .testTag("header_add_sip_pill"),
                                shape = CircleShape,
                                color = BrandMintSoft
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = BrandMintOnSoft,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.status_add_sip),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = BrandMintOnSoft
                                    )
                                }
                            }
                        } else {
                            Box {
                                SipStatusPill(
                                    state = accountStatus.state,
                                    onClick = { accountPopupExpanded = true }
                                )

                                DropdownMenu(
                                    expanded = accountPopupExpanded,
                                    onDismissRequest = { accountPopupExpanded = false },
                                    containerColor = SurfaceWhite,
                                    shape = RoundedCornerShape(22.dp)
                                ) {
                                // Account Summary Header
                                Column(
                                    modifier = Modifier
                                        .width(248.dp)
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = accountStatus.primaryHeaderTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${accountStatus.domain} • UDP 5060",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary
                                    )
                                }
                                HorizontalDivider(color = SurfaceDivider)

                                // Option 1: Go offline / Go online
                                val isCurrentlyOffline = accountStatus.isManuallyOffline ||
                                    accountStatus.state == SipConnectionState.OFFLINE
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(
                                                if (isCurrentlyOffline) R.string.popup_go_online
                                                else R.string.popup_go_offline
                                            ),
                                            color = InkPrimary,
                                            fontWeight = FontWeight.Medium
                                        )
                                    },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isCurrentlyOffline) StatusGreen else StatusRed
                                                )
                                        )
                                    },
                                    onClick = {
                                        accountPopupExpanded = false
                                        onToggleSipOnline()
                                    },
                                    modifier = Modifier.testTag("popup_toggle_online")
                                )

                                // Option 2: Account settings (X/3 pill)
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = stringResource(R.string.popup_account_settings),
                                                color = InkPrimary,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = BrandMintSoft
                                            ) {
                                                Text(
                                                    text = "${accounts.size}/$MAX_SIP_ACCOUNTS",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = BrandMintOnSoft,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.ManageAccounts,
                                            contentDescription = null,
                                            tint = InkPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        accountPopupExpanded = false
                                        onOpenCallingAccounts()
                                    },
                                    modifier = Modifier.testTag("popup_account_settings")
                                )

                                HorizontalDivider(color = SurfaceDivider)

                                // Option 3: Logout
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.menu_logout),
                                            color = CallHangupRed,
                                            fontWeight = FontWeight.Medium
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                                            contentDescription = null,
                                            tint = CallHangupRed,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    onClick = {
                                        accountPopupExpanded = false
                                        onLogout()
                                    },
                                    modifier = Modifier.testTag("menu_logout")
                                )
                            }
                            }
                        }

                        // Settings Gear Icon
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("open_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = stringResource(R.string.settings_title),
                                tint = InkPrimary
                            )
                        }
                    }
                }

                // ColorOS Top Navigation Tabs: Recent Calls | Contacts (tap or swipe horizontally)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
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

                Spacer(modifier = Modifier.height(6.dp))

                // Swipeable HorizontalPager: Page 0 = Recent Calls (Room), Page 1 = Contacts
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
                                    totalLogsCount = callLogs.size,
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
                                    onToggleSelectLog = onToggleLogSelection,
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

            // Bottom-Right Mint-Green Floating Dialpad Button (#25D38A) on Recent Calls Tab
            AnimatedVisibility(
                visible = pagerState.currentPage == 0 && !uiState.isDialpadOpen && !uiState.isEditMode,
                enter = scaleIn() + fadeIn(),
                exit = scaleOut() + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 22.dp, bottom = 24.dp)
            ) {
                FloatingActionButton(
                    onClick = onOpenDialpad,
                    shape = CircleShape,
                    containerColor = BrandMint,
                    contentColor = Color.White,
                    modifier = Modifier
                        .size(62.dp)
                        .testTag("open_dialpad_fab")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dialpad,
                        contentDescription = "Open dialpad",
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            // Bottom-Right White Circular '+' FAB on Contacts Tab
            AnimatedVisibility(
                visible = pagerState.currentPage == 1,
                enter = scaleIn() + fadeIn(),
                exit = scaleOut() + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 22.dp, bottom = 24.dp)
            ) {
                FloatingActionButton(
                    onClick = { onOpenAddContact("") },
                    shape = CircleShape,
                    containerColor = SurfaceWhite,
                    contentColor = InkPrimary,
                    modifier = Modifier
                        .size(58.dp)
                        .testTag("add_contact_fab")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.add_contact),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            // Slide-Up T9 Dialpad Sheet with Swipeable SIM + SIP Call Pill
            AnimatedVisibility(
                visible = uiState.isDialpadOpen,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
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
    val (bgColor, textColor, dotColor, label) = when (state) {
        SipConnectionState.REGISTERED -> Quad(StatusGreenBg, BrandMintOnSoft, StatusGreen, stringResource(R.string.status_registered))
        SipConnectionState.CONNECTING -> Quad(StatusAmberBg, StatusAmber, StatusAmber, stringResource(R.string.status_connecting))
        SipConnectionState.OFFLINE, SipConnectionState.ERROR -> Quad(StatusRedBg, StatusRed, StatusRed, stringResource(R.string.status_offline))
    }

    Surface(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("sip_status_pill"),
        shape = CircleShape,
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = textColor
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun ColorOsTabButton(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) BrandMint else InkPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(3.dp)
                .clip(CircleShape)
                .background(if (selected) BrandMint else Color.Transparent)
        )
    }
}

@Composable
private fun PhoneRecentsTabContent(
    logs: List<CallLogEntity>,
    totalLogsCount: Int,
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
    onToggleSelectLog: (Long) -> Unit,
    onCallLogClick: (String, String?) -> Unit,
    onCallLogInfoClick: (String) -> Unit
) {
    val timeFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val dateHeaderFormatter = remember { SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()) }

    val groupedByDate = remember(logs) {
        val todayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val yesterdayStart = todayStart - 86_400_000L

        val map = LinkedHashMap<String, MutableList<CallLogEntity>>()
        logs.forEach { log ->
            val label = when {
                log.timestampMillis >= todayStart -> "Today"
                log.timestampMillis >= yesterdayStart -> "Yesterday"
                else -> dateHeaderFormatter.format(Date(log.timestampMillis))
            }
            map.getOrPut(label) { mutableListOf() }.add(log)
        }
        map
    }

    val metrics = LocalAppDisplayMetrics.current

    Column(modifier = Modifier.fillMaxSize()) {
        // Call History Filter Tabs: All | Missed | Incoming | Outgoing (always visible)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentPadding = PaddingValues(horizontal = metrics.horizontalGutter),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        .heightIn(min = 36.dp)
                        .clip(CircleShape)
                        .clickable { onSelectFilter(filter) }
                        .testTag("history_filter_${filter.name.lowercase()}"),
                    shape = CircleShape,
                    color = when {
                        selected && filter == CallHistoryFilter.MISSED -> StatusRedBg
                        selected -> BrandMintSoft
                        else -> SurfaceMuted
                    },
                    border = BorderStroke(
                        width = if (selected) 1.2.dp else 1.dp,
                        color = when {
                            selected && filter == CallHistoryFilter.MISSED -> CallHangupRed.copy(alpha = 0.5f)
                            selected -> BrandMint
                            else -> Color.Transparent
                        }
                    )
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = when {
                                selected && filter == CallHistoryFilter.MISSED -> CallHangupRed
                                selected -> BrandMintOnSoft
                                else -> InkSecondary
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
                color = BrandMintSoft
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onToggleSelectAll) {
                        Text(
                            text = if (selectedIds.size == logs.size && logs.isNotEmpty()) "Deselect All" else "Select All",
                            color = BrandMintOnSoft,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "${selectedIds.size} selected",
                        style = MaterialTheme.typography.labelMedium,
                        color = InkSecondary
                    )
                    TextButton(
                        onClick = onDeleteSelected,
                        enabled = selectedIds.isNotEmpty()
                    ) {
                        Text(
                            text = "Delete",
                            color = if (selectedIds.isNotEmpty()) CallHangupRed else InkTertiary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Dialpad Match Filter Header
        if (dialFilterActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Matching recent calls",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
                Text(
                    text = "Clear",
                    style = MaterialTheme.typography.labelMedium,
                    color = BrandMintOnSoft,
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
                    .padding(horizontal = 32.dp, vertical = 48.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 48.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(BrandMintSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Dialpad,
                            contentDescription = null,
                            tint = BrandMint,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = emptyTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = emptySubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = 2.dp,
                    bottom = if (isDialpadOpen) 380.dp else 110.dp
                )
            ) {
                groupedByDate.forEach { (dateHeader, dayLogs) ->
                    item(key = "date_header_$dateHeader") {
                        Text(
                            text = dateHeader,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = InkSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = metrics.horizontalGutter, end = metrics.horizontalGutter, top = 12.dp, bottom = 4.dp)
                                .testTag("call_history_date_header_$dateHeader")
                        )
                    }
                    items(dayLogs, key = { it.id }) { log ->
                    val isSelected = selectedIds.contains(log.id)
                    val title = log.displayName?.takeIf { it.isNotBlank() } ?: log.number
                    val subtitle = if (!log.displayName.isNullOrBlank()) log.number else log.statusLabel
                    val isMissed = log.callDirection == CallDirection.MISSED

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isEditMode) {
                                    onToggleSelectLog(log.id)
                                } else {
                                    onCallLogClick(log.number, log.displayName)
                                }
                            }
                            .padding(horizontal = metrics.horizontalGutter, vertical = 13.dp)
                            .testTag("call_log_row_${log.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isEditMode) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) BrandMint else Color.Transparent)
                                    .border(
                                        width = 1.5.dp,
                                        color = if (isSelected) BrandMint else Color(0xFFC7C7CC),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        } else {
                            val dirIcon = when (log.callDirection) {
                                CallDirection.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
                                CallDirection.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
                                CallDirection.MISSED -> Icons.AutoMirrored.Rounded.CallMissed
                            }
                            Icon(
                                imageVector = dirIcon,
                                contentDescription = log.callDirection.name,
                                tint = if (isMissed) CallHangupRed else InkTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Normal,
                                color = if (isMissed) CallHangupRed else InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // Per-log Line Badge (SIM 1/2 or SIP 1/2/3)
                                val isSimLog = log.id < 0L
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (isSimLog) SurfaceMuted else BrandMintSoft
                                ) {
                                    Text(
                                        text = if (isSimLog) "SIM ${log.accountSlot}" else "SIP ${log.accountSlot}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSimLog) InkSecondary else BrandMintOnSoft,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = timeFormatter.format(Date(log.timestampMillis)),
                            style = MaterialTheme.typography.bodySmall,
                            color = InkTertiary
                        )

                        if (!isEditMode) {
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = { onCallLogInfoClick(log.number) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("call_log_info_${log.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = "Call details for $title",
                                    tint = InkPrimary,
                                    modifier = Modifier.size(21.dp)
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
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val metrics = LocalAppDisplayMetrics.current

    val filtered = remember(contacts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        val qDigits = DialerRepository.normalizeDigits(q)
        if (q.isEmpty()) contacts
        else contacts.filter { item ->
            item.name.lowercase().contains(q) ||
                item.phoneNumbers.any { entry ->
                    entry.number.lowercase().contains(q) ||
                        (qDigits.isNotEmpty() && DialerRepository.normalizeDigits(entry.number).contains(qDigits))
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
                .padding(horizontal = metrics.horizontalGutter, vertical = 6.dp)
                .testTag("contacts_search_input"),
            placeholder = {
                Text(
                    text = stringResource(R.string.search_contacts_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkTertiary
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search contacts",
                    tint = InkSecondary
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = InkSecondary
                        )
                    }
                }
            },
            singleLine = true,
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SurfaceWhite,
                unfocusedContainerColor = SurfaceMuted,
                focusedBorderColor = BrandMint,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = InkPrimary,
                unfocusedTextColor = InkPrimary
            )
        )

        if (!hasContactsPermission) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onRequestSyncContacts)
                    .testTag("sync_device_contacts_banner"),
                shape = RoundedCornerShape(16.dp),
                color = BrandMintSoft,
                border = BorderStroke(1.dp, BrandMint.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Contacts,
                            contentDescription = null,
                            tint = BrandMintOnSoft,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Tap to sync Android device contacts",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = BrandMintOnSoft
                        )
                    }
                    Text(
                        text = "Sync",
                        style = MaterialTheme.typography.labelLarge,
                        color = BrandMintOnSoft
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 44.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(SurfaceMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Contacts,
                            contentDescription = null,
                            tint = InkSecondary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (searchQuery.isNotBlank()) "No matching contacts" else stringResource(R.string.empty_contacts_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (searchQuery.isNotBlank()) "Try a different name or phone number." else stringResource(R.string.empty_contacts_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary,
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
                        .padding(end = 26.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 110.dp)
                ) {
                    grouped.forEach { (letter, sectionContacts) ->
                        item(key = "header_$letter") {
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.labelLarge,
                                color = InkSecondary,
                                modifier = Modifier.padding(start = metrics.horizontalGutter, top = 10.dp, bottom = 4.dp)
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
                                    .padding(start = metrics.horizontalGutter, end = 10.dp, top = 10.dp, bottom = 10.dp)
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
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = contact.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Normal,
                                            color = InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (!contact.isDeviceContact) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = BrandMintSoft
                                            ) {
                                                Text(
                                                    text = "SIP",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = BrandMintOnSoft,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    val extraCount = (contact.phoneNumbers.size - 1).coerceAtLeast(0)
                                    Text(
                                        text = if (extraCount > 0) "${contact.phoneNumber}  +$extraCount more" else contact.phoneNumber,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (contact.isFavorite) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = "Favorite",
                                        tint = FavoriteGold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }

                                // Direct Quick Call Button right on every contact card
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(BrandMintSoft)
                                        .clickable {
                                            onCallContactClick(contact.phoneNumber, contact.name)
                                        }
                                        .testTag("contact_call_${contact.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Call,
                                        contentDescription = "Quick call ${contact.name}",
                                        tint = BrandMintOnSoft,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                // Card Overflow Menu (Edit / Delete) for saved SIP contacts
                                if (!contact.isDeviceContact) {
                                    Box {
                                        IconButton(
                                            onClick = { cardMenuExpanded = true },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("contact_menu_${contact.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MoreVert,
                                                contentDescription = "More actions for ${contact.name}",
                                                tint = InkSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = cardMenuExpanded,
                                            onDismissRequest = { cardMenuExpanded = false },
                                            containerColor = SurfaceWhite,
                                            shape = RoundedCornerShape(18.dp)
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.edit_contact)) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Edit,
                                                        contentDescription = null,
                                                        tint = InkPrimary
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
                                                        color = CallHangupRed
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = null,
                                                        tint = CallHangupRed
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
                            .padding(end = 4.dp, top = 16.dp, bottom = 100.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        letters.forEach { letter ->
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = InkTertiary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        val targetIdx = sectionPositions[letter] ?: 0
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(targetIdx)
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
