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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Hearing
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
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
import com.example.sip.AppCallingMode
import com.example.sip.SipAccountConfig
import com.example.telecom.TelecomSimInfo
import com.example.ui.theme.BrandMint
import com.example.ui.theme.BrandMintOnSoft
import com.example.ui.theme.BrandMintSoft
import com.example.ui.theme.CallHangupRed
import com.example.ui.theme.FavoriteGold
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.LocalAppDisplayMetrics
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
import kotlin.math.roundToInt

private val ContactActionBg = Color(0xFFECECEC)
private val ContactIconTint = Color(0xFF444444)
private val ContactDividerColor = Color(0xFFF0F0F0)
private val ContactMissedRed = Color(0xFFE03C28)
private val ContactViewAllGreen = Color(0xFF26B868)
private val ContactHighlightGreen = Color(0xFF26C26E)
private val ReceiverBannerDarkBg = Color(0xFF2B2B2B)

@Composable
fun CallDetailsScreen(
    number: String,
    displayName: String?,
    logsForNumber: List<CallLogEntity>,
    recordingsForNumber: List<CallRecordingEntity>,
    playbackState: RecordingPlaybackState,
    onBack: () -> Unit,
    onCall: (String, String?) -> Unit,
    onSaveContact: (String) -> Unit,
    onTogglePlayRecording: (CallRecordingEntity) -> Unit,
    onSeekRecording: (Int) -> Unit,
    onDismissReceiverTip: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val metrics = LocalAppDisplayMetrics.current
    val dateFormatter = remember { SimpleDateFormat("MM/dd/yy h:mm a", Locale.getDefault()) }

    val (recordingByLogId, unmatchedRecordings) = remember(logsForNumber, recordingsForNumber) {
        pairRecordingsWithLogs(logsForNumber, recordingsForNumber)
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

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp)
            ) {
                item(key = "call_detail_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.horizontalGutter, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(metrics.detailAvatarSize)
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
                                    modifier = Modifier.size(metrics.detailAvatarSize * 0.65f)
                                )
                            } else {
                                Text(
                                    text = displayName.first().uppercase(),
                                    color = Color.White,
                                    fontSize = 38.sp,
                                    fontWeight = FontWeight.Normal
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = displayName?.takeIf { it.isNotBlank() } ?: number,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Normal,
                            color = Color(0xFF141414),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!displayName.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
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
                                circleSize = metrics.quickActionCircleSize,
                                onClick = { onCall(number, displayName) },
                                testTag = "detail_action_call"
                            )
                            DetailActionCircle(
                                icon = Icons.AutoMirrored.Rounded.Message,
                                label = stringResource(R.string.action_message),
                                enabled = true,
                                circleSize = metrics.quickActionCircleSize,
                                onClick = { launchNativeSms(context, number, onNotify) },
                                testTag = "detail_action_message"
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = ContactDividerColor)

                    Text(
                        text = "Call logs (${logsForNumber.size})",
                        fontSize = 14.sp,
                        color = Color(0xFF777777),
                        modifier = Modifier.padding(horizontal = metrics.horizontalGutter, vertical = 14.dp)
                    )
                }

                items(logsForNumber, key = { "cdlog_${it.id}" }) { log ->
                    ContactCallLogRow(
                        log = log,
                        recording = recordingByLogId[log.id],
                        playbackState = playbackState,
                        dateFormatter = dateFormatter,
                        horizontalGutter = metrics.horizontalGutter,
                        onTogglePlayRecording = onTogglePlayRecording,
                        onSeekRecording = onSeekRecording
                    )
                }

                if (unmatchedRecordings.isNotEmpty()) {
                    item(key = "call_detail_extra_recs_header") {
                        Text(
                            text = "Saved Call Recordings (${unmatchedRecordings.size})",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF777777),
                            modifier = Modifier.padding(
                                start = metrics.horizontalGutter,
                                end = metrics.horizontalGutter,
                                top = 14.dp,
                                bottom = 6.dp
                            )
                        )
                    }
                    items(unmatchedRecordings, key = { "cdrec_${it.id}" }) { rec ->
                        StandaloneContactRecordingRow(
                            recording = rec,
                            playbackState = playbackState,
                            dateFormatter = dateFormatter,
                            horizontalGutter = metrics.horizontalGutter,
                            onTogglePlay = onTogglePlayRecording,
                            onSeek = onSeekRecording
                        )
                    }
                }
            }
        }

        // Floating Receiver Mode Tip Popup
        AnimatedVisibility(
            visible = playbackState.showReceiverModeTip,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 560.dp)
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            ReceiverModeTipBanner(onDismiss = onDismissReceiverTip)
        }
    }
}

