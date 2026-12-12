package com.clros.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clros.R
import com.clros.sip.CallConferenceState
import com.clros.sip.ConferenceParticipant
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale

/**
 * Compact pill displayed in the Active Call header when a SIM or SIP conference is active.
 * Opens [ConferenceParticipantsSheet] to separate or drop individual callers.
 */
@Composable
fun ConferenceManagePill(
    participantCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val count = participantCount.coerceAtLeast(2)

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = c.mintSoft,
        border = BorderStroke(1.dp, c.mint.copy(alpha = 0.45f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .pressScale()
            .testTag("call_manage_conference_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            Icon(
                imageVector = PhosphorIcons.UserGear,
                contentDescription = stringResource(R.string.conference_action_manage),
                tint = c.mintOnSoft,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(R.string.conference_manage_pill_format, count),
                style = t.buttonXsm,
                color = c.mintOnSoft,
                maxLines = 1
            )
            Icon(
                imageVector = PhosphorIcons.CaretRight,
                contentDescription = null,
                tint = c.mintOnSoft,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

/**
 * Compact secondary-call bar shown above the in-call control grid when two calls exist
 * (e.g. an active call + a held call, or a private call + a held conference).
 */
@Composable
fun SecondaryCallBanner(
    conference: CallConferenceState,
    onSwap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    Surface(
        shape = RoundedCornerShape(AppRadius.xl),
        color = c.surfaceMuted,
        border = BorderStroke(1.dp, c.outline),
        modifier = modifier
            .fillMaxWidth()
            .testTag("call_secondary_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (conference.isSecondaryRingingOrDialing) c.mintSoft else c.warningSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (conference.isSecondaryRingingOrDialing) {
                            PhosphorIcons.PhoneOutgoing
                        } else {
                            PhosphorIcons.Pause
                        },
                        contentDescription = null,
                        tint = if (conference.isSecondaryRingingOrDialing) c.mintOnSoft else c.warning,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = conference.secondaryCallTitle,
                        style = t.body5,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("call_secondary_title")
                    )
                    if (conference.secondaryCallStatus.isNotBlank()) {
                        Text(
                            text = conference.secondaryCallStatus,
                            style = t.caption5,
                            color = if (conference.isSecondaryRingingOrDialing) c.mintOnSoft else c.warning,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (conference.canSwap) {
                    Surface(
                        onClick = onSwap,
                        shape = CircleShape,
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .pressScale()
                            .testTag("call_secondary_swap_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.ArrowsClockwise,
                                contentDescription = stringResource(R.string.conference_action_swap),
                                tint = c.inkPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.conference_action_swap),
                                style = t.buttonXsm,
                                color = c.inkPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (conference.carrierMergeUnsupported) {
                Text(
                    text = stringResource(R.string.conference_carrier_merge_unsupported),
                    style = t.caption5,
                    color = c.inkSecondary,
                    modifier = Modifier.testTag("call_carrier_merge_unsupported_notice")
                )
            }
        }
    }
}

/**
 * Bottom sheet listing all callers in the active SIM or SIP conference with per-participant
 * Private (separate) and Drop (disconnect) controls, plus an Add Caller CTA when capacity allows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConferenceParticipantsSheet(
    isSimCall: Boolean,
    conference: CallConferenceState,
    onSeparateParticipant: (String) -> Unit,
    onDisconnectParticipant: (String) -> Unit,
    onAddAnotherCaller: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.inkPrimary,
        shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = AppSpacing.s100, bottom = AppSpacing.s50)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(c.outline)
            )
        },
        modifier = Modifier.testTag("conference_participants_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.s200)
                .padding(bottom = AppSpacing.s200)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.conference_participants_sheet_title),
                        style = t.title2,
                        color = c.inkPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(
                            if (isSimCall) {
                                R.string.conference_participants_sim_hint
                            } else {
                                R.string.conference_participants_sip_hint
                            }
                        ),
                        style = t.caption4,
                        color = c.inkSecondary
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = c.mintSoft,
                    border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "${conference.participantCount}",
                        style = t.monoCaption,
                        color = c.mintOnSoft,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(AppRadius.xl),
                color = c.surfaceMuted,
                border = BorderStroke(1.dp, c.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    conference.participants.forEachIndexed { index, participant ->
                        ConferenceParticipantRow(
                            participant = participant,
                            onSeparate = {
                                onDismiss()
                                onSeparateParticipant(participant.id)
                            },
                            onDisconnect = {
                                onDisconnectParticipant(participant.id)
                            }
                        )
                        if (index < conference.participants.lastIndex) {
                            HorizontalDivider(
                                color = c.outline.copy(alpha = 0.6f),
                                modifier = Modifier.padding(horizontal = AppSpacing.s100)
                            )
                        }
                    }
                }
            }

            if (conference.canAddCall) {
                Button(
                    onClick = {
                        onDismiss()
                        onAddAnotherCaller()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.mint,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("conference_sheet_add_caller_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.UserPlus,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.s75))
                    Text(
                        text = stringResource(R.string.conference_add_caller_cta),
                        style = t.buttonSm
                    )
                }
            }
        }
    }
}

@Composable
private fun ConferenceParticipantRow(
    participant: ConferenceParticipant,
    onSeparate: () -> Unit,
    onDisconnect: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100)
            .testTag("conference_participant_row_${participant.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (participant.isInConference) c.mintSoft else c.surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = PhosphorIcons.User,
                contentDescription = null,
                tint = if (participant.isInConference) c.mintOnSoft else c.inkSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = participant.title,
                style = t.body5,
                color = c.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildString {
                if (participant.displayName.isNotBlank() && participant.number.isNotBlank()) {
                    append(participant.number)
                    append(" • ")
                }
                append(participant.statusLabel)
            }
            Text(
                text = subtitle,
                style = t.caption5,
                color = if (participant.isOnHold) c.warning else c.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (participant.canSeparate) {
            Surface(
                onClick = onSeparate,
                shape = CircleShape,
                color = c.surface,
                border = BorderStroke(1.dp, c.outline),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .pressScale()
                    .testTag("conference_separate_${participant.id}")
            ) {
                Text(
                    text = stringResource(R.string.conference_action_separate),
                    style = t.buttonXsm,
                    color = c.inkPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        if (participant.canDisconnect) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(c.destructiveSoft)
                    .pressScale()
                    .clickable(onClick = onDisconnect)
                    .testTag("conference_drop_${participant.id}"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = PhosphorIcons.PhoneDisconnect,
                    contentDescription = stringResource(R.string.conference_action_drop),
                    tint = c.destructive,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
