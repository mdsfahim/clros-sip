package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.RecordingPlaybackState
import com.example.data.local.CallDirection
import com.example.data.local.CallRecordingEntity
import com.example.telecom.OemRecordingReadiness
import com.example.telecom.SimRecordAudioSource
import com.example.ui.theme.BrandMint
import com.example.ui.theme.BrandMintOnSoft
import com.example.ui.theme.BrandMintSoft
import com.example.ui.theme.CallHangupRed
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.InkTertiary
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusGreenBg
import com.example.ui.theme.StatusRedBg
import com.example.ui.theme.SurfaceDivider
import com.example.ui.theme.SurfaceLight
import com.example.ui.theme.SurfaceMuted
import com.example.ui.theme.SurfaceWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallRecordingScreen(
    autoRecordEnabled: Boolean,
    simSpeakerAssistEnabled: Boolean,
    simRecordAudioSource: SimRecordAudioSource,
    oemReadiness: OemRecordingReadiness,
    hasLinkedOemFolder: Boolean,
    recordings: List<CallRecordingEntity>,
    playbackState: RecordingPlaybackState,
    onBack: () -> Unit,
    onToggleAutoRecord: (Boolean) -> Unit,
    onToggleSimSpeakerAssist: (Boolean) -> Unit,
    onSelectSimAudioSource: (SimRecordAudioSource) -> Unit,
    onRequestDefaultDialer: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenOemBackgroundPermissions: () -> Unit,
    onPickOemRecordingsFolder: () -> Unit,
    onResyncOemRecordingsFolder: () -> Unit,
    onTogglePlay: (CallRecordingEntity) -> Unit,
    onSeek: (Int) -> Unit,
    onDismissReceiverTip: () -> Unit,
    onDeleteRecording: (CallRecordingEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val metrics = LocalAppDisplayMetrics.current
    val dateFormatter = remember { SimpleDateFormat("MMM dd, h:mm a", Locale.getDefault()) }
    var showSourcePickerSheet by remember { mutableStateOf(false) }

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
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("call_recording_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = InkPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.settings_call_recording),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = StatusRedBg,
                    modifier = Modifier.padding(end = 10.dp)
                ) {
                    Text(
                        text = "${recordings.size} saved",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = CallHangupRed,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = metrics.horizontalGutter,
                    end = metrics.horizontalGutter,
                    top = 4.dp,
                    bottom = if (playbackState.showReceiverModeTip) 112.dp else 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(metrics.sectionSpacing)
            ) {
                // 1. Auto-Record Master Switch Card (SIM & SIP)
                item(key = "auto_record_card") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = SurfaceWhite,
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, SurfaceDivider)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = metrics.cardPaddingHorizontal,
                                    vertical = metrics.cardPaddingVertical
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(StatusRedBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FiberManualRecord,
                                        contentDescription = null,
                                        tint = CallHangupRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Auto-Record All Calls",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = InkPrimary
                                    )
                                    Text(
                                        text = "Automatically record incoming & outgoing SIM and SIP calls",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = autoRecordEnabled,
                                onCheckedChange = onToggleAutoRecord,
                                modifier = Modifier.testTag("auto_record_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = BrandMint,
                                    uncheckedThumbColor = Color.White,
                                    uncheckedTrackColor = Color(0xFFD6D8DE),
                                    uncheckedBorderColor = Color.Transparent
                                )
                            )
                        }
                    }
                }

                // 2. OEM Recording Compatibility & Built-In Permission Checklist (ColorOS / Realme UI / HyperOS / One UI)
                item(key = "oem_setup_card") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = SurfaceWhite,
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, SurfaceDivider)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = metrics.cardPaddingHorizontal,
                                    vertical = metrics.cardPaddingVertical
                                ),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(BrandMintSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PhoneAndroid,
                                            contentDescription = null,
                                            tint = BrandMintOnSoft,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "${oemReadiness.oemFamily.displayName} Setup",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = InkPrimary
                                        )
                                        Text(
                                            text = if (oemReadiness.hasPrivilegedVoiceCallGrant) {
                                                "Direct system VOICE_CALL line capture active"
                                            } else {
                                                "Foreground microphone + OEM-tuned voice capture"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = InkSecondary
                                        )
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = if (oemReadiness.allUserPermissionsReady) StatusGreenBg else StatusAmberBg
                                ) {
                                    Text(
                                        text = if (oemReadiness.allUserPermissionsReady) "Ready" else "Setup",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (oemReadiness.allUserPermissionsReady) StatusGreen else StatusAmber,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            HorizontalDivider(color = SurfaceDivider)

                            OemPermissionCheckRow(
                                title = "Default Phone App",
                                subtitle = "Required for native SIM InCallService & Record button",
                                granted = oemReadiness.isDefaultDialer,
                                actionLabel = "Set",
                                onAction = onRequestDefaultDialer,
                                testTag = "oem_perm_default_dialer"
                            )

                            OemPermissionCheckRow(
                                title = "Microphone Permission",
                                subtitle = "Foreground call audio capture while recording",
                                granted = oemReadiness.hasMicPermission,
                                actionLabel = "Allow",
                                onAction = onRequestMicPermission,
                                testTag = "oem_perm_microphone"
                            )

                            OemPermissionCheckRow(
                                title = "${oemReadiness.oemFamily.displayName} Background",
                                subtitle = oemReadiness.oemFamily.backgroundPermissionLabel,
                                granted = oemReadiness.isBatteryUnrestricted,
                                actionLabel = "Open",
                                onAction = onOpenOemBackgroundPermissions,
                                testTag = "oem_perm_background"
                            )

                            HorizontalDivider(color = SurfaceDivider)

                            // SIM Audio Source Selector Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { showSourcePickerSheet = true }
                                    .padding(vertical = 6.dp)
                                    .testTag("sim_audio_source_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = null,
                                        tint = BrandMintOnSoft,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "SIM Audio Source",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = InkPrimary
                                        )
                                        Text(
                                            text = simRecordAudioSource.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = BrandMintOnSoft,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                                Text(
                                    text = "Change",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = BrandMintOnSoft
                                )
                            }

                            HorizontalDivider(color = SurfaceDivider)

                            // Optional SIM Speaker Assist Toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = null,
                                        tint = InkSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "SIM Speaker Assist",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = InkPrimary
                                        )
                                        Text(
                                            text = "Boost two-way voice capture if Android restricts direct internal line; restores earpiece on stop",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = InkSecondary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = simSpeakerAssistEnabled,
                                    onCheckedChange = onToggleSimSpeakerAssist,
                                    modifier = Modifier.testTag("sim_speaker_assist_switch"),
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = BrandMint,
                                        uncheckedThumbColor = Color.White,
                                        uncheckedTrackColor = Color(0xFFD6D8DE),
                                        uncheckedBorderColor = Color.Transparent
                                    )
                                )
                            }

                            HorizontalDivider(color = SurfaceDivider)

                            // Optional Built-In OEM Recordings Folder Import (Zero Broad Storage Permissions via SAF)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = InkSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Import Built-In OEM Recordings",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = InkPrimary
                                    )
                                }
                                Text(
                                    text = "Suggested folder on ${oemReadiness.oemFamily.displayName}: ${oemReadiness.oemFamily.suggestedRecordingsFolderHint}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onPickOemRecordingsFolder,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 44.dp)
                                            .testTag("pick_oem_recordings_folder_button"),
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, BrandMint)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderOpen,
                                            contentDescription = null,
                                            tint = BrandMintOnSoft,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (hasLinkedOemFolder) "Change Folder" else "Select Folder",
                                            color = BrandMintOnSoft,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (hasLinkedOemFolder) {
                                        OutlinedButton(
                                            onClick = onResyncOemRecordingsFolder,
                                            modifier = Modifier
                                                .heightIn(min = 44.dp)
                                                .testTag("resync_oem_recordings_folder_button"),
                                            shape = CircleShape,
                                            border = BorderStroke(1.dp, SurfaceDivider)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = "Resync OEM folder",
                                                tint = InkPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Sync", color = InkPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Saved Recordings List OR Empty State
                if (recordings.isEmpty()) {
                    item(key = "recordings_empty") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(SurfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = InkSecondary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.empty_recordings_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = InkPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.empty_recordings_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    item(key = "recordings_section_header") {
                        Text(
                            text = "Saved Recordings (${recordings.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = InkSecondary,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                        )
                    }

                    items(recordings, key = { it.id }) { rec ->
                        val isActive = playbackState.activeRecordingId == rec.id
                        val isPlaying = isActive && playbackState.isPlaying
                        val title = rec.callerName?.takeIf { it.isNotBlank() } ?: rec.callerNumber
                        val dirIcon = if (rec.callDirection == CallDirection.INCOMING) {
                            Icons.AutoMirrored.Rounded.CallReceived
                        } else {
                            Icons.AutoMirrored.Rounded.CallMade
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("recording_card_${rec.id}"),
                            shape = RoundedCornerShape(22.dp),
                            color = SurfaceWhite,
                            shadowElevation = if (isActive) 3.dp else 1.dp,
                            border = BorderStroke(
                                width = if (isActive) 1.5.dp else 1.dp,
                                color = if (isActive) BrandMint else SurfaceDivider
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = metrics.cardPaddingHorizontal,
                                        vertical = metrics.cardPaddingVertical
                                    )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(if (isPlaying) BrandMint else BrandMintSoft)
                                            .clickable { onTogglePlay(rec) }
                                            .testTag("recording_play_${rec.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause recording" else "Play recording",
                                            tint = if (isPlaying) Color.White else BrandMintOnSoft,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = dirIcon,
                                                contentDescription = null,
                                                tint = InkTertiary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = BrandMintSoft
                                            ) {
                                                Text(
                                                    text = "${rec.accountSlot} ${rec.accountLabel}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = BrandMintOnSoft,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                            Text(
                                                text = dateFormatter.format(Date(rec.createdAtMillis)),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = InkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "${formatSeconds(rec.durationSeconds)} • ${formatFileSize(rec.fileSizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = InkTertiary
                                        )
                                    }

                                    IconButton(
                                        onClick = { onDeleteRecording(rec) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("recording_delete_${rec.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete recording",
                                            tint = CallHangupRed,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }

                                if (isActive) {
                                    Spacer(modifier = Modifier.height(8.dp))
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
                                        recordingId = rec.id,
                                        positionMs = playbackState.positionMs,
                                        durationMs = playbackState.durationMs
                                            .coerceAtLeast(rec.durationSeconds * 1000)
                                            .coerceAtLeast(1),
                                        onSeek = onSeek
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Receiver Mode Tip Banner (matches HTML #2B2B2B toast)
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

    if (showSourcePickerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSourcePickerSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceWhite,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "SIM Recording Audio Source",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = InkPrimary
                )
                Text(
                    text = "CLros Sip automatically falls back if your phone restricts direct VOICE_CALL audio.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))

                SimRecordAudioSource.entries.forEach { source ->
                    val selected = source == simRecordAudioSource
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelectSimAudioSource(source)
                                showSourcePickerSheet = false
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("sim_source_option_${source.name}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = {
                                onSelectSimAudioSource(source)
                                showSourcePickerSheet = false
                            },
                            colors = RadioButtonDefaults.colors(selectedColor = BrandMint)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = source.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = InkPrimary
                            )
                            Text(
                                text = source.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                    }
                }

                TextButton(
                    onClick = { showSourcePickerSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_cancel), color = InkSecondary)
                }
            }
        }
    }
}

@Composable
private fun OemPermissionCheckRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.SettingsSuggest,
                contentDescription = null,
                tint = if (granted) StatusGreen else StatusAmber,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = InkPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        if (granted) {
            Text(
                text = "Active",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = StatusGreen
            )
        } else {
            Surface(
                shape = CircleShape,
                color = BrandMintSoft,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onAction)
                    .testTag(testTag)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = BrandMintOnSoft,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

private fun formatSeconds(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return "%02d:%02d".format(safe / 60, safe % 60)
}

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
        bytes >= 1024L -> "${bytes / 1024L} KB"
        else -> "$bytes B"
    }
}