/**
 * Contact Details screen faithfully matching the user's ColorOS Contact Details HTML design:
 * - Pinned white top bar with Back, Edit (local), Favorite star, and More menu
 * - Centered avatar, contact name, and centered Call quick-action button
 * - Saved phone numbers list with "Recent" badge and circular Message buttons
 * - 2-step Number Picker -> Uppercase SIM / SIP Line Picker sheets (with mint highlight)
 * - Call Logs with declined circle-slash icon, mini SIM/SIP slot box, voicemail/recording tape icon,
 *   inline circular play/pause toggle, slim dark-thumb scrubber, and floating receiver-mode popup.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactDetailsScreen(
    contact: ContactItem,
    callLogsForContact: List<CallLogEntity>,
    recordingsForContact: List<CallRecordingEntity>,
    playbackState: RecordingPlaybackState,
    callingMode: AppCallingMode,
    activeSims: List<TelecomSimInfo>,
    configuredAccounts: List<SipAccountConfig>,
    onBack: () -> Unit,
    onCall: (String, String?) -> Unit,
    onCallWithSim: (String, TelecomSimInfo) -> Unit,
    onCallWithSip: (String, String?, Int) -> Unit,
    onToggleFavorite: (ContactItem) -> Unit,
    onEditLocal: (ContactItem) -> Unit,
    onDeleteLocal: (ContactItem) -> Unit,
    onTogglePlayRecording: (CallRecordingEntity) -> Unit,
    onSeekRecording: (Int) -> Unit,
    onDismissReceiverTip: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val metrics = LocalAppDisplayMetrics.current
    val avatarColor = remember(contact.name) { avatarColorForName(contact.name) }
    val dateFormatter = remember { SimpleDateFormat("MM/dd/yy h:mm a", Locale.getDefault()) }

    var moreMenuExpanded by remember { mutableStateOf(false) }
    var showNumberPickerSheet by remember { mutableStateOf(false) }
    var pendingLinePickerNumber by remember { mutableStateOf<String?>(null) }
    var showAllLogs by remember { mutableStateOf(false) }

    val allNumbers = remember(contact) {
        contact.phoneNumbers.ifEmpty { listOf(ContactPhoneEntry(contact.phoneNumber, "Mobile")) }
    }

    val availableSims = remember(callingMode, activeSims) {
        if (callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP) activeSims else emptyList()
    }
    val totalCallingLines = availableSims.size + configuredAccounts.size

    fun triggerCallForNumber(number: String) {
        if (totalCallingLines > 1) {
            pendingLinePickerNumber = number
        } else {
            onCall(number, contact.name)
        }
    }

    val mostRecentCalledNumber = remember(callLogsForContact, allNumbers) {
        val latest = callLogsForContact.firstOrNull()?.number ?: return@remember null
        allNumbers.firstOrNull { DialerRepository.numbersMatch(it.number, latest) }?.number
    }

    val (recordingByLogId, unmatchedRecordings) = remember(callLogsForContact, recordingsForContact) {
        pairRecordingsWithLogs(callLogsForContact, recordingsForContact)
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
            // Sticky / Pinned White Top App Bar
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
                        tint = Color(0xFF181818)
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
                                tint = Color(0xFF181818)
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
                                tint = if (contact.isFavorite) FavoriteGold else Color(0xFF181818)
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
                                tint = Color(0xFF181818)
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
                contentPadding = PaddingValues(bottom = 96.dp)
            ) {
                // Contact Header (Avatar + Name + Centered Call Quick Action)
                item(key = "contact_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.horizontalGutter, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(metrics.detailAvatarSize)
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
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(22.dp))

                        // Centered Quick Call Action (2-step picker when multiple numbers/lines exist)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    if (allNumbers.size > 1) {
                                        showNumberPickerSheet = true
                                    } else {
                                        triggerCallForNumber(allNumbers.first().number)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("contact_action_call")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(metrics.quickActionCircleSize)
                                    .clip(CircleShape)
                                    .background(ContactActionBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Call,
                                    contentDescription = stringResource(R.string.action_call),
                                    tint = ContactIconTint,
                                    modifier = Modifier.size(20.dp)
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
                    HorizontalDivider(color = ContactDividerColor)
                }

                // Saved Phone Numbers List
                items(allNumbers, key = { "num_${it.number}_${it.label}" }) { entry ->
                    val isRecent = mostRecentCalledNumber != null &&
                        DialerRepository.numbersMatch(entry.number, mostRecentCalledNumber)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.horizontalGutter, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { triggerCallForNumber(entry.number) }
                                .padding(vertical = 6.dp)
                                .testTag("contact_number_call_${entry.number}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Call ${entry.number}",
                                tint = ContactIconTint,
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
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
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

                        // 48dp accessible touch target with 44dp #ECECEC circle matching HTML
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { launchNativeSms(context, entry.number, onNotify) }
                                .testTag("contact_number_msg_${entry.number}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(ContactActionBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Message,
                                    contentDescription = "Message ${entry.number}",
                                    tint = ContactIconTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Contact Source Indicator Row
                item(key = "contact_source_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.horizontalGutter, vertical = 10.dp),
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
                            text = if (contact.isDeviceContact) {
                                "Device Contact • CLros Sip"
                            } else {
                                "CLros Sip Local Contact"
                            },
                            fontSize = 14.5.sp,
                            color = Color(0xFF333333)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(color = ContactDividerColor)
                }

                // Call Logs & Inline Call Recording Player Section
                item(key = "call_logs_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.horizontalGutter, vertical = 16.dp),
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
                                color = ContactViewAllGreen,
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
                            modifier = Modifier.padding(horizontal = metrics.horizontalGutter, vertical = 8.dp)
                        )
                    }
                } else {
                    items(displayedLogs, key = { "clog_${it.id}" }) { log ->
                        ContactCallLogRow(
                            log = log,
                            recording = recordingByLogId[log.id],
                            playbackState = playbackState,
                            dateFormatter = dateFormatter,
                            horizontalGutter = metrics.horizontalGutter,
                            onTogglePlayRecording = onTogglePlayRecording,
                            onSeekRecording = onSeekRecording
                        )
                    }

                    if (unmatchedRecordings.isNotEmpty()) {
                        item(key = "standalone_recordings_header") {
                            Text(
                                text = "Saved Call Recordings (${unmatchedRecordings.size})",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF777777),
                                modifier = Modifier.padding(
                                    start = metrics.horizontalGutter,
                                    end = metrics.horizontalGutter,
                                    top = 14.dp,
                                    bottom = 6.dp
                                )
                            )
                        }
                        items(unmatchedRecordings, key = { "crec_${it.id}" }) { rec ->
                            StandaloneContactRecordingRow(
                                recording = rec,
                                playbackState = playbackState,
                                dateFormatter = dateFormatter,
                                horizontalGutter = metrics.horizontalGutter,
                                onTogglePlay = onTogglePlayRecording,
                                onSeek = onSeekRecording
                            )
                        }
                    }
                }
            }
        }

        // Floating Dark Receiver Mode Tip Popup (matches HTML .receiver-popup)
        AnimatedVisibility(
            visible = playbackState.showReceiverModeTip,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 560.dp)
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            ReceiverModeTipBanner(onDismiss = onDismissReceiverTip)
        }
    }

    // Step 1: Multi-Number Picker Bottom Sheet (matching HTML .bottom-sheet)
    if (showNumberPickerSheet && allNumbers.size > 1) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showNumberPickerSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceWhite,
            dragHandle = null,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(top = 10.dp, bottom = 6.dp)
            ) {
                allNumbers.forEachIndexed { idx, entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .clickable {
                                showNumberPickerSheet = false
                                triggerCallForNumber(entry.number)
                            }
                            .padding(horizontal = 16.dp, vertical = 16.dp)
                            .testTag("choose_number_option_$idx"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = entry.number,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Normal,
                            color = Color(0xFF161616)
                        )
                        if (entry.label.isNotBlank()) {
                            Text(
                                text = entry.label,
                                fontSize = 12.sp,
                                color = Color(0xFF777777)
                            )
                        }
                    }
                    HorizontalDivider(color = Color(0xFFEEEEEE))
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { showNumberPickerSheet = false }
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .testTag("choose_number_cancel"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF161616)
                    )
                }
            }
        }
    }

    // Step 2: Uppercase SIM / SIP Line Picker Bottom Sheet (matching HTML openSimPicker)
    pendingLinePickerNumber?.let { targetNumber ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { pendingLinePickerNumber = null },
            sheetState = sheetState,
            containerColor = SurfaceWhite,
            dragHandle = null,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(top = 10.dp, bottom = 6.dp)
            ) {
                // SIM options
                availableSims.forEachIndexed { idx, sim ->
                    val labelName = sim.carrierName.ifBlank { sim.displayName }.uppercase(Locale.getDefault())
                    val highlight = idx == 1 || (availableSims.size == 1 && configuredAccounts.isNotEmpty() && idx == 0)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .clickable {
                                pendingLinePickerNumber = null
                                onCallWithSim(targetNumber, sim)
                            }
                            .padding(horizontal = 16.dp, vertical = 18.dp)
                            .testTag("contact_line_picker_sim_${sim.slotIndex}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CALL WITH \"$labelName\"",
                            fontSize = 15.sp,
                            letterSpacing = 0.4.sp,
                            fontWeight = FontWeight.Normal,
                            color = if (highlight) ContactHighlightGreen else Color(0xFF161616),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(color = Color(0xFFEEEEEE))
                }

                // SIP options
                configuredAccounts.forEachIndexed { idx, account ->
                    val labelName = account.displayName.uppercase(Locale.getDefault())
                    val highlight = availableSims.isEmpty() && idx == 1 ||
                        (availableSims.isNotEmpty() && idx == 0)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .clickable {
                                pendingLinePickerNumber = null
                                onCallWithSip(targetNumber, contact.name, idx)
                            }
                            .padding(horizontal = 16.dp, vertical = 18.dp)
                            .testTag("contact_line_picker_sip_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CALL WITH \"$labelName\"",
                            fontSize = 15.sp,
                            letterSpacing = 0.4.sp,
                            fontWeight = FontWeight.Normal,
                            color = if (highlight) ContactHighlightGreen else Color(0xFF161616),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(color = Color(0xFFEEEEEE))
                }

                // CANCEL row
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .clickable { pendingLinePickerNumber = null }
                        .padding(horizontal = 16.dp, vertical = 18.dp)
                        .testTag("contact_line_picker_cancel"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "CANCEL",
                        fontSize = 15.sp,
                        letterSpacing = 0.4.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF161616)
                    )
                }
            }
        }
    }
}

private fun pairRecordingsWithLogs(
    logs: List<CallLogEntity>,
    recordings: List<CallRecordingEntity>
): Pair<Map<Long, CallRecordingEntity>, List<CallRecordingEntity>> {
    val usedRecIds = HashSet<Long>()
    val paired = HashMap<Long, CallRecordingEntity>()
    logs.forEach { log ->
        val match = recordings.firstOrNull { rec ->
            !usedRecIds.contains(rec.id) &&
                DialerRepository.numbersMatch(rec.callerNumber, log.number) &&
                abs(rec.createdAtMillis - log.timestampMillis) <= 180_000L
        }
        if (match != null) {
            paired[log.id] = match
            usedRecIds.add(match.id)
        }
    }
    val remaining = recordings.filterNot { usedRecIds.contains(it.id) }
    return paired to remaining
}

@Composable
private fun ContactCallLogRow(
    log: CallLogEntity,
    recording: CallRecordingEntity?,
    playbackState: RecordingPlaybackState,
    dateFormatter: SimpleDateFormat,
    horizontalGutter: androidx.compose.ui.unit.Dp,
    onTogglePlayRecording: (CallRecordingEntity) -> Unit,
    onSeekRecording: (Int) -> Unit
) {
    val isMissed = log.callDirection == CallDirection.MISSED
    val isDeclined = log.statusLabel.contains("declined", ignoreCase = true) ||
        log.statusLabel.contains("rejected", ignoreCase = true)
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
            .padding(horizontal = horizontalGutter, vertical = 10.dp)
    ) {
        // Top Row: DateTime + Inline 24dp Circular Play/Pause Toggle + Status Text
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = dateFormatter.format(Date(log.timestampMillis)),
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color(0xFF161616),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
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
                                .size(24.dp)
                                .border(1.5.dp, Color(0xFF222222), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isThisRecPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isThisRecPlaying) "Pause recording" else "Play call recording",
                                tint = Color(0xFF222222),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = log.statusLabel,
                fontSize = 13.5.sp,
                color = if (isMissed) ContactMissedRed else Color(0xFF777777),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Meta Row: Direction / Declined Circle-Slash + Outlined Mini SIM/SIP Box + Voicemail/Tape Box + Number
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (isDeclined) {
                DeclinedCircleSlashIcon()
            } else {
                Icon(
                    imageVector = dirIcon,
                    contentDescription = log.callDirection.name,
                    tint = if (isMissed) ContactMissedRed else Color(0xFF888888),
                    modifier = Modifier.size(14.dp)
                )
            }

            Box(
                modifier = Modifier
                    .width(13.dp)
                    .height(16.dp)
                    .border(1.2.dp, Color(0xFF888888), RoundedCornerShape(2.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${log.accountSlot}",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF666666),
                    lineHeight = 10.sp
                )
            }

            if (recording != null) {
                Box(
                    modifier = Modifier
                        .width(16.dp)
                        .height(12.dp)
                        .border(1.2.dp, Color(0xFF888888), RoundedCornerShape(2.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "∞",
                        fontSize = 9.sp,
                        color = Color(0xFF777777),
                        lineHeight = 9.sp
                    )
                }
            }

            Text(
                text = log.number,
                fontSize = 13.5.sp,
                color = Color(0xFF888888),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Inline Expandable Audio Player Bar (exact HTML slim dark-thumb scrubber)
        AnimatedVisibility(
            visible = isThisRecActive && recording != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            if (recording != null) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    if (playbackState.isEarpieceMode) {
                        Surface(
                            shape = CircleShape,
                            color = BrandMintSoft,
                            modifier = Modifier.padding(bottom = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Hearing,
                                    contentDescription = null,
                                    tint = BrandMintOnSoft,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.receiver_mode_active_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BrandMintOnSoft,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    SlimDarkThumbRecordingScrubber(
                        recordingId = recording.id,
                        positionMs = playbackState.positionMs,
                        durationMs = playbackState.durationMs
                            .coerceAtLeast(recording.durationSeconds * 1000)
                            .coerceAtLeast(1),
                        onSeek = onSeekRecording
                    )
                }
            }
        }
    }
}

@Composable
private fun DeclinedCircleSlashIcon() {
    Canvas(modifier = Modifier.size(12.dp)) {
        val strokeWidth = 1.2.dp.toPx()
        val color = Color(0xFF888888)
        drawCircle(
            color = color,
            radius = (size.minDimension - strokeWidth) / 2f,
            style = Stroke(width = strokeWidth)
        )
        val inset = size.minDimension * 0.18f
        drawLine(
            color = color,
            start = Offset(inset, inset),
            end = Offset(size.width - inset, size.height - inset),
            strokeWidth = strokeWidth
        )
    }
}

@Composable
private fun StandaloneContactRecordingRow(
    recording: CallRecordingEntity,
    playbackState: RecordingPlaybackState,
    dateFormatter: SimpleDateFormat,
    horizontalGutter: androidx.compose.ui.unit.Dp,
    onTogglePlay: (CallRecordingEntity) -> Unit,
    onSeek: (Int) -> Unit
) {
    val isActive = playbackState.activeRecordingId == recording.id
    val isPlaying = isActive && playbackState.isPlaying

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalGutter, vertical = 8.dp)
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
                    color = Color(0xFF161616),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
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
                            .size(24.dp)
                            .border(1.5.dp, Color(0xFF222222), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause recording" else "Play recording",
                            tint = Color(0xFF222222),
                            modifier = Modifier.size(15.dp)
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
            Column(modifier = Modifier.padding(top = 8.dp)) {
                if (playbackState.isEarpieceMode) {
                    Surface(
                        shape = CircleShape,
                        color = BrandMintSoft,
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Hearing,
                                contentDescription = null,
                                tint = BrandMintOnSoft,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.receiver_mode_active_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandMintOnSoft,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                SlimDarkThumbRecordingScrubber(
                    recordingId = recording.id,
                    positionMs = playbackState.positionMs,
                    durationMs = playbackState.durationMs
                        .coerceAtLeast(recording.durationSeconds * 1000)
                        .coerceAtLeast(1),
                    onSeek = onSeek
                )
            }
        }
    }
}

/**
 * Custom slim dark-thumb recording scrubber matching the Contact Details HTML reference:
 * 3dp #DCDCDC track, #3A3A3A progress fill, 14dp white circle thumb with 2.5dp #444444 border,
 * tap-to-seek and drag-to-seek, and MM:SS timestamps underneath.
 */
