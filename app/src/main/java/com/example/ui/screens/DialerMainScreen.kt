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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ContactItem
import com.example.data.DialerRepository
import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity
import com.example.sip.SipAccountStatus
import com.example.sip.SipConnectionState
import com.example.ui.DialerTab
import com.example.ui.DialerUiState
import com.example.ui.components.DialpadSheet
import com.example.ui.theme.BrandMint
import com.example.ui.theme.BrandMintOnSoft
import com.example.ui.theme.BrandMintSoft
import com.example.ui.theme.CallHangupRed
import com.example.ui.theme.FavoriteGold
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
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
import java.util.Date
import java.util.Locale

@Composable
fun DialerMainScreen(
    uiState: DialerUiState,
    accountStatus: SipAccountStatus,
    callLogs: List<CallLogEntity>,
    contacts: List<ContactItem>,
    hasTopFloatingPill: Boolean,
    onSelectTab: (DialerTab) -> Unit,
    onToggleEditMode: () -> Unit,
    onToggleLogSelection: (Long) -> Unit,
    onToggleSelectAllLogs: () -> Unit,
    onDeleteSelectedLogs: () -> Unit,
    onCallClick: (String, String?) -> Unit,
    onOpenCallDetails: (String) -> Unit,
    onOpenContactDetails: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRequestSyncContacts: () -> Unit,
    onOpenAddContact: (String) -> Unit,
    onOpenDialpad: () -> Unit,
    onCloseDialpad: () -> Unit,
    onDialDigit: (Char) -> Unit,
    onDialBackspace: () -> Unit,
    onDialClear: () -> Unit,
    onPlaceCallFromDialpad: () -> Unit,
    onReRegisterSip: () -> Unit,
    onOpenAccountInfo: () -> Unit,
    onClearHistory: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var overflowMenuExpanded by remember { mutableStateOf(false) }

    val matchedDialContact = remember(uiState.dialedNumber, contacts) {
        val digits = DialerRepository.normalizeDigits(uiState.dialedNumber)
        if (digits.length < 2) null
        else contacts.firstOrNull {
            DialerRepository.normalizeDigits(it.phoneNumber).contains(digits)
        }?.let { "${it.name} (${it.phoneNumber})" }
    }

    val filteredCallLogs = remember(callLogs, uiState.dialedNumber) {
        val query = DialerRepository.normalizeDigits(uiState.dialedNumber)
        if (query.isEmpty()) callLogs
        else callLogs.filter { log ->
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
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = if (hasTopFloatingPill) 78.dp else 0.dp)
            ) {
                // Top Header Bar: Left Edit | Right Live SIP Status Pill + Three-Dot (⋮) Menu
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
                        SipStatusPill(
                            state = accountStatus.state,
                            onClick = { overflowMenuExpanded = true }
                        )

                        Box {
                            IconButton(
                                onClick = { overflowMenuExpanded = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("overflow_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "More options",
                                    tint = InkPrimary
                                )
                            }

                            DropdownMenu(
                                expanded = overflowMenuExpanded,
                                onDismissRequest = { overflowMenuExpanded = false },
                                containerColor = SurfaceWhite,
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                // Account Summary Header
                                Column(
                                    modifier = Modifier
                                        .width(230.dp)
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = accountStatus.username.ifBlank { "Bangla Call" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = InkPrimary
                                    )
                                    Text(
                                        text = "${accountStatus.domain} • ${accountStatus.transport.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary
                                    )
                                }
                                HorizontalDivider(color = SurfaceDivider)

                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_re_register)) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = BrandMintOnSoft)
                                    },
                                    onClick = {
                                        overflowMenuExpanded = false
                                        onReRegisterSip()
                                    },
                                    modifier = Modifier.testTag("menu_re_register")
                                )

                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_account_info)) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Info, contentDescription = null, tint = InkPrimary)
                                    },
                                    onClick = {
                                        overflowMenuExpanded = false
                                        onOpenAccountInfo()
                                    },
                                    modifier = Modifier.testTag("menu_account_info")
                                )

                                if (callLogs.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.menu_clear_history)) },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = InkSecondary)
                                        },
                                        onClick = {
                                            overflowMenuExpanded = false
                                            onClearHistory()
                                        },
                                        modifier = Modifier.testTag("menu_clear_history")
                                    )
                                }

                                HorizontalDivider(color = SurfaceDivider)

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
                                            Icons.AutoMirrored.Rounded.Logout,
                                            contentDescription = null,
                                            tint = CallHangupRed
                                        )
                                    },
                                    onClick = {
                                        overflowMenuExpanded = false
                                        onLogout()
                                    },
                                    modifier = Modifier.testTag("menu_logout")
                                )
                            }
                        }
                    }
                }

                // ColorOS Top Navigation Tabs: Phone | Contacts
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ColorOsTabButton(
                        title = stringResource(R.string.tab_phone),
                        selected = uiState.activeTab == DialerTab.PHONE,
                        onClick = { onSelectTab(DialerTab.PHONE) },
                        testTag = "tab_phone"
                    )
                    ColorOsTabButton(
                        title = stringResource(R.string.tab_contacts),
                        selected = uiState.activeTab == DialerTab.CONTACTS,
                        onClick = { onSelectTab(DialerTab.CONTACTS) },
                        testTag = "tab_contacts"
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Active Tab Body
                when (uiState.activeTab) {
                    DialerTab.PHONE -> {
                        PhoneRecentsTabContent(
                            logs = filteredCallLogs,
                            dialFilterActive = uiState.dialedNumber.isNotEmpty(),
                            isEditMode = uiState.isEditMode,
                            selectedIds = uiState.selectedLogIds,
                            isDialpadOpen = uiState.isDialpadOpen,
                            onClearDialFilter = onDialClear,
                            onToggleSelectAll = onToggleSelectAllLogs,
                            onDeleteSelected = onDeleteSelectedLogs,
                            onToggleSelectLog = onToggleLogSelection,
                            onCallLogClick = onCallClick,
                            onCallLogInfoClick = onOpenCallDetails
                        )
                    }

                    DialerTab.CONTACTS -> {
                        ContactsTabContent(
                            contacts = contacts,
                            searchQuery = uiState.contactSearchQuery,
                            hasContactsPermission = uiState.hasContactsPermission,
                            onSearchChange = onSearchQueryChange,
                            onRequestSyncContacts = onRequestSyncContacts,
                            onContactClick = onOpenContactDetails
                        )
                    }
                }
            }

            // Bottom-Right Mint-Green Floating Dialpad Button (#25D38A) on Phone Tab
            AnimatedVisibility(
                visible = uiState.activeTab == DialerTab.PHONE && !uiState.isDialpadOpen && !uiState.isEditMode,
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
                visible = uiState.activeTab == DialerTab.CONTACTS,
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

            // Slide-Up T9 Dialpad Sheet
            AnimatedVisibility(
                visible = uiState.isDialpadOpen,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                DialpadSheet(
                    dialedNumber = uiState.dialedNumber,
                    matchedContactLabel = matchedDialContact,
                    onDigitPress = onDialDigit,
                    onBackspace = onDialBackspace,
                    onClearAll = onDialClear,
                    onCallClick = onPlaceCallFromDialpad,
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
    dialFilterActive: Boolean,
    isEditMode: Boolean,
    selectedIds: Set<Long>,
    isDialpadOpen: Boolean,
    onClearDialFilter: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onToggleSelectLog: (Long) -> Unit,
    onCallLogClick: (String, String?) -> Unit,
    onCallLogInfoClick: (String) -> Unit
) {
    val timeFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize()) {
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
                        text = stringResource(R.string.empty_recents_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.empty_recents_subtitle),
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
                    top = 4.dp,
                    bottom = if (isDialpadOpen) 380.dp else 110.dp
                )
            ) {
                items(logs, key = { it.id }) { log ->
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
                            .padding(horizontal = 20.dp, vertical = 13.dp)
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
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = BrandMintSoft
                                ) {
                                    Text(
                                        text = "SIP",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandMintOnSoft,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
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

@Composable
private fun ContactsTabContent(
    contacts: List<ContactItem>,
    searchQuery: String,
    hasContactsPermission: Boolean,
    onSearchChange: (String) -> Unit,
    onRequestSyncContacts: () -> Unit,
    onContactClick: (String) -> Unit
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val filtered = remember(contacts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) contacts
        else contacts.filter { item ->
            item.name.lowercase().contains(q) ||
                item.phoneNumber.lowercase().contains(q) ||
                DialerRepository.normalizeDigits(item.phoneNumber).contains(DialerRepository.normalizeDigits(q))
        }
    }

    val grouped = remember(filtered) {
        filtered.groupBy { item ->
            val first = item.name.trim().firstOrNull()?.uppercaseChar() ?: '#'
            if (first in 'A'..'Z') first.toString() else "#"
        }.toSortedMap()
    }

    // Build flat index map for quick alphabet rail scrolling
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
        // ColorOS Rounded Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp)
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

        // Device Contacts Sync Prompt when READ_CONTACTS is not granted yet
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
                                modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp)
                            )
                        }
                        items(sectionContacts, key = { it.id }) { contact ->
                            val avatarColor = remember(contact.name) { avatarColorForName(contact.name) }
                            val initial = contact.name.trim().firstOrNull()?.uppercase() ?: "?"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onContactClick(contact.id) }
                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                                    .testTag("contact_row_${contact.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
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
                                    Text(
                                        text = contact.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = contact.phoneNumber,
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
                            .padding(end = 6.dp, top = 8.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        letters.forEach { letter ->
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = InkSecondary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        sectionPositions[letter]?.let { index ->
                                            coroutineScope.launch {
                                                listState.animateScrollToItem(index)
                                            }
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
