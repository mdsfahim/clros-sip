package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BangladeshNumberUtils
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
import com.example.ui.theme.AppMotion
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.avatarColorForName
import com.example.ui.theme.pressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class ContactNumberPickerMode {
    CALL,
    MESSAGE
}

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
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    val dateFormatter = remember { SimpleDateFormat("MM/dd/yy h:mm a", Locale.getDefault()) }

    var moreMenuExpanded by remember { mutableStateOf(false) }
    var showAllLogs by remember { mutableStateOf(false) }

    val carrierBadge = remember(number) { BangladeshNumberUtils.detectOperatorBadge(number) }

    val (recordingByLogId, unmatchedRecordings) = remember(logsForNumber, recordingsForNumber) {
        pairRecordingsWithLogs(logsForNumber, recordingsForNumber)
    }

    val displayedLogs = remember(logsForNumber, showAllLogs) {
        if (showAllLogs) logsForNumber else logsForNumber.take(4)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Fixed Top Navigation Bar: Back | Add Contact (+) & More Menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.background)
                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s75),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .pressScale()
                        .testTag("call_detail_back_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.ArrowLeft,
                        contentDescription = "Back",
                        tint = c.inkPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onSaveContact(number) },
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale()
                            .testTag("call_detail_save_contact")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Plus,
                            contentDescription = "Save to contacts",
                            tint = c.inkPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { moreMenuExpanded = true },
                            modifier = Modifier
                                .size(48.dp)
                                .pressScale()
                                .testTag("call_detail_more_button")
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.DotsThreeVertical,
                                contentDescription = "More options",
                                tint = c.inkPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = moreMenuExpanded,
                            onDismissRequest = { moreMenuExpanded = false },
                            containerColor = c.surface,
                            shape = RoundedCornerShape(AppRadius.xl),
                            border = BorderStroke(1.dp, c.outline)
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Copy number",
                                        style = t.body5,
                                        color = c.inkPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = PhosphorIcons.Copy,
                                        contentDescription = null,
                                        tint = c.inkPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    moreMenuExpanded = false
                                    copyTextToClipboard(context, number)
                                    onNotify("Number copied to clipboard")
                                },
                                modifier = Modifier.testTag("call_detail_menu_copy")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.add_contact),
                                        style = t.body5,
                                        color = c.inkPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = PhosphorIcons.UserPlus,
                                        contentDescription = null,
                                        tint = c.inkPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    moreMenuExpanded = false
                                    onSaveContact(number)
                                },
                                modifier = Modifier.testTag("call_detail_menu_add_contact")
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = AppSpacing.s900)
            ) {
                item(key = "call_detail_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(metrics.detailAvatarSize)
                                .clip(CircleShape)
                                .background(
                                    if (displayName.isNullOrBlank()) c.surfaceRaised
                                    else avatarColorForName(displayName)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (displayName.isNullOrBlank()) {
                                Icon(
                                    imageVector = PhosphorIcons.User,
                                    contentDescription = null,
                                    tint = c.inkSecondary,
                                    modifier = Modifier.size(metrics.detailAvatarSize * 0.56f)
                                )
                            } else {
                                Text(
                                    text = displayName.first().uppercase(),
                                    style = t.heading3,
                                    color = c.onAccent
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.s200))

                        Text(
                            text = displayName?.takeIf { it.isNotBlank() } ?: number,
                            style = if (displayName.isNullOrBlank()) t.monoHeading else t.heading5,
                            color = c.inkPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!displayName.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(AppSpacing.s50))
                            Text(
                                text = number,
                                style = t.monoBodySm,
                                color = c.inkSecondary
                            )
                        }
                        if (carrierBadge != null) {
                            Spacer(modifier = Modifier.height(AppSpacing.s75))
                            Surface(
                                shape = RoundedCornerShape(AppRadius.sm),
                                color = c.surfaceMuted,
                                border = BorderStroke(1.dp, c.outline),
                                modifier = Modifier.testTag("call_detail_carrier_badge")
                            ) {
                                Text(
                                    text = carrierBadge,
                                    style = t.caption3,
                                    color = c.inkSecondary,
                                    modifier = Modifier.padding(
                                        horizontal = AppSpacing.s100,
                                        vertical = AppSpacing.s25
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.s300))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s500),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DetailActionCircle(
                                icon = PhosphorIcons.Phone,
                                label = stringResource(R.string.action_call),
                                enabled = true,
                                circleSize = metrics.quickActionCircleSize,
                                onClick = { onCall(number, displayName) },
                                testTag = "detail_action_call"
                            )
                            DetailActionCircle(
                                icon = PhosphorIcons.ChatCircleText,
                                label = stringResource(R.string.action_message),
                                enabled = true,
                                circleSize = metrics.quickActionCircleSize,
                                onClick = { launchNativeSms(context, number, onNotify) },
                                testTag = "detail_action_message"
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.s200))
                    HorizontalDivider(
                        color = c.outline,
                        modifier = Modifier.padding(horizontal = AppSpacing.s200)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s200),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Call logs",
                            style = t.caption1,
                            color = c.inkSecondary
                        )
                        if (logsForNumber.size > 4) {
                            Text(
                                text = if (showAllLogs) "Show less" else "View all",
                                style = t.buttonSm,
                                color = c.mintOnSoft,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(AppRadius.md))
                                    .pressScale()
                                    .clickable { showAllLogs = !showAllLogs }
                                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                    .testTag("call_detail_logs_view_all")
                            )
                        }
                    }
                }

                if (displayedLogs.isEmpty() && unmatchedRecordings.isEmpty()) {
                    item(key = "call_detail_logs_empty") {
                        Text(
                            text = "No call history for this number yet.",
                            style = t.body6,
                            color = c.inkTertiary,
                            modifier = Modifier.padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75)
                        )
                    }
                } else {
                    items(displayedLogs, key = { "cdlog_${it.id}" }) { log ->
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
                }

                if (unmatchedRecordings.isNotEmpty()) {
                    item(key = "call_detail_extra_recs_header") {
                        Row(
                            modifier = Modifier.padding(
                                start = metrics.horizontalGutter,
                                end = metrics.horizontalGutter,
                                top = AppSpacing.s200,
                                bottom = AppSpacing.s75
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                        ) {
                            Text(
                                text = "Saved call recordings",
                                style = t.caption1,
                                color = c.inkSecondary
                            )
                            Text(
                                text = "(${unmatchedRecordings.size})",
                                style = t.monoCaption,
                                color = c.inkTertiary
                            )
                        }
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

        AnimatedVisibility(
            visible = playbackState.showReceiverModeTip,
            enter = AppMotion.bannerEnter(reducedMotion),
            exit = AppMotion.bannerExit(reducedMotion),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 560.dp)
                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200)
        ) {
            ReceiverModeTipBanner(onDismiss = onDismissReceiverTip)
        }
    }
}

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
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    val avatarColor = remember(contact.name) { avatarColorForName(contact.name) }
    val dateFormatter = remember { SimpleDateFormat("MM/dd/yy h:mm a", Locale.getDefault()) }

    var moreMenuExpanded by remember { mutableStateOf(false) }
    var numberPickerMode by remember { mutableStateOf<ContactNumberPickerMode?>(null) }
    var pendingLinePickerNumber by remember { mutableStateOf<String?>(null) }
    var showAllLogs by remember { mutableStateOf(false) }

    val contactPhotoBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = contact.photoUri
    ) {
        val uriString = contact.photoUri
        if (uriString.isNullOrBlank()) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(uriString))?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            }.getOrNull()
        }
    }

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
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Sticky top bar: Back | Favorite Star & More Menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.background)
                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s75),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .pressScale()
                        .testTag("contact_detail_back_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.ArrowLeft,
                        contentDescription = "Back",
                        tint = c.inkPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onToggleFavorite(contact) },
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale()
                            .testTag("contact_detail_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (contact.isFavorite) PhosphorIcons.StarFill else PhosphorIcons.Star,
                            contentDescription = "Toggle favorite",
                            tint = if (contact.isFavorite) c.favoriteGold else c.inkPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { moreMenuExpanded = true },
                            modifier = Modifier
                                .size(48.dp)
                                .pressScale()
                                .testTag("contact_detail_more_button")
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.DotsThreeVertical,
                                contentDescription = "More options",
                                tint = c.inkPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = moreMenuExpanded,
                            onDismissRequest = { moreMenuExpanded = false },
                            containerColor = c.surface,
                            shape = RoundedCornerShape(AppRadius.xl),
                            border = BorderStroke(1.dp, c.outline)
                        ) {
                            if (!contact.isDeviceContact) {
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
                                        moreMenuExpanded = false
                                        onEditLocal(contact)
                                    },
                                    modifier = Modifier.testTag("contact_detail_menu_edit")
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Copy primary number",
                                        style = t.body5,
                                        color = c.inkPrimary
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = PhosphorIcons.Copy,
                                        contentDescription = null,
                                        tint = c.inkPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    moreMenuExpanded = false
                                    copyTextToClipboard(context, contact.phoneNumber)
                                    onNotify("Number copied to clipboard")
                                }
                            )
                            if (!contact.isDeviceContact) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Delete contact",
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

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = AppSpacing.s900)
            ) {
                // Contact header: Avatar + Name + 2-column Call & Message quick actions
                item(key = "contact_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s100),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val avatarSize = metrics.detailAvatarSize.coerceAtLeast(80.dp)
                        Box(
                            modifier = Modifier
                                .size(avatarSize)
                                .clip(CircleShape)
                                .background(avatarColor)
                                .border(1.dp, c.outline.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            val photo = contactPhotoBitmap
                            if (photo != null) {
                                Image(
                                    bitmap = photo,
                                    contentDescription = contact.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = contact.name.trim().firstOrNull()?.uppercase() ?: "?",
                                    style = t.heading3,
                                    color = c.onAccent
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.s200))

                        Text(
                            text = contact.name,
                            style = t.heading5,
                            color = c.inkPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(AppSpacing.s300))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s500),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DetailActionCircle(
                                icon = PhosphorIcons.Phone,
                                label = stringResource(R.string.action_call),
                                enabled = true,
                                circleSize = metrics.quickActionCircleSize,
                                onClick = {
                                    if (allNumbers.size > 1) {
                                        numberPickerMode = ContactNumberPickerMode.CALL
                                    } else {
                                        triggerCallForNumber(allNumbers.first().number)
                                    }
                                },
                                testTag = "contact_action_call"
                            )
                            DetailActionCircle(
                                icon = PhosphorIcons.ChatCircleText,
                                label = stringResource(R.string.action_message),
                                enabled = true,
                                circleSize = metrics.quickActionCircleSize,
                                onClick = {
                                    if (allNumbers.size > 1) {
                                        numberPickerMode = ContactNumberPickerMode.MESSAGE
                                    } else {
                                        launchNativeSms(context, allNumbers.first().number, onNotify)
                                    }
                                },
                                testTag = "contact_action_message"
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.s100))
                    HorizontalDivider(
                        color = c.outline,
                        modifier = Modifier.padding(horizontal = AppSpacing.s200)
                    )
                }

                // Saved phone numbers list: leading Phone icon on row 0, aligned indent on subsequent rows
                itemsIndexed(allNumbers, key = { index, item -> "num_${index}_${item.number}_${item.label}" }) { index, entry ->
                    val isRecent = mostRecentCalledNumber != null &&
                        DialerRepository.numbersMatch(entry.number, mostRecentCalledNumber)
                    val formattedSubtitle = remember(entry.label, entry.number) {
                        BangladeshNumberUtils.formatNumberSubtitle(entry.label, entry.number)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s100),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(AppRadius.lg))
                                .pressScale()
                                .clickable { triggerCallForNumber(entry.number) }
                                .padding(vertical = AppSpacing.s75)
                                .testTag("contact_number_call_${entry.number}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (index == 0) {
                                Box(
                                    modifier = Modifier.size(22.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.Phone,
                                        contentDescription = "Call ${entry.number}",
                                        tint = c.inkPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s200))
                            } else {
                                // Aligns directly beneath row 0's text column (22dp icon + 16dp gap)
                                Spacer(modifier = Modifier.width(38.dp))
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s25)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                ) {
                                    Text(
                                        text = entry.number,
                                        style = t.monoBody,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isRecent) {
                                        Surface(
                                            shape = RoundedCornerShape(AppRadius.sm),
                                            color = c.surfaceMuted,
                                            border = BorderStroke(1.dp, c.outline)
                                        ) {
                                            Text(
                                                text = "Recent",
                                                style = t.caption4,
                                                color = c.inkSecondary,
                                                modifier = Modifier.padding(
                                                    horizontal = AppSpacing.s75,
                                                    vertical = AppSpacing.s25
                                                )
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = formattedSubtitle,
                                    style = t.caption2,
                                    color = c.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(AppSpacing.s100))

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .pressScale()
                                .clickable { launchNativeSms(context, entry.number, onNotify) }
                                .testTag("contact_number_msg_${entry.number}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(c.surfaceMuted)
                                    .border(1.dp, c.outline, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.ChatCircleText,
                                    contentDescription = "Message ${entry.number}",
                                    tint = c.inkPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Account storage source indicator row (Google / SIM / Device / CLros Sip)
                item(key = "contact_source_row") {
                    val sourceLabel = contact.accountSourceLabel.ifBlank {
                        if (contact.isDeviceContact) "Device" else "CLros Sip"
                    }
                    val sourceGlyph = when {
                        sourceLabel.equals("Google", ignoreCase = true) -> "G"
                        sourceLabel.equals("SIM", ignoreCase = true) -> "S"
                        sourceLabel.equals("Device", ignoreCase = true) -> "D"
                        else -> "C"
                    }
                    val isGoogleOrSim = sourceLabel.equals("Google", ignoreCase = true) ||
                        sourceLabel.equals("SIM", ignoreCase = true)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s100),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (isGoogleOrSim) c.mintSoft else c.surfaceMuted)
                                .border(1.dp, c.outline, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = sourceGlyph,
                                style = t.monoCaption,
                                color = if (isGoogleOrSim) c.mintOnSoft else c.inkSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.s200))
                        Text(
                            text = sourceLabel,
                            style = t.body5,
                            color = c.inkPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.s100))
                    HorizontalDivider(
                        color = c.outline,
                        modifier = Modifier.padding(horizontal = AppSpacing.s200)
                    )
                }

                // Call logs & inline recording player section
                item(key = "call_logs_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s200),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Call logs",
                            style = t.caption1,
                            color = c.inkSecondary
                        )
                        if (callLogsForContact.size > 4) {
                            Text(
                                text = if (showAllLogs) "Show less" else "View all",
                                style = t.buttonSm,
                                color = c.mintOnSoft,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(AppRadius.md))
                                    .pressScale()
                                    .clickable { showAllLogs = !showAllLogs }
                                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s50)
                                    .testTag("contact_logs_view_all")
                            )
                        }
                    }
                }

                if (displayedLogs.isEmpty() && unmatchedRecordings.isEmpty()) {
                    item(key = "contact_logs_empty") {
                        Text(
                            text = "No call history with ${contact.name} yet.",
                            style = t.body6,
                            color = c.inkTertiary,
                            modifier = Modifier.padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75)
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
                            Row(
                                modifier = Modifier.padding(
                                    start = metrics.horizontalGutter,
                                    end = metrics.horizontalGutter,
                                    top = AppSpacing.s200,
                                    bottom = AppSpacing.s75
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                            ) {
                                Text(
                                    text = "Saved call recordings",
                                    style = t.caption1,
                                    color = c.inkSecondary
                                )
                                Text(
                                    text = "(${unmatchedRecordings.size})",
                                    style = t.monoCaption,
                                    color = c.inkTertiary
                                )
                            }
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

        // Floating dark receiver mode tip banner
        AnimatedVisibility(
            visible = playbackState.showReceiverModeTip,
            enter = AppMotion.bannerEnter(reducedMotion),
            exit = AppMotion.bannerExit(reducedMotion),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 560.dp)
                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200)
        ) {
            ReceiverModeTipBanner(onDismiss = onDismissReceiverTip)
        }
    }

    // Step 1: Multi-number picker bottom sheet (supports both Call and Message)
    val activePickerMode = numberPickerMode
    if (activePickerMode != null && allNumbers.size > 1) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { numberPickerMode = null },
            sheetState = sheetState,
            containerColor = c.surface,
            dragHandle = null,
            shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(top = AppSpacing.s100, bottom = AppSpacing.s75)
            ) {
                allNumbers.forEachIndexed { idx, entry ->
                    val entrySubtitle = BangladeshNumberUtils.formatNumberSubtitle(entry.label, entry.number)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable {
                                numberPickerMode = null
                                when (activePickerMode) {
                                    ContactNumberPickerMode.CALL -> triggerCallForNumber(entry.number)
                                    ContactNumberPickerMode.MESSAGE -> launchNativeSms(context, entry.number, onNotify)
                                }
                            }
                            .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200)
                            .testTag("choose_number_option_$idx"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = entry.number,
                            style = t.monoBody,
                            color = c.inkPrimary
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.s25))
                        Text(
                            text = entrySubtitle,
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                    }
                    HorizontalDivider(color = c.outline)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { numberPickerMode = null }
                        .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200)
                        .testTag("choose_number_cancel"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = t.buttonMd,
                        color = c.inkSecondary
                    )
                }
            }
        }
    }

    // Step 2: Uppercase SIM / SIP line picker bottom sheet
    pendingLinePickerNumber?.let { targetNumber ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { pendingLinePickerNumber = null },
            sheetState = sheetState,
            containerColor = c.surface,
            dragHandle = null,
            shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(top = AppSpacing.s100, bottom = AppSpacing.s75)
            ) {
                availableSims.forEachIndexed { idx, sim ->
                    val labelName = sim.carrierName.ifBlank { sim.displayName }.uppercase(Locale.getDefault())
                    val highlight = idx == 1 || (availableSims.size == 1 && configuredAccounts.isNotEmpty() && idx == 0)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable {
                                pendingLinePickerNumber = null
                                onCallWithSim(targetNumber, sim)
                            }
                            .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200)
                            .testTag("contact_line_picker_sim_${sim.slotIndex}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CALL WITH \"$labelName\"",
                            style = t.buttonSm,
                            color = if (highlight) c.mint else c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(color = c.outline)
                }

                configuredAccounts.forEachIndexed { idx, account ->
                    val labelName = account.displayName.uppercase(Locale.getDefault())
                    val highlight = (availableSims.isEmpty() && idx == 1) ||
                        (availableSims.isNotEmpty() && idx == 0)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable {
                                pendingLinePickerNumber = null
                                onCallWithSip(targetNumber, contact.name, idx)
                            }
                            .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200)
                            .testTag("contact_line_picker_sip_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CALL WITH \"$labelName\"",
                            style = t.buttonSm,
                            color = if (highlight) c.mint else c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(color = c.outline)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { pendingLinePickerNumber = null }
                        .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200)
                        .testTag("contact_line_picker_cancel"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "CANCEL",
                        style = t.buttonSm,
                        color = c.inkSecondary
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
    horizontalGutter: Dp,
    onTogglePlayRecording: (CallRecordingEntity) -> Unit,
    onSeekRecording: (Int) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val isMissed = log.callDirection == CallDirection.MISSED
    val statusDisplay = remember(log) { BangladeshNumberUtils.displayStatusLabel(log) }
    val isDeclined = log.statusLabel.contains("declined", ignoreCase = true) ||
        log.statusLabel.contains("rejected", ignoreCase = true)
    val isSimLog = log.id < 0L
    val dirIcon = when (log.callDirection) {
        CallDirection.OUTGOING -> PhosphorIcons.PhoneOutgoing
        CallDirection.INCOMING -> PhosphorIcons.PhoneIncoming
        CallDirection.MISSED -> PhosphorIcons.PhoneMissed
    }
    val isThisRecActive = recording != null && playbackState.activeRecordingId == recording.id
    val isThisRecPlaying = isThisRecActive && playbackState.isPlaying

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalGutter, vertical = AppSpacing.s100)
    ) {
        // Top row: timestamp (red for missed) + inline 24dp play/pause toggle inside 48dp target + status
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = dateFormatter.format(Date(log.timestampMillis)),
                    style = t.monoBodySm,
                    color = if (isMissed) c.destructive else c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (recording != null) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .pressScale()
                            .clickable { onTogglePlayRecording(recording) }
                            .testTag("contact_log_play_${recording.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .border(
                                    width = 1.5.dp,
                                    color = if (isThisRecPlaying) c.mint else c.inkPrimary,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isThisRecPlaying) PhosphorIcons.Pause else PhosphorIcons.Play,
                                contentDescription = if (isThisRecPlaying) "Pause recording" else "Play call recording",
                                tint = if (isThisRecPlaying) c.mint else c.inkPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(AppSpacing.s75))

            Text(
                text = statusDisplay,
                style = t.caption2,
                color = if (isMissed) c.destructive else c.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(AppSpacing.s25))

        // Meta row: direction / declined circle slash + mini SIM/SIP slot box + tape icon + number
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            if (isDeclined) {
                DeclinedCircleSlashIcon(tint = if (isMissed) c.destructive else c.inkTertiary)
            } else {
                Icon(
                    imageVector = dirIcon,
                    contentDescription = log.callDirection.name,
                    tint = if (isMissed) c.destructive else c.inkTertiary,
                    modifier = Modifier.size(14.dp)
                )
            }

            Box(
                modifier = Modifier
                    .width(if (isSimLog) 16.dp else 22.dp)
                    .height(17.dp)
                    .border(
                        width = 1.dp,
                        color = if (isSimLog) c.outline else c.mint.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(AppRadius.sm)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isSimLog) "${log.accountSlot}" else "S${log.accountSlot}",
                    style = t.monoCaption,
                    color = if (isSimLog) c.inkSecondary else c.mintOnSoft
                )
            }

            if (recording != null) {
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(14.dp)
                        .border(1.dp, c.outline, RoundedCornerShape(AppRadius.sm)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "∞",
                        style = t.monoCaption,
                        color = c.inkSecondary
                    )
                }
            }

            Text(
                text = log.number,
                style = t.monoCaption,
                color = c.inkTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Inline expandable audio player bar
        AnimatedVisibility(
            visible = isThisRecActive && recording != null,
            enter = expandVertically(animationSpec = AppMotion.stateSpec()) + fadeIn(animationSpec = AppMotion.stateSpec()),
            exit = shrinkVertically(animationSpec = AppMotion.stateSpec()) + fadeOut(animationSpec = AppMotion.stateSpec())
        ) {
            if (recording != null) {
                Column(modifier = Modifier.padding(top = AppSpacing.s100)) {
                    if (playbackState.isEarpieceMode) {
                        Surface(
                            shape = CircleShape,
                            color = c.mintSoft,
                            border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f)),
                            modifier = Modifier.padding(bottom = AppSpacing.s75)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Ear,
                                    contentDescription = null,
                                    tint = c.mintOnSoft,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.receiver_mode_active_badge),
                                    style = t.caption3,
                                    color = c.mintOnSoft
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
private fun DeclinedCircleSlashIcon(tint: androidx.compose.ui.graphics.Color) {
    Canvas(modifier = Modifier.size(12.dp)) {
        val strokeWidth = 1.25.dp.toPx()
        drawCircle(
            color = tint,
            radius = (size.minDimension - strokeWidth) / 2f,
            style = Stroke(width = strokeWidth)
        )
        val inset = size.minDimension * 0.18f
        drawLine(
            color = tint,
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
    horizontalGutter: Dp,
    onTogglePlay: (CallRecordingEntity) -> Unit,
    onSeek: (Int) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val isActive = playbackState.activeRecordingId == recording.id
    val isPlaying = isActive && playbackState.isPlaying

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalGutter, vertical = AppSpacing.s75)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = dateFormatter.format(Date(recording.createdAtMillis)),
                    style = t.monoBodySm,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .pressScale()
                        .clickable { onTogglePlay(recording) }
                        .testTag("contact_standalone_play_${recording.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .border(
                                width = 1.5.dp,
                                color = if (isPlaying) c.mint else c.inkPrimary,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) PhosphorIcons.Pause else PhosphorIcons.Play,
                            contentDescription = if (isPlaying) "Pause recording" else "Play recording",
                            tint = if (isPlaying) c.mint else c.inkPrimary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
            Text(
                text = formatInlineSeconds(recording.durationSeconds),
                style = t.monoCaption,
                color = c.inkSecondary
            )
        }

        AnimatedVisibility(
            visible = isActive,
            enter = expandVertically(animationSpec = AppMotion.stateSpec()) + fadeIn(animationSpec = AppMotion.stateSpec()),
            exit = shrinkVertically(animationSpec = AppMotion.stateSpec()) + fadeOut(animationSpec = AppMotion.stateSpec())
        ) {
            Column(modifier = Modifier.padding(top = AppSpacing.s75)) {
                if (playbackState.isEarpieceMode) {
                    Surface(
                        shape = CircleShape,
                        color = c.mintSoft,
                        border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f)),
                        modifier = Modifier.padding(bottom = AppSpacing.s75)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Ear,
                                contentDescription = null,
                                tint = c.mintOnSoft,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.receiver_mode_active_badge),
                                style = t.caption3,
                                color = c.mintOnSoft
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

@Composable
fun SlimDarkThumbRecordingScrubber(
    recordingId: Long,
    positionMs: Int,
    durationMs: Int,
    onSeek: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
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
            val thumbCenterPx = (displayFraction * trackWidthPx).coerceIn(
                thumbRadiusPx,
                (trackWidthPx - thumbRadiusPx).coerceAtLeast(thumbRadiusPx)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(AppRadius.sm))
                    .background(c.scrubberTrack)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(displayFraction)
                        .height(3.dp)
                        .clip(RoundedCornerShape(AppRadius.sm))
                        .background(c.scrubberFill)
                )
            }

            Box(
                modifier = Modifier
                    .offset { IntOffset((thumbCenterPx - thumbRadiusPx).roundToInt(), 0) }
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(c.scrubberThumbFill)
                    .border(2.5.dp, c.scrubberThumbBorder, CircleShape)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatInlineSeconds(displayPosMs / 1000),
                style = t.monoCaption,
                color = c.inkTertiary
            )
            Text(
                text = formatInlineSeconds(safeDuration / 1000),
                style = t.monoCaption,
                color = c.inkTertiary
            )
        }
    }
}

@Composable
fun ReceiverModeTipBanner(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("receiver_mode_tip_banner"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.bannerBg,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s300, vertical = AppSpacing.s200),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.receiver_mode_tip),
                style = t.body5,
                color = c.bannerText,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(AppSpacing.s100))
            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale()
                    .testTag("receiver_mode_tip_ok_button")
            ) {
                Text(
                    text = stringResource(R.string.action_ok),
                    style = t.buttonMd,
                    color = c.mint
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
    circleSize: Dp,
    onClick: () -> Unit,
    testTag: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(AppRadius.xl))
            .pressScale(enabled = enabled)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(AppSpacing.s50)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(circleSize)
                .clip(CircleShape)
                .background(if (enabled) c.surfaceMuted else c.surface)
                .border(1.dp, c.outline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) c.inkPrimary else c.inkTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(AppSpacing.s75))
        Text(
            text = label,
            style = t.caption1,
            color = if (enabled) c.inkSecondary else c.inkTertiary
        )
    }
}