@Composable
fun SlimDarkThumbRecordingScrubber(
    recordingId: Long,
    positionMs: Int,
    durationMs: Int,
    onSeek: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1)
    val safePos = positionMs.coerceIn(0, safeDuration)
    var isDragging by remember(recordingId) { mutableStateOf(false) }
    var dragFraction by remember(recordingId) { mutableFloatStateOf(0f) }

    val displayFraction = if (isDragging) {
        dragFraction.coerceIn(0f, 1f)
    } else {
        (safePos.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    }
    val displayPosMs = (displayFraction * safeDuration).roundToInt()

    val density = LocalDensity.current
    val thumbSize = 14.dp
    val thumbRadiusPx = with(density) { (thumbSize / 2).toPx() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("contact_recording_slider_$recordingId")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .pointerInput(recordingId, safeDuration) {
                    detectTapGestures { tapOffset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val ratio = (tapOffset.x / width).coerceIn(0f, 1f)
                        onSeek((ratio * safeDuration).roundToInt())
                    }
                }
                .pointerInput(recordingId, safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            isDragging = true
                            dragFraction = (startOffset.x / width).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            dragFraction = (change.position.x / width).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val targetMs = (dragFraction * safeDuration).roundToInt()
                            isDragging = false
                            onSeek(targetMs)
                        },
                        onDragCancel = {
                            isDragging = false
                        }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            val trackWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val thumbCenterPx = (displayFraction * trackWidthPx).coerceIn(thumbRadiusPx, (trackWidthPx - thumbRadiusPx).coerceAtLeast(thumbRadiusPx))

            // Track background (#DCDCDC) + active fill (#3A3A3A)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFFDCDCDC))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(displayFraction)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF3A3A3A))
                )
            }

            // 14dp white circular thumb with 2.5dp #444444 border
            Box(
                modifier = Modifier
                    .offset { IntOffset((thumbCenterPx - thumbRadiusPx).roundToInt(), 0) }
                    .size(thumbSize)
                    .shadow(2.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(2.5.dp, Color(0xFF444444), CircleShape)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatInlineSeconds(displayPosMs / 1000),
                fontSize = 13.sp,
                color = Color(0xFF888888)
            )
            Text(
                text = formatInlineSeconds(safeDuration / 1000),
                fontSize = 13.sp,
                color = Color(0xFF888888)
            )
        }
    }
}

