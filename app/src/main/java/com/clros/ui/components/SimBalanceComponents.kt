package com.clros.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.clros.R
import com.clros.simbalance.BdSimOperator
import com.clros.simbalance.PendingSimChangePrompt
import com.clros.simbalance.SimBalanceCheckMethod
import com.clros.simbalance.SimBalanceMode
import com.clros.simbalance.SimBalancePolicy
import com.clros.simbalance.SimBalanceStatus
import com.clros.simbalance.SimBalanceUiState
import com.clros.telecom.TelecomSimInfo
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Circular badge explicitly indicating that Airtel SIM balance support is under development.
 */
@Composable
fun SimAirtelUnderDevelopmentPill(
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    onClick: (() -> Unit)? = null,
    testTag: String = "sim_airtel_under_development_pill"
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    val pill: @Composable (Modifier) -> Unit = { targetMod ->
        Surface(
            modifier = targetMod,
            shape = CircleShape,
            color = c.warningSoft,
            border = BorderStroke(1.dp, c.warning.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = if (compact) 8.dp else 10.dp,
                    vertical = if (compact) 4.dp else 5.dp
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(c.warning)
                )
                Text(
                    text = stringResource(R.string.sim_balance_airtel_badge),
                    style = if (compact) t.monoCaption else t.caption3,
                    color = c.warning,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (onClick != null) {
        Box(
            modifier = modifier
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .pressScale()
                .clickable(onClick = onClick)
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            pill(Modifier)
        }
    } else {
        pill(modifier.testTag(testTag))
    }
}

/**
 * Compact circular pill displaying a SIM's balance, live checking spinner, waiting-for-SMS state,
 * or Airtel under-development badge for use in the Dialer quick popup and Calling Accounts.
 */
@Composable
fun SimBalanceBadgePill(
    state: SimBalanceUiState,
    onClick: (() -> Unit)? = null,
    testTag: String,
    modifier: Modifier = Modifier,
    compactInRow: Boolean = false
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    if (state.operator.isUnderDevelopment) {
        SimAirtelUnderDevelopmentPill(
            modifier = modifier,
            compact = true,
            onClick = onClick,
            testTag = testTag
        )
        return
    }

    val label: String
    val bgColor: Color
    val fgColor: Color
    val borderColor: Color
    val showSpinner: Boolean

    when (state.status) {
        SimBalanceStatus.CHECKING -> {
            label = stringResource(R.string.sim_balance_checking)
            bgColor = c.surfaceMuted
            fgColor = c.inkSecondary
            borderColor = c.outline
            showSpinner = true
        }
        SimBalanceStatus.READY -> {
            label = state.formattedBalance ?: stringResource(R.string.sim_balance_tap_to_check)
            val numeric = state.balanceAmount?.toDoubleOrNull()
            when {
                numeric != null && numeric <= 1.0 -> {
                    bgColor = c.destructiveSoft
                    fgColor = c.destructive
                    borderColor = c.destructive.copy(alpha = 0.38f)
                }
                numeric != null && numeric <= 5.0 -> {
                    bgColor = c.warningSoft
                    fgColor = c.warning
                    borderColor = c.warning.copy(alpha = 0.42f)
                }
                else -> {
                    bgColor = c.mintSoft
                    fgColor = c.mintOnSoft
                    borderColor = c.mint.copy(alpha = 0.35f)
                }
            }
            showSpinner = false
        }
        SimBalanceStatus.ERROR, SimBalanceStatus.PERMISSION_REQUIRED -> {
            label = state.formattedBalance ?: stringResource(R.string.mizu_balance_error_short)
            bgColor = if (state.hasBalance) c.mintSoft else c.destructiveSoft
            fgColor = if (state.hasBalance) c.mintOnSoft else c.destructive
            borderColor = if (state.hasBalance) c.mint.copy(alpha = 0.35f) else c.destructive.copy(alpha = 0.38f)
            showSpinner = false
        }
        SimBalanceStatus.LOGIN_REQUIRED -> {
            label = stringResource(R.string.sim_balance_sign_in_short)
            bgColor = c.warningSoft
            fgColor = c.warning
            borderColor = c.warning.copy(alpha = 0.45f)
            showSpinner = false
        }
        SimBalanceStatus.UNDER_DEVELOPMENT -> {
            SimAirtelUnderDevelopmentPill(
                modifier = modifier,
                compact = true,
                onClick = onClick,
                testTag = testTag
            )
            return
        }
        SimBalanceStatus.IDLE -> {
            val isUnsupported = !state.operator.isSupportedForCheck
            label = when {
                isUnsupported -> stringResource(R.string.sim_balance_unsupported_badge)
                state.hasBalance -> state.formattedBalance.orEmpty()
                else -> stringResource(R.string.sim_balance_tap_to_check)
            }
            bgColor = if (state.hasBalance) c.mintSoft else c.surfaceMuted
            fgColor = when {
                state.hasBalance -> c.mintOnSoft
                isUnsupported -> c.inkSecondary
                else -> c.inkPrimary
            }
            borderColor = if (state.hasBalance) c.mint.copy(alpha = 0.35f) else c.outline
            showSpinner = false
        }
    }

    val pillContent: @Composable (Modifier) -> Unit = { pillMod ->
        Surface(
            modifier = pillMod,
            shape = CircleShape,
            color = bgColor,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (showSpinner) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(10.dp),
                        strokeWidth = 1.5.dp,
                        color = fgColor
                    )
                }
                Text(
                    text = label,
                    style = t.monoCaption,
                    color = fgColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (onClick != null) {
        if (compactInRow) {
            pillContent(
                modifier
                    .clip(CircleShape)
                    .pressScale()
                    .clickable(onClick = onClick)
                    .testTag(testTag)
            )
        } else {
            Box(
                modifier = modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .pressScale()
                    .clickable(onClick = onClick)
                    .testTag(testTag),
                contentAlignment = Alignment.Center
            ) {
                pillContent(Modifier)
            }
        }
    } else {
        pillContent(modifier.testTag(testTag))
    }
}

/**
 * Step 1 of SIM Balance setup (Default + SIP mode): asks user whether to show SIM balance in-app.
 */
@Composable
fun SimBalanceOptInDialog(
    onConfirmYes: () -> Unit,
    onDeclineNo: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sim_balance_opt_in_dialog"),
            shape = RoundedCornerShape(AppRadius.xxl),
            color = c.surface,
            border = BorderStroke(1.dp, c.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.s200),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(c.mintSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.SimCard,
                            contentDescription = null,
                            tint = c.mintOnSoft,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.sim_balance_opt_in_title),
                        style = t.heading6,
                        color = c.inkPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = stringResource(R.string.sim_balance_opt_in_body),
                    style = t.body6,
                    color = c.inkSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDeclineNo,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("sim_balance_opt_in_no")
                    ) {
                        Text(
                            text = stringResource(R.string.sim_balance_opt_in_no),
                            style = t.buttonSm,
                            color = c.inkSecondary
                        )
                    }
                    Button(
                        onClick = onConfirmYes,
                        shape = RoundedCornerShape(AppRadius.xl),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("sim_balance_opt_in_yes")
                    ) {
                        Text(
                            text = stringResource(R.string.sim_balance_opt_in_yes),
                            style = t.buttonSm
                        )
                    }
                }
            }
        }
    }
}