@Composable
fun AddContactDialog(
    initialPhone: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    var name by remember { mutableStateOf("") }
    var phone by remember(initialPhone) { mutableStateOf(initialPhone) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        shape = RoundedCornerShape(AppRadius.xxl),
        title = {
            Text(
                text = stringResource(R.string.add_contact),
                style = t.heading6,
                color = c.inkPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name", style = t.caption1) },
                    textStyle = t.body3.copy(color = c.inkPrimary),
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.mint,
                        unfocusedBorderColor = c.outline,
                        focusedLabelColor = c.mintOnSoft,
                        unfocusedLabelColor = c.inkSecondary,
                        focusedContainerColor = c.surface,
                        unfocusedContainerColor = c.surfaceMuted,
                        cursorColor = c.mint
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_contact_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone or SIP number", style = t.caption1) },
                    textStyle = t.monoBody.copy(color = c.inkPrimary),
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.mint,
                        unfocusedBorderColor = c.outline,
                        focusedLabelColor = c.mintOnSoft,
                        unfocusedLabelColor = c.inkSecondary,
                        focusedContainerColor = c.surface,
                        unfocusedContainerColor = c.surfaceMuted,
                        cursorColor = c.mint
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
                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.mint,
                    contentColor = c.onAccent,
                    disabledContainerColor = c.surfaceMuted,
                    disabledContentColor = c.inkTertiary
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale(enabled = name.isNotBlank() && phone.isNotBlank())
                    .testTag("add_contact_save_button")
            ) {
                Text("Save", style = t.buttonSm)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale()
            ) {
                Text(stringResource(R.string.action_cancel), style = t.buttonSm, color = c.inkSecondary)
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
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    var name by remember(contact.id) { mutableStateOf(contact.name) }
    var phone by remember(contact.id) { mutableStateOf(contact.phoneNumber) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        shape = RoundedCornerShape(AppRadius.xxl),
        title = {
            Text(
                text = stringResource(R.string.edit_contact),
                style = t.heading6,
                color = c.inkPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name", style = t.caption1) },
                    textStyle = t.body3.copy(color = c.inkPrimary),
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.mint,
                        unfocusedBorderColor = c.outline,
                        focusedLabelColor = c.mintOnSoft,
                        unfocusedLabelColor = c.inkSecondary,
                        focusedContainerColor = c.surface,
                        unfocusedContainerColor = c.surfaceMuted,
                        cursorColor = c.mint
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_contact_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone or SIP number", style = t.caption1) },
                    textStyle = t.monoBody.copy(color = c.inkPrimary),
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.mint,
                        unfocusedBorderColor = c.outline,
                        focusedLabelColor = c.mintOnSoft,
                        unfocusedLabelColor = c.inkSecondary,
                        focusedContainerColor = c.surface,
                        unfocusedContainerColor = c.surfaceMuted,
                        cursorColor = c.mint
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
                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.mint,
                    contentColor = c.onAccent,
                    disabledContainerColor = c.surfaceMuted,
                    disabledContentColor = c.inkTertiary
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale(enabled = name.isNotBlank() && phone.isNotBlank())
                    .testTag("edit_contact_save_button")
            ) {
                Text("Save changes", style = t.buttonSm)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale()
            ) {
                Text(stringResource(R.string.action_cancel), style = t.buttonSm, color = c.inkSecondary)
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
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        shape = RoundedCornerShape(AppRadius.xxl),
        title = {
            Text(
                text = stringResource(R.string.delete_contact_title),
                style = t.heading6,
                color = c.inkPrimary
            )
        },
        text = {
            Text(
                text = stringResource(R.string.delete_contact_confirm, contact.name),
                style = t.body6,
                color = c.inkSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.destructive,
                    contentColor = c.onAccent
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale()
                    .testTag("delete_contact_confirm_button")
            ) {
                Text(stringResource(R.string.action_delete), style = t.buttonSm)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale()
                    .testTag("delete_contact_cancel_button")
            ) {
                Text(stringResource(R.string.action_cancel), style = t.buttonSm, color = c.inkSecondary)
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
