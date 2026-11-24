package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ContactItem
import com.example.data.ContactPhoneEntry
import com.example.data.DialerRepository
import com.example.data.RecordingPlaybackState
import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity
import com.example.data.local.CallRecordingEntity
import com.example.ui.theme.BrandMint
import com.example.ui.theme.BrandMintOnSoft
import com.example.ui.theme.BrandMintSoft
import com.example.ui.theme.CallHangupRed
import com.example.ui.theme.FavoriteGold
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceLight
import com.example.ui.theme.SurfaceMuted
import com.example.ui.theme.SurfacePillNeutral
import com.example.ui.theme.SurfaceWhite
import com.example.ui.theme.avatarColorForName
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun CallDetailsScreen(
    number: String,
    displayName: String?,
    logsForNumber: List<CallLogEntity>,
    onBack: () -> Unit,
    onCall: (String, String?) -> Unit,
    onSaveContact: (String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val dateFormatter = remember { SimpleDateFormat("MM/dd/yy h:mm a", Locale.getDefault()) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceLight)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("call_detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = InkPrimary
                    )
                }

                Row {
                    if (displayName.isNullOrBlank()) {
                        IconButton(
                            onClick = { onSaveContact(number) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("call_detail_save_contact")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Save to Contacts",
                                tint = InkPrimary
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            copyTextToClipboard(context, number)
                            onNotify("Number copied to clipboard")
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy number",
                            tint = InkPrimary
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(CircleShape)
                        .background(
                            if (displayName.isNullOrBlank()) Color(0xFFD8D8DA)
                            else avatarColorForName(displayName)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (displayName.isNullOrBlank()) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(62.dp)
                        )
                    } else {
                        Text(
                            text = displayName.first().uppercase(),
                            color = Color.White,
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Light
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = displayName?.takeIf { it.isNotBlank() } ?: number,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Normal,
                    color = InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!displayName.isNullOrBlank()) {
                    Text(
                        text = number,
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(44.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DetailActionCircle(
                        icon = Icons.Rounded.Call,
                        label = stringResource(R.string.action_call),
                        enabled = true,
                        onClick = { onCall(number, displayName) },
                        testTag = "detail_action_call"
                    )
                    DetailActionCircle(
                        icon = Icons.AutoMirrored.Rounded.Message,
                        label = stringResource(R.string.action_message),
                        enabled = true,
                        onClick = { launchNativeSms(context, number, onNotify) },
                        testTag = "detail_action_message"
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                color = SurfaceDivider
            )

            Text(
                text = "Call logs (${logsForNumber.size})",
                style = MaterialTheme.typography.labelLarge,
                color = InkSecondary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(logsForNumber, key = { it.id }) { log ->
                    val isMissed = log.callDirection == CallDirection.MISSED
                    val icon = when (log.callDirection) {
                        CallDirection.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
                        CallDirection.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
                        CallDirection.MISSED -> Icons.AutoMirrored.Rounded.CallMissed
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = dateFormatter.format(Date(log.timestampMillis)),
                                style = MaterialTheme.typography.bodyLarge,
                                color = InkPrimary
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (isMissed) CallHangupRed else InkTertiary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = BrandMintSoft
                                ) {
                                    Text(
                                        text = "SIP ${log.accountSlot}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandMintOnSoft,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                                Text(
                                    text = log.number,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                            }
                        }
                        Text(
                            text = log.statusLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isMissed) CallHangupRed else InkSecondary
                        )
                    }
                }
            }
        }
    }
}

/**
 * Contact Details screen matching the clean white ColorOS Contact Page design:
 * - Pinned top app bar with Back, Favorite, and More menu
 * - Centered avatar, contact name, and Call quick-action button (opens multi-number picker sheet when >1 number)
 * - Full list of saved phone numbers with Recent badge & Message button per number
 * - Matching Call Logs section with inline Call Recording play/pause & expandable seek bar whenever recordings exist
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactDetailsScreen(
    contact: ContactItem,
    callLogsForContact: List<CallLogEntity>,
    recordingsForContact: List<CallRecordingEntity>,
    playbackState: RecordingPlaybackState,
    onBack: () -> Unit,
    onCall: (String, String?) -> Unit,
    onToggleFavorite: (ContactItem) -> Unit,
    onEditLocal: (ContactItem) -> Unit,
    onDeleteLocal: (ContactItem) -> Unit,
    onTogglePlayRecording: (CallRecordingEntity) -> Unit,
    onSeekRecording: (Int) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val avatarColor = remember(contact.name) { avatarColorForName(contact.name) }
    val dateFormatter = remember { SimpleDateFormat("MM/dd/yy h:mm a", Locale.getDefault()) }

    var moreMenuExpanded by remember { mutableStateOf(false) }
    var showNumberPickerSheet by remember { mutableStateOf(false) }
    var showAllLogs by remember { mutableStateOf(false) }

    val allNumbers = remember(contact) {
        contact.phoneNumbers.ifEmpty { listOf(ContactPhoneEntry(contact.phoneNumber, "Mobile")) }
    }

    // Most recently called number among this contact's saved numbers for the "Recent" pill
    val mostRecentCalledNumber = remember(callLogsForContact, allNumbers) {
        val latest = callLogsForContact.firstOrNull()?.number ?: return@remember null
        allNumbers.firstOrNull { DialerRepository.numbersMatch(it.number, latest) }?.number
    }

    // Pair recordings to matching call logs (within 3 minutes of log timestamp) + track any standalone recordings
    val (recordingByLogId, unmatchedRecordings) = remember(callLogsForContact, recordingsForContact) {
        val usedRecIds = HashSet<Long>()
        val paired = HashMap<Long, CallRecordingEntity>()
        callLogsForContact.forEach { log ->
            val match = recordingsForContact.firstOrNull { rec ->
                !usedRecIds.contains(rec.id) &&
                    DialerRepository.numbersMatch(rec.callerNumber, log.number) &&
                    abs(rec.createdAtMillis - log.timestampMillis) <= 180_000L
            }
            if (match != null) {
                paired[log.id] = match
                usedRecIds.add(match.id)
            }
        }
        val remaining = recordingsForContact.filterNot { usedRecIds.contains(it.id) }
        paired to remaining
    }

    val displayedLogs = remember(callLogsForContact, showAllLogs) {
        if (showAllLogs) callLogsForContact else callLogsForContact.take(4)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SurfaceWhite)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Sticky Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceWhite)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("contact_detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = InkPrimary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!contact.isDeviceContact) {
                        IconButton(
                            onClick = { onEditLocal(contact) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("contact_detail_edit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.edit_contact),
                                tint = InkPrimary
                            )
                        }
                        IconButton(
                            onClick = { onToggleFavorite(contact) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("contact_detail_favorite_button")
                        ) {
                            Icon(
                                imageVector = if (contact.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = "Toggle favorite",
                                tint = if (contact.isFavorite) FavoriteGold else InkPrimary
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { moreMenuExpanded = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("contact_detail_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                tint = InkPrimary
                            )
                        }

                        DropdownMenu(
                            expanded = moreMenuExpanded,
                            onDismissRequest = { moreMenuExpanded = false },
                            containerColor = SurfaceWhite,
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            if (!contact.isDeviceContact) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.edit_contact)) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = InkPrimary)
                                    },
                                    onClick = {
                                        moreMenuExpanded = false
                                        onEditLocal(contact)
                                    },
                                    modifier = Modifier.testTag("contact_detail_menu_edit")
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Copy primary number") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = InkPrimary)
                                },
                                onClick = {
                                    moreMenuExpanded = false
                                    copyTextToClipboard(context, contact.phoneNumber)
                                    onNotify("Number copied to clipboard")
                                }
                            )
                            if (!contact.isDeviceContact) {
                                DropdownMenuItem(
                                    text = { Text("Delete contact", color = CallHangupRed) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = CallHangupRed)
                                    },
                                    onClick = {
                                        moreMenuExpanded = false
                                        onDeleteLocal(contact)
                                    },
                                    modifier = Modifier.testTag("contact_detail_delete_button")
                                )
                            }
                        }
                    }
                }
            }

            // Full-Page Scroll Content
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 48.dp)
            ) {
                // Contact Header (Avatar + Name + Centered Call Quick Action)
                item(key = "contact_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(CircleShape)
                                .background(avatarColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = contact.name.trim().firstOrNull()?.uppercase() ?: "?",
                                color = Color.White,
                                fontSize = 40.sp,
                                fontWeight = FontWeight.Normal
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = contact.name,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Normal,
                            color = Color(0xFF141414),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(22.dp))

                        // Centered Quick Call Action (opens Number Picker when multiple numbers exist)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    if (allNumbers.size > 1) {
                                        showNumberPickerSheet = true
                                    } else {
                                        onCall(allNumbers.first().number, contact.name)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("contact_action_call")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFECECEC)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Call,
                                    contentDescription = stringResource(R.string.action_call),
                                    tint = Color(0xFF444444),
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.action_call),
                                fontSize = 13.5.sp,
                                color = Color(0xFF3A3A3A)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = Color(0xFFF0F0F0))
                }

                // Saved Phone Numbers List (supports 1 or multiple numbers per contact)
                items(allNumbers, key = { "num_${it.number}_${it.label}" }) { entry ->
                    val isRecent = mostRecentCalledNumber != null &&
                        DialerRepository.numbersMatch(entry.number, mostRecentCalledNumber)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onCall(entry.number, contact.name) }
                                .padding(vertical = 6.dp)
                                .testTag("contact_number_call_${entry.number}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Call ${entry.number}",
                                tint = Color(0xFF444444),
                                modifier = Modifier.size(20.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = entry.number,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = Color(0xFF161616),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isRecent) {
                                        Surface(
                                            shape = RoundedCornerShape(5.dp),
                                            color = Color(0xFFE6E6E6)
                                        ) {
                                            Text(
                                                text = "Recent",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = Color(0xFF777777),
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = entry.label,
                                    fontSize = 13.5.sp,
                                    color = Color(0xFF777777)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFECECEC))
                                .clickable { launchNativeSms(context, entry.number, onNotify) }
                                .testTag("contact_number_msg_${entry.number}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Message,
                                contentDescription = "Message ${entry.number}",
                                tint = Color(0xFF444444),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Contact Source Indicator
                item(key = "contact_source_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (contact.isDeviceContact) BrandMintSoft else SurfaceMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (contact.isDeviceContact) "D" else "C",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (contact.isDeviceContact) BrandMintOnSoft else InkSecondary
                            )
                        }
                        Text(
                            text = if (contact.isDeviceContact) "Device Contact • CLros Sip" else "CLros Sip Local Contact",
                            fontSize = 14.5.sp,
                            color = Color(0xFF333333)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(color = Color(0xFFF0F0F0))
                }

                // Call Logs & Inline Call Recording Player Section
                item(key = "call_logs_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Call logs",
                            fontSize = 14.sp,
                            color = Color(0xFF777777)
                        )
                        if (callLogsForContact.size > 4) {
                            Text(
                                text = if (showAllLogs) "Show less" else "View all",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = BrandMintOnSoft,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showAllLogs = !showAllLogs }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("contact_logs_view_all")
                            )
                        }
                    }
                }

                if (displayedLogs.isEmpty() && unmatchedRecordings.isEmpty()) {
                    item(key = "contact_logs_empty") {
                        Text(
                            text = "No call history with ${contact.name} yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkTertiary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                        )
                    }
                } else {
                    items(displayedLogs, key = { "clog_${it.id}" }) { log ->
                        val pairedRecording = recordingByLogId[log.id]
                        ContactCallLogRow(
                            log = log,
                            recording = pairedRecording,
                            playbackState = playbackState,
                            dateFormatter = dateFormatter,
                            onTogglePlayRecording = onTogglePlayRecording,
                            onSeekRecording = onSeekRecording
                        )
                    }

                    // Show any additional recordings for this contact not tied to an existing log row
                    if (unmatchedRecordings.isNotEmpty()) {
                        item(key = "standalone_recordings_header") {
                            Text(
                                text = "Saved Call Recordings (${unmatchedRecordings.size})",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF777777),
                                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp)
                            )
                        }
                        items(unmatchedRecordings, key = { "crec_${it.id}" }) { rec ->
                            StandaloneContactRecordingRow(
                                recording = rec,
                                playbackState = playbackState,
                                dateFormatter = dateFormatter,
                                onTogglePlay = onTogglePlayRecording,
                                onSeek = onSeekRecording
                            )
                        }
                    }
                }
            }
        }
    }

    // Multi-Number Picker Bottom Sheet (shown when tapping header Call on a multi-number contact)
    if (showNumberPickerSheet && allNumbers.size > 1) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showNumberPickerSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceWhite,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp)
            ) {
                Text(
                    text = "Choose number to call",
                    style = MaterialTheme.typography.labelLarge,
                    color = InkSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                allNumbers.forEachIndexed { idx, entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showNumberPickerSheet = false
                                onCall(entry.number, contact.name)
                            }
                            .padding(horizontal = 20.dp, vertical = 16.dp)
                            .testTag("choose_number_option_$idx"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = entry.number,
                            fontSize = 17.sp,
                            color = Color(0xFF161616)
                        )
                        Text(
                            text = entry.label,
                            fontSize = 12.5.sp,
                            color = InkSecondary
                        )
                    }
                    HorizontalDivider(color = Color(0xFFEEEEEE))
                }
                TextButton(
                    onClick = { showNumberPickerSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("choose_number_cancel")
                ) {
                    Text("Cancel", fontSize = 16.sp, color = InkSecondary)
                }
            }
        }
    }
}

@Composable
private fun ContactCallLogRow(
    log: CallLogEntity,
    recording: CallRecordingEntity?,
    playbackState: RecordingPlaybackState,
    dateFormatter: SimpleDateFormat,
    onTogglePlayRecording: (CallRecordingEntity) -> Unit,
    onSeekRecording: (Int) -> Unit
) {
    val isMissed = log.callDirection == CallDirection.MISSED
    val dirIcon = when (log.callDirection) {
        CallDirection.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
        CallDirection.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
        CallDirection.MISSED -> Icons.AutoMirrored.Rounded.CallMissed
    }
    val isThisRecActive = recording != null && playbackState.activeRecordingId == recording.id
    val isThisRecPlaying = isThisRecActive && playbackState.isPlaying

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        // Top Row: DateTime + Optional Inline Circular Play/Pause Toggle + Status Text
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = dateFormatter.format(Date(log.timestampMillis)),
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color(0xFF161616),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (recording != null) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { onTogglePlayRecording(recording) }
                            .testTag("contact_log_play_${recording.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .border(1.5.dp, Color(0xFF222222), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isThisRecPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isThisRecPlaying) "Pause recording" else "Play call recording",
                                tint = Color(0xFF222222),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = log.statusLabel,
                fontSize = 13.5.sp,
                color = if (isMissed) CallHangupRed else Color(0xFF777777),
                maxLines = 1
            )
        }

        // Meta Row: Direction Icon + Outlined Mini SIP Slot Box + Recording Badge + Number
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = dirIcon,
                contentDescription = log.callDirection.name,
                tint = if (isMissed) CallHangupRed else Color(0xFF888888),
                modifier = Modifier.size(14.dp)
            )
            Box(
                modifier = Modifier
                    .width(14.dp)
                    .height(17.dp)
                    .border(1.2.dp, Color(0xFF888888), RoundedCornerShape(2.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${log.accountSlot}",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF666666)
                )
            }
            if (recording != null) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = "Call recording available",
                    tint = BrandMintOnSoft,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = log.number,
                fontSize = 13.5.sp,
                color = Color(0xFF888888),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Inline Expandable Audio Player Bar (shown when recording is active)
        AnimatedVisibility(
            visible = isThisRecActive && recording != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            if (recording != null) {
                InlineContactRecordingScrubber(
                    recordingId = recording.id,
                    positionMs = playbackState.positionMs,
                    durationMs = playbackState.durationMs.coerceAtLeast(recording.durationSeconds * 1000).coerceAtLeast(1),
                    onSeek = onSeekRecording
                )
            }
        }
    }
}

@Composable
private fun StandaloneContactRecordingRow(
    recording: CallRecordingEntity,
    playbackState: RecordingPlaybackState,
    dateFormatter: SimpleDateFormat,
    onTogglePlay: (CallRecordingEntity) -> Unit,
    onSeek: (Int) -> Unit
) {
    val isActive = playbackState.activeRecordingId == recording.id
    val isPlaying = isActive && playbackState.isPlaying

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = dateFormatter.format(Date(recording.createdAtMillis)),
                    fontSize = 15.5.sp,
                    color = Color(0xFF161616)
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onTogglePlay(recording) }
                        .testTag("contact_standalone_play_${recording.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .border(1.5.dp, Color(0xFF222222), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause recording" else "Play recording",
                            tint = Color(0xFF222222),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Text(
                text = formatInlineSeconds(recording.durationSeconds),
                fontSize = 13.5.sp,
                color = Color(0xFF777777)
            )
        }

        AnimatedVisibility(
            visible = isActive,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            InlineContactRecordingScrubber(
                recordingId = recording.id,
                positionMs = playbackState.positionMs,
                durationMs = playbackState.durationMs.coerceAtLeast(recording.durationSeconds * 1000).coerceAtLeast(1),
                onSeek = onSeek
            )
        }
    }
}

@Composable
private fun InlineContactRecordingScrubber(
    recordingId: Long,
    positionMs: Int,
    durationMs: Int,
    onSeek: (Int) -> Unit
) {
    val safePos = positionMs.coerceIn(0, durationMs)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        Slider(
            value = safePos.toFloat(),
            onValueChange = { onSeek(it.toInt()) },
            valueRange = 0f..durationMs.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF3A3A3A),
                activeTrackColor = Color(0xFF3A3A3A),
                inactiveTrackColor = Color(0xFFDCDCDC)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("contact_recording_slider_$recordingId")
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatInlineSeconds(safePos / 1000),
                fontSize = 13.sp,
                color = Color(0xFF888888)
            )
            Text(
                text = formatInlineSeconds(durationMs / 1000),
                fontSize = 13.sp,
                color = Color(0xFF888888)
            )
        }
    }
}

private fun formatInlineSeconds(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return "%02d:%02d".format(safe / 60, safe % 60)
}

@Composable
private fun DetailActionCircle(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(if (enabled) SurfacePillNeutral else SurfaceMuted),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) InkPrimary else InkTertiary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (enabled) InkSecondary else InkTertiary
        )
    }
}

@Composable
fun AddContactDialog(
    initialPhone: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember(initialPhone) { mutableStateOf(initialPhone) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text(
                text = stringResource(R.string.add_contact),
                style = MaterialTheme.typography.titleLarge,
                color = InkPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandMint,
                        focusedLabelColor = BrandMintOnSoft
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_contact_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone / SIP Number") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandMint,
                        focusedLabelColor = BrandMintOnSoft
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_contact_phone_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, phone) },
                enabled = name.isNotBlank() && phone.isNotBlank(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = BrandMint),
                modifier = Modifier.testTag("add_contact_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = InkSecondary)
            }
        }
    )
}

@Composable
fun EditContactDialog(
    contact: ContactItem,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by remember(contact.id) { mutableStateOf(contact.name) }
    var phone by remember(contact.id) { mutableStateOf(contact.phoneNumber) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text(
                text = stringResource(R.string.edit_contact),
                style = MaterialTheme.typography.titleLarge,
                color = InkPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandMint,
                        focusedLabelColor = BrandMintOnSoft
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_contact_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone / SIP Number") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandMint,
                        focusedLabelColor = BrandMintOnSoft
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_contact_phone_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, phone) },
                enabled = name.isNotBlank() && phone.isNotBlank(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = BrandMint),
                modifier = Modifier.testTag("edit_contact_save_button")
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = InkSecondary)
            }
        }
    )
}

@Composable
fun DeleteContactConfirmDialog(
    contact: ContactItem,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text(
                text = stringResource(R.string.delete_contact_title),
                style = MaterialTheme.typography.titleLarge,
                color = InkPrimary
            )
        },
        text = {
            Text(
                text = stringResource(R.string.delete_contact_confirm, contact.name),
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CallHangupRed,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("delete_contact_confirm_button")
            ) {
                Text(stringResource(R.string.action_delete))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("delete_contact_cancel_button")
            ) {
                Text(stringResource(R.string.action_cancel), color = InkSecondary)
            }
        }
    )
}

private fun copyTextToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Phone number", text))
}

private fun launchNativeSms(context: Context, number: String, onNotify: (String) -> Unit) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}"))
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        onNotify("No SMS app available on this device")
    }
}