/**
 * Step 2: Automatic SIM balance setup dialog displaying hardware-detected SIM networks
 * (read-only, no manual carrier spoofing) alongside Offline USSD / Online mode selection.
 */
@Composable
fun SimOperatorPickerDialog(
    activeSims: List<TelecomSimInfo>,
    draftOperators: Map<String, BdSimOperator>,
    onSaveAndContinue: () -> Unit,
    onDismiss: () -> Unit,
    draftModes: Map<String, SimBalanceMode> = emptyMap(),
    onSelectMode: (storageKey: String, mode: SimBalanceMode) -> Unit = { _, _ -> },
    highlightedNewSimKeys: Set<String> = emptySet(),
    highlightedHeadline: String? = null
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val orderedSims = remember(activeSims, highlightedNewSimKeys) {
        if (highlightedNewSimKeys.isEmpty()) {
            activeSims
        } else {
            val (newOnes, existingOnes) = activeSims.partition {
                SimBalancePolicy.storageKey(it) in highlightedNewSimKeys
            }
            newOnes + existingOnes
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sim_operator_picker_dialog"),
            shape = RoundedCornerShape(AppRadius.xxl),
            color = c.surface,
            border = BorderStroke(1.dp, c.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.s200)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(c.mintSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.SimCard,
                                contentDescription = null,
                                tint = c.mintOnSoft,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.sim_operator_picker_title),
                            style = t.heading6,
                            color = c.inkPrimary
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("sim_operator_picker_close")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.X,
                            contentDescription = stringResource(R.string.action_close),
                            tint = c.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.sim_operator_picker_subtitle),
                    style = t.caption5,
                    color = c.inkSecondary
                )

                if (!highlightedHeadline.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sim_operator_picker_change_banner"),
                        shape = RoundedCornerShape(AppRadius.lg),
                        color = c.mintSoft,
                        border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = stringResource(R.string.sim_change_detected_picker_note, highlightedHeadline),
                            style = t.caption3,
                            color = c.mintOnSoft,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }

                if (orderedSims.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.lg),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Text(
                            text = stringResource(R.string.sim_operator_picker_empty),
                            style = t.caption5,
                            color = c.inkSecondary,
                            modifier = Modifier.padding(AppSpacing.s100)
                        )
                    }
                } else {
                    orderedSims.forEach { sim ->
                        val key = SimBalancePolicy.storageKey(sim)
                        val isNewlyDetected = key in highlightedNewSimKeys
                        val detectedOp = draftOperators[key] ?: BdSimOperator.detect(sim)
                        val selectedMode = detectedOp.effectiveMode(draftModes[key])
                        val resolvedMethod = detectedOp.resolveCheckMethod(selectedMode)
                        val isSupported = detectedOp.isSupportedForCheck
                        val carrierDesc = sim.carrierName.ifBlank { sim.displayName }.ifBlank { "SIM ${sim.slotIndex}" }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sim_operator_picker_slot_${sim.slotIndex}"),
                            shape = RoundedCornerShape(AppRadius.xl),
                            color = c.surfaceMuted,
                            border = BorderStroke(
                                width = if (isNewlyDetected) 1.5.dp else 1.dp,
                                color = if (isNewlyDetected) c.mint else c.outline
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppSpacing.s100),
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isSupported) c.mintSoft else c.surface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSupported) c.mint.copy(alpha = 0.35f) else c.outline
                                        )
                                    ) {
                                        Text(
                                            text = "SIM ${sim.slotIndex}",
                                            style = t.monoCaption,
                                            color = if (isSupported) c.mintOnSoft else c.inkSecondary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Text(
                                        text = carrierDesc,
                                        style = t.body3,
                                        color = c.inkPrimary,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (detectedOp.isUnderDevelopment) {
                                        SimAirtelUnderDevelopmentPill(compact = true)
                                    } else if (!isSupported) {
                                        Surface(
                                            shape = CircleShape,
                                            color = c.surface,
                                            border = BorderStroke(1.dp, c.outline)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.sim_balance_unsupported_badge),
                                                style = t.monoCaption,
                                                color = c.inkSecondary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    } else if (resolvedMethod.isOnlineApi) {
                                        Surface(
                                            shape = CircleShape,
                                            color = c.mintSoft,
                                            border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
                                        ) {
                                            Text(
                                                text = detectedOp.onlineProviderLabel.ifBlank {
                                                    stringResource(R.string.sim_balance_otp_badge)
                                                },
                                                style = t.monoCaption,
                                                color = c.mintOnSoft,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    } else if (resolvedMethod == SimBalanceCheckMethod.USSD) {
                                        Surface(
                                            shape = CircleShape,
                                            color = c.surface,
                                            border = BorderStroke(1.dp, c.outline)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.sim_balance_ussd_badge),
                                                style = t.monoCaption,
                                                color = c.inkSecondary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                // Read-only hardware-detected network status row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("sim_detected_op_${sim.slotIndex}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isSupported) c.mintSoft else c.surface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSupported) c.mint.copy(alpha = 0.4f) else c.outline
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            if (isSupported) {
                                                Icon(
                                                    imageVector = PhosphorIcons.Check,
                                                    contentDescription = null,
                                                    tint = c.mintOnSoft,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                            Text(
                                                text = if (isSupported) {
                                                    detectedOp.displayName
                                                } else {
                                                    stringResource(R.string.sim_balance_unsupported_badge)
                                                },
                                                style = t.caption3,
                                                color = if (isSupported) c.mintOnSoft else c.inkSecondary
                                            )
                                        }
                                    }
                                    if (isSupported) {
                                        Text(
                                            text = stringResource(R.string.sim_balance_auto_detected),
                                            style = t.caption5,
                                            color = c.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                    if (isNewlyDetected) {
                                        Surface(
                                            modifier = Modifier.testTag("sim_picker_new_badge_${sim.slotIndex}"),
                                            shape = CircleShape,
                                            color = c.mint,
                                        ) {
                                            Text(
                                                text = "New",
                                                style = t.monoCaption,
                                                color = c.onAccent,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                if (!isSupported) {
                                    Text(
                                        text = stringResource(R.string.sim_balance_unsupported_desc),
                                        style = t.caption5,
                                        color = c.inkSecondary
                                    )
                                } else if (detectedOp.isUnderDevelopment) {
                                    Text(
                                        text = stringResource(R.string.sim_balance_airtel_desc, detectedOp.displayName),
                                        style = t.caption5,
                                        color = c.inkSecondary
                                    )
                                } else if (detectedOp.showsModeToggleRow) {
                                    SimBalanceModeToggleRow(
                                        operator = detectedOp,
                                        selectedMode = detectedOp.effectiveMode(selectedMode),
                                        onSelectMode = { mode -> onSelectMode(key, mode) },
                                        slotTagPrefix = "sim_picker_slot_${sim.slotIndex}"
                                    )
                                } else if (resolvedMethod.isOnlineApi) {
                                    Text(
                                        text = stringResource(
                                            R.string.sim_balance_online_signin_hint,
                                            detectedOp.onlineProviderLabel.ifBlank { detectedOp.displayName }
                                        ),
                                        style = t.caption5,
                                        color = c.inkSecondary
                                    )
                                } else if (resolvedMethod == SimBalanceCheckMethod.USSD && detectedOp.balanceUssd.isNotBlank()) {
                                    Text(
                                        text = stringResource(
                                            R.string.sim_balance_offline_only_hint,
                                            detectedOp.balanceUssd
                                        ),
                                        style = t.caption5,
                                        color = c.inkSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("sim_operator_picker_cancel")
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = t.buttonSm,
                            color = c.inkSecondary
                        )
                    }
                    Button(
                        onClick = onSaveAndContinue,
                        enabled = activeSims.isNotEmpty(),
                        shape = RoundedCornerShape(AppRadius.xl),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("sim_operator_picker_save")
                    ) {
                        Text(
                            text = stringResource(R.string.sim_operator_picker_save),
                            style = t.buttonSm
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact SIM card rows for the Calling Accounts screen (Default Dialer + SIP mode only).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CallingAccountsSimBalanceSection(
    simStates: List<SimBalanceUiState>,
    onConfigureOperators: () -> Unit,
    onRefreshSim: (String) -> Unit,
    onOpenSimDetail: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (simStates.isEmpty()) return
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("calling_accounts_sim_section"),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s50),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.sim_balance_section_title),
                style = t.body2,
                color = c.inkPrimary
            )
            Surface(
                modifier = Modifier
                    .clip(CircleShape)
                    .pressScale()
                    .clickable(onClick = onConfigureOperators)
                    .testTag("calling_accounts_configure_sim_operators"),
                shape = CircleShape,
                color = c.surfaceMuted,
                border = BorderStroke(1.dp, c.outline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = PhosphorIcons.SlidersHorizontal,
                        contentDescription = null,
                        tint = c.inkSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = stringResource(R.string.sim_balance_change_operator),
                        style = t.caption4,
                        color = c.inkPrimary
                    )
                }
            }
        }

        simStates.forEach { sim ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppRadius.xl))
                    .clickable { onOpenSimDetail(sim.storageKey) }
                    .testTag("calling_accounts_sim_card_${sim.slotIndex}"),
                shape = RoundedCornerShape(AppRadius.xl),
                color = c.surface,
                border = BorderStroke(1.dp, c.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        sim.operator.isUnderDevelopment -> c.warningSoft
                                        !sim.operator.isSupportedForCheck -> c.surfaceMuted
                                        else -> c.mintSoft
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.SimCard,
                                contentDescription = null,
                                tint = when {
                                    sim.operator.isUnderDevelopment -> c.warning
                                    !sim.operator.isSupportedForCheck -> c.inkSecondary
                                    else -> c.mintOnSoft
                                },
                                modifier = Modifier.size(17.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "SIM ${sim.slotIndex} · ${sim.operator.shortLabel}",
                                    style = t.body3,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val resolvedExp = sim.compactExpiryDate
                            val subtitle = when {
                                sim.operator.isUnderDevelopment -> stringResource(R.string.sim_balance_airtel_badge)
                                sim.status == SimBalanceStatus.LOGIN_REQUIRED -> stringResource(
                                    R.string.sim_balance_sign_in_provider_cta,
                                    sim.operator.onlineProviderLabel.ifBlank { sim.operator.displayName }
                                )
                                !resolvedExp.isNullOrBlank() -> stringResource(R.string.sim_balance_expiry_format, resolvedExp)
                                !sim.accountMsisdn.isNullOrBlank() -> sim.accountMsisdn
                                !sim.errorMessage.isNullOrBlank() -> sim.errorMessage
                                else -> sim.activeModeLabel.ifBlank { sim.carrierLabel }
                            }
                            Text(
                                text = subtitle,
                                style = t.caption5,
                                color = if (!sim.errorMessage.isNullOrBlank() &&
                                    !sim.operator.isUnderDevelopment &&
                                    sim.status != SimBalanceStatus.LOGIN_REQUIRED
                                ) {
                                    c.destructive
                                } else {
                                    c.inkSecondary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        SimBalanceBadgePill(
                            state = sim,
                            onClick = { onOpenSimDetail(sim.storageKey) },
                            testTag = "calling_accounts_sim_pill_${sim.slotIndex}"
                        )

                        if (sim.operator.isSupportedForCheck && !sim.operator.isUnderDevelopment) {
                            IconButton(
                                onClick = { onRefreshSim(sim.storageKey) },
                                enabled = sim.status != SimBalanceStatus.CHECKING,
                                modifier = Modifier
                                    .size(48.dp)
                                    .pressScale()
                                    .testTag("calling_accounts_sim_refresh_${sim.slotIndex}")
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.ArrowsClockwise,
                                    contentDescription = stringResource(R.string.sim_balance_refresh),
                                    tint = c.mintOnSoft,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (!sim.dataPack.isNullOrBlank() || !sim.formattedMinutes.isNullOrBlank() || !sim.formattedSms.isNullOrBlank()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            sim.dataPack?.takeIf { it.isNotBlank() }?.let { data ->
                                Surface(
                                    shape = CircleShape,
                                    color = c.surfaceMuted,
                                    border = BorderStroke(1.dp, c.outline)
                                ) {
                                    Text(
                                        text = data,
                                        style = t.monoCaption,
                                        color = c.inkSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            sim.formattedMinutes?.let { mins ->
                                Surface(
                                    shape = CircleShape,
                                    color = c.surfaceMuted,
                                    border = BorderStroke(1.dp, c.outline)
                                ) {
                                    Text(
                                        text = mins,
                                        style = t.monoCaption,
                                        color = c.inkSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            sim.formattedSms?.let { sms ->
                                Surface(
                                    shape = CircleShape,
                                    color = c.surfaceMuted,
                                    border = BorderStroke(1.dp, c.outline)
                                ) {
                                    Text(
                                        text = sms,
                                        style = t.monoCaption,
                                        color = c.inkSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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

/**
 * Full detail & refresh modal shown when tapping any SIM row in the Dialer popup or Calling Accounts.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimBalanceDetailDialog(
    state: SimBalanceUiState,
    onRefreshNow: () -> Unit,
    onDismiss: () -> Unit,
    onSignIn: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onSelectMode: (SimBalanceMode) -> Unit = {},
    onCheckViaUssdFallback: () -> Unit = {},
    isAirtelAccessibilityEnabled: Boolean = false
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    var showRawOutput by remember(state.storageKey) { mutableStateOf(false) }

    val formattedTime = remember(state.lastUpdatedMillis) {
        if (state.lastUpdatedMillis > 0L) {
            runCatching {
                SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(state.lastUpdatedMillis))
            }.getOrNull()
        } else {
            null
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sim_balance_detail_dialog"),
            shape = RoundedCornerShape(AppRadius.xxl),
            color = c.surface,
            border = BorderStroke(1.dp, c.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.s200)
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
                            text = "SIM ${state.slotIndex} · ${state.operator.displayName}",
                            style = t.heading6,
                            color = c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val autoDetectedLabel = stringResource(R.string.sim_balance_auto_detected)
                        val headerSubtitle = buildList {
                            if (state.operator.isSupportedForCheck) {
                                add(autoDetectedLabel)
                            }
                            state.activeModeLabel.takeIf { it.isNotBlank() }?.let { add(it) }
                            state.accountMsisdn?.takeIf { it.isNotBlank() }?.let { add(it) }
                            if (!state.operator.isSupportedForCheck ||
                                (state.activeModeLabel.isBlank() && state.accountMsisdn.isNullOrBlank())
                            ) {
                                state.carrierLabel.takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }.distinct().joinToString(" • ")
                        Text(
                            text = headerSubtitle,
                            style = t.caption5,
                            color = c.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("sim_balance_detail_close")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.X,
                            contentDescription = stringResource(R.string.action_close),
                            tint = c.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (state.operator.isUnderDevelopment) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.warningSoft,
                        border = BorderStroke(1.dp, c.warning.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.s100),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            SimAirtelUnderDevelopmentPill(compact = false)
                            Text(
                                text = stringResource(R.string.sim_balance_airtel_desc, state.operator.displayName),
                                style = t.caption5,
                                color = c.inkPrimary
                            )
                        }
                    }
                } else if (!state.operator.isSupportedForCheck) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sim_balance_detail_unsupported"),
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.s100),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = c.surface,
                                border = BorderStroke(1.dp, c.outline)
                            ) {
                                Text(
                                    text = stringResource(R.string.sim_balance_unsupported_badge),
                                    style = t.monoCaption,
                                    color = c.inkSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.sim_balance_unsupported_desc),
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                        }
                    }
                } else if (state.isOnlineApiMode && !state.isSignedIn && !state.hasBalance) {
                    val providerLabel = state.operator.onlineProviderLabel.ifBlank { state.operator.displayName }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.s100),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.sim_auth_login_required_desc,
                                    providerLabel
                                ),
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                            state.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                                Text(
                                    text = err,
                                    style = t.caption5,
                                    color = c.destructive
                                )
                            }
                            Button(
                                onClick = onSignIn,
                                shape = RoundedCornerShape(AppRadius.xl),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = c.mint,
                                    contentColor = c.onAccent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .pressScale()
                                    .testTag("sim_balance_detail_sign_in")
                            ) {
                                Text(
                                    text = stringResource(R.string.sim_balance_sign_in_provider_cta, providerLabel),
                                    style = t.buttonSm
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.s100),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.sim_balance_main_label),
                                        style = t.caption5,
                                        color = c.inkSecondary
                                    )
                                    Text(
                                        text = when {
                                            state.status == SimBalanceStatus.CHECKING && !state.hasBalance ->
                                                stringResource(R.string.sim_balance_checking)
                                            state.hasBalance -> state.formattedBalance.orEmpty()
                                            else -> "--"
                                        },
                                        style = t.heading4,
                                        color = c.inkPrimary,
                                        modifier = Modifier.testTag("sim_balance_detail_main_value")
                                    )
                                    val subLine = buildList {
                                        state.extraSummary?.takeIf { it.isNotBlank() }?.let { add(it) }
                                        formattedTime?.let { add("Updated $it") }
                                    }.joinToString(" • ")
                                    if (subLine.isNotEmpty()) {
                                        Text(
                                            text = subLine,
                                            style = t.caption5,
                                            color = c.inkSecondary
                                        )
                                    }
                                }

                                if (state.isOnlineApiMode && !state.isSignedIn) {
                                    Button(
                                        onClick = onSignIn,
                                        shape = RoundedCornerShape(AppRadius.lg),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = c.mint,
                                            contentColor = c.onAccent
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .pressScale()
                                            .testTag("sim_balance_detail_sign_in")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.sim_balance_sign_in_short),
                                            style = t.buttonSm
                                        )
                                    }
                                } else if (state.operator.isSupportedForCheck) {
                                    Button(
                                        onClick = onRefreshNow,
                                        enabled = state.status != SimBalanceStatus.CHECKING,
                                        shape = RoundedCornerShape(AppRadius.lg),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = c.mint,
                                            contentColor = c.onAccent
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .pressScale()
                                            .testTag("sim_balance_detail_refresh")
                                    ) {
                                        if (state.status == SimBalanceStatus.CHECKING) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 2.dp,
                                                color = c.onAccent
                                            )
                                        } else {
                                            Icon(
                                                imageVector = PhosphorIcons.ArrowsClockwise,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.mizu_balance_refresh_cta),
                                            style = t.buttonSm
                                        )
                                    }
                                }
                            }

                            val showFullMetricsGrid = state.isOnlineApiMode ||
                                !state.dataPack.isNullOrBlank() ||
                                !state.formattedMinutes.isNullOrBlank() ||
                                !state.formattedSms.isNullOrBlank() ||
                                !state.resolvedExpiryDate.isNullOrBlank()

                            if (showFullMetricsGrid) {
                                HorizontalDivider(color = c.outline)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SimBalanceMetricTile(
                                            label = stringResource(R.string.sim_balance_internet_label),
                                            value = state.dataPack?.takeIf { it.isNotBlank() } ?: "—",
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("sim_balance_metric_internet")
                                        )
                                        SimBalanceMetricTile(
                                            label = stringResource(R.string.sim_balance_minutes_label),
                                            value = state.formattedMinutes ?: "—",
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("sim_balance_metric_minutes")
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SimBalanceMetricTile(
                                            label = stringResource(R.string.sim_balance_sms_label),
                                            value = state.formattedSms ?: "—",
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("sim_balance_metric_sms")
                                        )
                                        SimBalanceMetricTile(
                                            label = stringResource(R.string.sim_balance_expiry_label),
                                            value = state.resolvedExpiryDate?.takeIf { it.isNotBlank() } ?: "—",
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("sim_balance_metric_expiry")
                                        )
                                    }
                                }
                            }

                            state.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                                Text(
                                    text = err,
                                    style = t.caption5,
                                    color = c.destructive
                                )
                            }

                            if (state.isOnlineApiMode && state.canFallbackToUssd && state.operator.supportsOfflineUssd) {
                                SimBalanceUssdFallbackBox(
                                    ussdCode = state.operator.balanceUssd,
                                    enabled = state.status != SimBalanceStatus.CHECKING,
                                    onCheckViaUssd = onCheckViaUssdFallback
                                )
                            }
                        }
                    }

                    // Active packs breakdown (e.g. Banglalink MyBL individual internet/voice/SMS packs)
                    if (state.packs.isNotEmpty()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sim_balance_detail_packs"),
                            shape = RoundedCornerShape(AppRadius.lg),
                            color = c.surfaceMuted,
                            border = BorderStroke(1.dp, c.outline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.sim_balance_packs_title),
                                    style = t.caption3,
                                    color = c.inkSecondary
                                )
                                state.packs.forEachIndexed { idx, pack ->
                                    if (idx > 0) {
                                        HorizontalDivider(color = c.outline.copy(alpha = 0.6f))
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = pack.title,
                                                style = t.caption3,
                                                color = c.inkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val packMeta = buildList {
                                                pack.subtitle.takeIf { it.isNotBlank() }?.let { add(it) }
                                                pack.expiryText.takeIf { it.isNotBlank() }?.let { add(it) }
                                            }.joinToString(" • ")
                                            if (packMeta.isNotBlank()) {
                                                Text(
                                                    text = packMeta,
                                                    style = t.caption5,
                                                    color = c.inkSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = pack.amountText,
                                            style = t.monoCaption,
                                            color = c.mintOnSoft
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Account management row for online-authenticated SIMs
                    if (state.isOnlineApiMode && state.isSignedIn) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onSignIn,
                                shape = RoundedCornerShape(AppRadius.lg),
                                border = BorderStroke(1.dp, c.outline),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("sim_balance_switch_number")
                            ) {
                                Text(
                                    text = stringResource(R.string.sim_balance_switch_number),
                                    style = t.caption3,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = onSignOut,
                                shape = RoundedCornerShape(AppRadius.lg),
                                border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.4f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("sim_balance_sign_out")
                            ) {
                                Text(
                                    text = stringResource(R.string.sim_balance_sign_out),
                                    style = t.caption3,
                                    color = c.destructive,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (state.rawResponse.isNotBlank()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadius.lg))
                                .clickable { showRawOutput = !showRawOutput },
                            shape = RoundedCornerShape(AppRadius.lg),
                            color = c.surfaceMuted,
                            border = BorderStroke(1.dp, c.outline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.sim_balance_raw_output_title),
                                        style = t.caption3,
                                        color = c.inkSecondary
                                    )
                                    Icon(
                                        imageVector = if (showRawOutput) PhosphorIcons.CaretUp else PhosphorIcons.CaretDown,
                                        contentDescription = null,
                                        tint = c.inkSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                AnimatedVisibility(visible = showRawOutput) {
                                    Text(
                                        text = state.rawResponse,
                                        style = t.monoCaption,
                                        color = c.inkPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = state.operator.showsModeToggleRow) {
                    SimBalanceModeToggleRow(
                        operator = state.operator,
                        selectedMode = state.operator.effectiveMode(state.balanceMode),
                        onSelectMode = onSelectMode,
                        slotTagPrefix = "sim_detail"
                    )
                }

                if (SimBalancePolicy.usesInteractiveAccessibilityUssd(state.operator, state.balanceMode)) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sim_detail_airtel_accessibility_note"),
                        shape = RoundedCornerShape(AppRadius.lg),
                        color = if (isAirtelAccessibilityEnabled) c.mintSoft else c.surfaceMuted,
                        border = BorderStroke(
                            1.dp,
                            if (isAirtelAccessibilityEnabled) c.mint.copy(alpha = 0.35f) else c.outline
                        )
                    ) {
                        Text(
                            text = stringResource(
                                if (isAirtelAccessibilityEnabled) {
                                    R.string.ussd_helper_active_note
                                } else {
                                    R.string.ussd_helper_needed_note
                                },
                                state.operator.balanceUssd.ifBlank { "*1#" }
                            ),
                            style = t.caption5,
                            color = if (isAirtelAccessibilityEnabled) c.mintOnSoft else c.inkSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SimBalanceModeToggleRow(
    operator: BdSimOperator,
    selectedMode: SimBalanceMode,
    onSelectMode: (SimBalanceMode) -> Unit,
    slotTagPrefix: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val onlineProvider = operator.onlineProviderLabel.ifBlank { operator.shortLabel }
    val onlineAvailable = operator.supportsOnlineApi
    val effectiveSelected = operator.effectiveMode(selectedMode)
    val onlineAuthSub = when {
        !onlineAvailable -> stringResource(R.string.sim_balance_mode_unavailable)
        operator.onlineCheckMethod == SimBalanceCheckMethod.TELETALK_API ->
            stringResource(R.string.sim_balance_mode_auth_password)
        else -> stringResource(R.string.sim_balance_mode_auth_otp)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .testTag("${slotTagPrefix}_mode_toggle"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.sim_balance_mode_label),
            style = t.caption5,
            color = c.inkSecondary
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(AppRadius.xl),
            color = c.surface,
            border = BorderStroke(1.dp, c.outline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SimBalanceModeOptionChip(
                    title = stringResource(R.string.sim_balance_mode_offline),
                    subtitle = operator.balanceUssd,
                    selected = effectiveSelected == SimBalanceMode.OFFLINE_USSD,
                    enabled = true,
                    onClick = { onSelectMode(SimBalanceMode.OFFLINE_USSD) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${slotTagPrefix}_mode_offline")
                )
                SimBalanceModeOptionChip(
                    title = stringResource(R.string.sim_balance_mode_online_format, onlineProvider),
                    subtitle = onlineAuthSub,
                    selected = onlineAvailable && effectiveSelected == SimBalanceMode.ONLINE_API,
                    enabled = onlineAvailable,
                    onClick = {
                        if (onlineAvailable) {
                            onSelectMode(SimBalanceMode.ONLINE_API)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${slotTagPrefix}_mode_online")
                )
            }
        }
    }
}

@Composable
private fun SimBalanceModeOptionChip(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val bgColor = when {
        !enabled -> c.surfaceMuted.copy(alpha = 0.55f)
        selected -> c.mintSoft
        else -> c.surfaceMuted
    }
    val borderStroke = when {
        !enabled -> BorderStroke(1.dp, c.outline.copy(alpha = 0.35f))
        selected -> BorderStroke(1.5.dp, c.mint)
        else -> BorderStroke(1.dp, c.outline.copy(alpha = 0.5f))
    }
    val titleColor = when {
        !enabled -> c.inkSecondary.copy(alpha = 0.55f)
        selected -> c.mintOnSoft
        else -> c.inkPrimary
    }
    val subtitleColor = when {
        !enabled -> c.inkSecondary.copy(alpha = 0.50f)
        selected -> c.mintOnSoft.copy(alpha = 0.85f)
        else -> c.inkSecondary
    }
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(AppRadius.lg))
            .then(if (enabled) Modifier.pressScale() else Modifier)
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(AppRadius.lg),
        color = bgColor,
        border = borderStroke
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                style = t.caption3,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = t.monoCaption,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SimBalanceUssdFallbackBox(
    ussdCode: String,
    enabled: Boolean,
    onCheckViaUssd: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.lg),
        color = c.warningSoft,
        border = BorderStroke(1.dp, c.warning.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.sim_balance_ussd_fallback_hint),
                style = t.caption5,
                color = c.inkPrimary
            )
            OutlinedButton(
                onClick = onCheckViaUssd,
                enabled = enabled,
                shape = RoundedCornerShape(AppRadius.lg),
                border = BorderStroke(1.dp, c.warning.copy(alpha = 0.6f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pressScale()
                    .testTag("sim_balance_detail_ussd_fallback")
            ) {
                Text(
                    text = stringResource(R.string.sim_balance_ussd_fallback_cta, ussdCode),
                    style = t.buttonSm,
                    color = c.warning
                )
            }
        }
    }
}

@Composable
private fun SimBalanceMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AppRadius.lg),
        color = c.surface,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = t.caption5,
                color = c.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = t.monoCaption,
                color = c.inkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Prominent in-app disclosure & onboarding modal shown before opening Android Accessibility
 * Settings for Airtel Offline (`*1#`) balance capture.
 */
@Composable
fun AirtelAccessibilityConsentDialog(
    slotIndex: Int,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfoSettings: () -> Unit,
    onDismiss: () -> Unit,
    operator: BdSimOperator = BdSimOperator.AIRTEL,
    showRestrictedSettingsTip: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val ussdCode = operator.balanceUssd.ifBlank { "*1#" }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("airtel_accessibility_consent_dialog"),
            shape = RoundedCornerShape(AppRadius.xxl),
            color = c.surface,
            border = BorderStroke(1.dp, c.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.s200)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(c.mintSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.SimCard,
                            contentDescription = null,
                            tint = c.mintOnSoft,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.ussd_consent_title, operator.displayName, ussdCode),
                            style = t.heading6,
                            color = c.inkPrimary
                        )
                        Text(
                            text = stringResource(R.string.ussd_consent_subtitle_format, slotIndex, operator.displayName, ussdCode),
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.ussd_consent_body, operator.displayName, ussdCode),
                    style = t.caption4,
                    color = c.inkPrimary
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AppRadius.lg),
                    color = c.surfaceMuted,
                    border = BorderStroke(1.dp, c.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "• ${stringResource(R.string.airtel_consent_privacy_bullet_1)}",
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                        Text(
                            text = "• ${stringResource(R.string.airtel_consent_privacy_bullet_2)}",
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                    }
                }

                if (showRestrictedSettingsTip) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("airtel_consent_restricted_tip"),
                        shape = RoundedCornerShape(AppRadius.lg),
                        color = c.warningSoft,
                        border = BorderStroke(1.dp, c.warning.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.airtel_consent_restricted_title),
                                style = t.caption3,
                                color = c.inkPrimary
                            )
                            Text(
                                text = stringResource(R.string.airtel_consent_restricted_body),
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                            OutlinedButton(
                                onClick = onOpenAppInfoSettings,
                                shape = RoundedCornerShape(AppRadius.lg),
                                border = BorderStroke(1.dp, c.warning.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .pressScale()
                                    .testTag("airtel_consent_open_app_info")
                            ) {
                                Text(
                                    text = stringResource(R.string.airtel_consent_open_app_info),
                                    style = t.buttonSm,
                                    color = c.inkPrimary
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                ) {
                    Button(
                        onClick = onOpenAccessibilitySettings,
                        shape = RoundedCornerShape(AppRadius.xl),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("airtel_consent_open_accessibility")
                    ) {
                        Text(
                            text = stringResource(R.string.airtel_consent_open_accessibility),
                            style = t.buttonSm
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("airtel_consent_cancel")
                    ) {
                        Text(
                            text = stringResource(R.string.sim_balance_opt_in_no),
                            style = t.buttonSm,
                            color = c.inkSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SimChangeDetectorTopBanner(
    prompt: PendingSimChangePrompt,
    onAcceptYes: () -> Unit,
    onDeclineNo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val bannerText = if (prompt.newSims.size <= 1) {
        stringResource(R.string.sim_change_banner_message_single, prompt.headlineSimNames)
    } else {
        stringResource(R.string.sim_change_banner_message_multi, prompt.headlineSimNames)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = AppSpacing.s200,
                end = AppSpacing.s200,
                top = AppSpacing.s75
            )
            .testTag("sim_change_detector_banner"),
        shape = RoundedCornerShape(AppRadius.lg),
        color = c.surfaceMuted,
        border = BorderStroke(1.dp, c.mint.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppSpacing.s100,
                    end = AppSpacing.s75,
                    top = AppSpacing.s50,
                    bottom = AppSpacing.s50
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            Icon(
                imageVector = PhosphorIcons.SimCard,
                contentDescription = null,
                tint = c.mintOnSoft,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = bannerText,
                style = t.body4,
                color = c.inkPrimary,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp)
                    .pressScale()
                    .clickable(onClick = onDeclineNo)
                    .testTag("sim_change_banner_no"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline)
                ) {
                    Text(
                        text = stringResource(R.string.sim_change_banner_no),
                        style = t.buttonSm,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(
                            horizontal = AppSpacing.s100,
                            vertical = 6.dp
                        )
                    )
                }
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp)
                    .pressScale()
                    .clickable(onClick = onAcceptYes)
                    .testTag("sim_change_banner_yes"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = c.mint
                ) {
                    Text(
                        text = stringResource(R.string.sim_change_banner_yes),
                        style = t.buttonSm,
                        color = c.onAccent,
                        modifier = Modifier.padding(
                            horizontal = AppSpacing.s100,
                            vertical = 6.dp
                        )
                    )
                }
            }
        }
    }
}