/**
 * Floating dark receiver-mode tip banner matching the Contact Details HTML `.receiver-popup`:
 * #2B2B2B rounded 22.dp card with white message and mint #26C26E "OK" dismiss button.
 */
@Composable
fun ReceiverModeTipBanner(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(12.dp, RoundedCornerShape(22.dp))
            .testTag("receiver_mode_tip_banner"),
        shape = RoundedCornerShape(22.dp),
        color = ReceiverBannerDarkBg
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.receiver_mode_tip),
                fontSize = 15.5.sp,
                lineHeight = 21.sp,
                color = Color(0xFFF5F5F5),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("receiver_mode_tip_ok_button")
            ) {
                Text(
                    text = stringResource(R.string.action_ok),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = ContactHighlightGreen
                )
            }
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
    circleSize: androidx.compose.ui.unit.Dp,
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
                .size(circleSize)
                .clip(CircleShape)
                .background(if (enabled) ContactActionBg else SurfaceMuted),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) ContactIconTint else InkTertiary,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            fontSize = 13.5.sp,
            color = if (enabled) Color(0xFF3A3A3A) else InkTertiary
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
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("add_contact_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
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
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("edit_contact_save_button")
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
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
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("delete_contact_confirm_button")
            ) {
                Text(stringResource(R.string.action_delete))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("delete_contact_cancel_button")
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
