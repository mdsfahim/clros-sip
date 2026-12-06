package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RecordingPlaybackState
import com.example.data.local.CallDirection
import com.example.data.local.CallRecordingEntity
import com.example.telecom.RecordingStorageHelper
import com.example.ui.theme.AppMotion
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CallRecordingScreen(
    autoRecordEnabled: Boolean,
    hasPrivilegedSimRecording: Boolean,
    recordings: List<CallRecordingEntity>,
    playbackState: RecordingPlaybackState,
    onBack: () -> Unit,
    onToggleAutoRecord: (Boolean) -> Unit,
    onTogglePlay: (CallRecordingEntity) -> Unit,
    onSeek: (Int) -> Unit,
    onDismissReceiverTip: () -> Unit,
    onDeleteRecording: (CallRecordingEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }
    val dateFormatter = remember { SimpleDateFormat("MMM dd, h:mm a", Locale.getDefault()) }

    val cardRadius = AppRadius.xxl
    val nestedIconRadius = AppRadius.nested(cardRadius, metrics.cardPaddingHorizontal)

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
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s75),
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
                            .pressScale()
                            .testTag("call_recording_back_button")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.ArrowLeft,
                            contentDescription = "Back",
                            tint = c.inkPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.s50))
                    Text(
                        text = stringResource(R.string.settings_call_recording),
                        style = t.heading6,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = c.destructiveSoft,
                    border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.28f)),
                    modifier = Modifier.padding(end = AppSpacing.s100)
                ) {
                    Text(
                        text = "${recordings.size} saved",
                        style = t.monoCaption,
                        color = c.destructive,
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = metrics.horizontalGutter,
                    end = metrics.horizontalGutter,
                    top = AppSpacing.s50,
                    bottom = if (playbackState.showReceiverModeTip) 112.dp else AppSpacing.s400
                ),
                verticalArrangement = Arrangement.spacedBy(metrics.sectionSpacing)
            ) {
                // 1. Auto-record toggle + storage summary
                item(key = "auto_record_card") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(cardRadius),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = metrics.cardPaddingHorizontal,
                                    vertical = metrics.cardPaddingVertical
                                ),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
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
                                            .clip(RoundedCornerShape(nestedIconRadius.coerceAtLeast(AppRadius.md)))
                                            .background(c.destructiveSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = PhosphorIcons.Record,
                                            contentDescription = null,
                                            tint = c.destructive,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(AppSpacing.s100))
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = stringResource(
                                                if (hasPrivilegedSimRecording) {
                                                    R.string.call_recording_auto_all_title
                                                } else {
                                                    R.string.call_recording_auto_sip_title
                                                }
                                            ),
                                            style = t.body1,
                                            color = c.inkPrimary
                                        )
                                        Text(
                                            text = stringResource(
                                                if (hasPrivilegedSimRecording) {
                                                    R.string.call_recording_auto_all_desc
                                                } else {
                                                    R.string.call_recording_auto_sip_desc
                                                }
                                            ),
                                            style = t.caption5,
                                            color = c.inkSecondary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Switch(
                                    checked = autoRecordEnabled,
                                    onCheckedChange = onToggleAutoRecord,
                                    modifier = Modifier.testTag("auto_record_switch"),
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = c.onAccent,
                                        checkedTrackColor = c.mint,
                                        uncheckedThumbColor = c.surface,
                                        uncheckedTrackColor = c.surfaceRaised,
                                        uncheckedBorderColor = c.outline
                                    )
                                )
                            }

                            HorizontalDivider(color = c.outline)

                            val supportsPublicFolder = RecordingStorageHelper.isPublicScopedStorageSupported()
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
                                    Icon(
                                        imageVector = PhosphorIcons.FolderOpen,
                                        contentDescription = null,
                                        tint = if (supportsPublicFolder) c.mintOnSoft else c.inkTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(
                                            text = if (supportsPublicFolder) {
                                                "${RecordingStorageHelper.PUBLIC_DISPLAY_FOLDER} • .awb"
                                            } else {
                                                stringResource(R.string.call_recording_legacy_storage_label)
                                            },
                                            style = t.body5,
                                            color = if (supportsPublicFolder) c.inkPrimary else c.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (supportsPublicFolder) {
                                                "HD voice • Accessible anytime"
                                            } else {
                                                stringResource(R.string.call_recording_public_folder_unavailable)
                                            },
                                            style = t.caption5,
                                            color = if (supportsPublicFolder) c.inkSecondary else c.inkTertiary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Surface(
                                    shape = CircleShape,
                                    color = c.mintSoft
                                ) {
                                    Text(
                                        text = if (hasPrivilegedSimRecording) "SIM + SIP Ready" else "SIP Ready",
                                        style = t.caption3,
                                        color = c.mintOnSoft,
                                        modifier = Modifier.padding(
                                            horizontal = AppSpacing.s100,
                                            vertical = AppSpacing.s50
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. SIM Call Recording policy notice (or active badge on rooted/privileged devices)
                item(key = "sim_recording_policy_notice") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(
                                if (hasPrivilegedSimRecording) {
                                    "call_recording_sim_privileged_card"
                                } else {
                                    "call_recording_sim_policy_card"
                                }
                            ),
                        shape = RoundedCornerShape(cardRadius),
                        color = if (hasPrivilegedSimRecording) {
                            c.mintSoft.copy(alpha = 0.45f)
                        } else {
                            c.surfaceMuted
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (hasPrivilegedSimRecording) {
                                c.mint.copy(alpha = 0.35f)
                            } else {
                                c.outline
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = metrics.cardPaddingHorizontal,
                                    vertical = metrics.cardPaddingVertical
                                ),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(nestedIconRadius.coerceAtLeast(AppRadius.md)))
                                    .background(
                                        if (hasPrivilegedSimRecording) c.mintSoft else c.surface
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (hasPrivilegedSimRecording) {
                                            c.mint.copy(alpha = 0.30f)
                                        } else {
                                            c.outline
                                        },
                                        shape = RoundedCornerShape(nestedIconRadius.coerceAtLeast(AppRadius.md))
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (hasPrivilegedSimRecording) {
                                        PhosphorIcons.CheckCircle
                                    } else {
                                        PhosphorIcons.ShieldCheck
                                    },
                                    contentDescription = null,
                                    tint = if (hasPrivilegedSimRecording) c.mint else c.inkSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                            ) {
                                Text(
                                    text = stringResource(
                                        if (hasPrivilegedSimRecording) {
                                            R.string.sim_recording_privileged_card_title
                                        } else {
                                            R.string.sim_recording_policy_card_title
                                        }
                                    ),
                                    style = t.body4,
                                    color = c.inkPrimary
                                )
                                Text(
                                    text = stringResource(
                                        if (hasPrivilegedSimRecording) {
                                            R.string.sim_recording_privileged_card_body
                                        } else {
                                            R.string.sim_recording_policy_card_body
                                        }
                                    ),
                                    style = t.caption5,
                                    color = c.inkSecondary
                                )
                            }
                        }
                    }
                }

                // 3. Saved recordings list or empty state
                if (recordings.isEmpty()) {
                    item(key = "recordings_empty_state") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.s300, vertical = AppSpacing.s400)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(c.surfaceMuted)
                                    .border(1.dp, c.outline, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Waveform,
                                    contentDescription = null,
                                    tint = c.inkSecondary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(AppSpacing.s100))
                            Text(
                                text = stringResource(R.string.empty_recordings_title),
                                style = t.title3,
                                color = c.inkPrimary
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.s75))
                            Text(
                                text = stringResource(R.string.empty_recordings_subtitle),
                                style = t.body6,
                                color = c.inkSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    item(key = "recordings_section_header") {
                        Row(
                            modifier = Modifier.padding(top = AppSpacing.s50, start = AppSpacing.s50),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                        ) {
                            Text(
                                text = "Saved recordings",
                                style = t.caption1,
                                color = c.inkSecondary
                            )
                            Text(
                                text = "(${recordings.size})",
                                style = t.monoCaption,
                                color = c.inkTertiary
                            )
                        }
                    }

                    items(recordings, key = { it.id }) { rec ->
                        val isActive = playbackState.activeRecordingId == rec.id
                        val isPlaying = isActive && playbackState.isPlaying
                        val title = rec.callerName?.takeIf { it.isNotBlank() } ?: rec.callerNumber
                        val titleIsNumber = rec.callerName.isNullOrBlank()
                        val dirIcon = if (rec.callDirection == CallDirection.INCOMING) {
                            PhosphorIcons.PhoneIncoming
                        } else {
                            PhosphorIcons.PhoneOutgoing
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("recording_card_${rec.id}"),
                            shape = RoundedCornerShape(cardRadius),
                            color = c.surface,
                            border = BorderStroke(
                                width = if (isActive) 1.5.dp else 1.dp,
                                color = if (isActive) c.mint else c.outline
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
                                            .background(if (isPlaying) c.mint else c.mintSoft)
                                            .pressScale()
                                            .clickable { onTogglePlay(rec) }
                                            .testTag("recording_play_${rec.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) PhosphorIcons.Pause else PhosphorIcons.Play,
                                            contentDescription = if (isPlaying) "Pause recording" else "Play recording",
                                            tint = if (isPlaying) c.onAccent else c.mintOnSoft,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(AppSpacing.s100))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            style = if (titleIsNumber) t.monoBody else t.body1,
                                            color = c.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(AppSpacing.s25))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                        ) {
                                            Icon(
                                                imageVector = dirIcon,
                                                contentDescription = null,
                                                tint = c.inkTertiary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(AppRadius.sm),
                                                color = c.mintSoft
                                            ) {
                                                Text(
                                                    text = "${rec.accountSlot} ${rec.accountLabel}",
                                                    style = t.monoCaption,
                                                    color = c.mintOnSoft,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(
                                                        horizontal = AppSpacing.s50,
                                                        vertical = AppSpacing.s25
                                                    )
                                                )
                                            }
                                            Text(
                                                text = dateFormatter.format(Date(rec.createdAtMillis)),
                                                style = t.caption5,
                                                color = c.inkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(AppSpacing.s25))
                                        val displayedDurationSec = if (isActive && playbackState.durationMs > 0) {
                                            ((playbackState.durationMs + 500) / 1000).coerceAtLeast(1)
                                        } else {
                                            rec.durationSeconds
                                        }
                                        Text(
                                            text = "${formatSeconds(displayedDurationSec)} • ${formatFileSize(rec.fileSizeBytes)}",
                                            style = t.monoCaption,
                                            color = c.inkTertiary
                                        )
                                    }

                                    IconButton(
                                        onClick = { onDeleteRecording(rec) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .pressScale()
                                            .testTag("recording_delete_${rec.id}")
                                    ) {
                                        Icon(
                                            imageVector = PhosphorIcons.Trash,
                                            contentDescription = "Delete recording",
                                            tint = c.destructive,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                if (isActive) {
                                    Spacer(modifier = Modifier.height(AppSpacing.s75))
                                    if (playbackState.isEarpieceMode) {
                                        Surface(
                                            shape = CircleShape,
                                            color = c.mintSoft,
                                            border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f)),
                                            modifier = Modifier.padding(bottom = AppSpacing.s75)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(
                                                    horizontal = AppSpacing.s100,
                                                    vertical = AppSpacing.s50
                                                ),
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
                                        recordingId = rec.id,
                                        positionMs = playbackState.positionMs,
                                        durationMs = if (playbackState.durationMs > 0) {
                                            playbackState.durationMs
                                        } else {
                                            (rec.durationSeconds * 1000).coerceAtLeast(1)
                                        },
                                        onSeek = onSeek
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating receiver mode tip banner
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
