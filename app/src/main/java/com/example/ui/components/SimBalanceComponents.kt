package com.example.ui.components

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
import com.example.R
import com.example.simbalance.BdSimOperator
import com.example.simbalance.SimBalancePolicy
import com.example.simbalance.SimBalanceStatus
import com.example.simbalance.SimBalanceUiState
import com.example.telecom.TelecomSimInfo
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale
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
    modifier: Modifier = Modifier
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
        SimBalanceStatus.WAITING_FOR_SMS -> {
            label = state.formattedBalance ?: stringResource(R.string.sim_balance_waiting_sms)
            bgColor = c.warningSoft
            fgColor = c.warning
            borderColor = c.warning.copy(alpha = 0.42f)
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
            label = when {
                !state.operator.isSupportedForCheck -> state.operator.shortLabel
                state.hasBalance -> state.formattedBalance.orEmpty()
                else -> stringResource(R.string.sim_balance_tap_to_check)
            }
            bgColor = if (state.hasBalance) c.mintSoft else c.surfaceMuted
            fgColor = if (state.hasBalance) c.mintOnSoft else c.inkPrimary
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
 * Step 2: Per-SIM (SIM 1, SIM 2, SIM 3) Bangladeshi operator selector shown before any SMS/USSD prompt.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimOperatorPickerDialog(
    activeSims: List<TelecomSimInfo>,
    draftOperators: Map<String, BdSimOperator>,
    onSelectOperator: (storageKey: String, operator: BdSimOperator) -> Unit,
    onSaveAndContinue: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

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

                if (activeSims.isEmpty()) {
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
                    activeSims.forEach { sim ->
                        val key = SimBalancePolicy.storageKey(sim)
                        val selectedOp = draftOperators[key]
                            ?: BdSimOperator.detect(sim.carrierName, sim.displayName)
                        val carrierDesc = sim.carrierName.ifBlank { sim.displayName }.ifBlank { "SIM ${sim.slotIndex}" }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sim_operator_picker_slot_${sim.slotIndex}"),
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
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = c.mintSoft,
                                        border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
                                    ) {
                                        Text(
                                            text = "SIM ${sim.slotIndex}",
                                            style = t.monoCaption,
                                            color = c.mintOnSoft,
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
                                    if (selectedOp.isUnderDevelopment) {
                                        SimAirtelUnderDevelopmentPill(compact = true)
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    BdSimOperator.selectableOptions.forEach { option ->
                                        val isSelected = selectedOp == option
                                        val chipBg = when {
                                            isSelected && option.isUnderDevelopment -> c.warningSoft
                                            isSelected -> c.mintSoft
                                            else -> c.surface
                                        }
                                        val chipBorder = when {
                                            isSelected && option.isUnderDevelopment -> c.warning.copy(alpha = 0.65f)
                                            isSelected -> c.mint
                                            else -> c.outline
                                        }
                                        val chipFg = when {
                                            isSelected && option.isUnderDevelopment -> c.warning
                                            isSelected -> c.mintOnSoft
                                            else -> c.inkSecondary
                                        }
                                        Surface(
                                            modifier = Modifier
                                                .heightIn(min = 38.dp)
                                                .clip(CircleShape)
                                                .pressScale()
                                                .clickable { onSelectOperator(key, option) }
                                                .testTag("sim_op_chip_${sim.slotIndex}_${option.name}"),
                                            shape = CircleShape,
                                            color = chipBg,
                                            border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, chipBorder)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = PhosphorIcons.Check,
                                                        contentDescription = null,
                                                        tint = chipFg,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                }
                                                Text(
                                                    text = option.shortLabel,
                                                    style = t.caption3,
                                                    color = chipFg
                                                )
                                            }
                                        }
                                    }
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
 * Step 3 (Banglalink only): Explicit explanation & consent popup before asking Android SMS permission.
 */
@Composable
fun BanglalinkSmsConsentDialog(
    onAgreeAllowSms: () -> Unit,
    onContinueWithoutSms: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sim_bl_sms_consent_dialog"),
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
                            imageVector = PhosphorIcons.ChatCircleText,
                            contentDescription = null,
                            tint = c.mintOnSoft,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.sim_bl_sms_consent_title),
                        style = t.heading6,
                        color = c.inkPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = stringResource(R.string.sim_bl_sms_consent_body),
                    style = t.body6,
                    color = c.inkSecondary
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                ) {
                    Button(
                        onClick = onAgreeAllowSms,
                        shape = RoundedCornerShape(AppRadius.xl),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("sim_bl_sms_agree_button")
                    ) {
                        Text(
                            text = stringResource(R.string.sim_bl_sms_consent_agree),
                            style = t.buttonSm
                        )
                    }
                    OutlinedButton(
                        onClick = onContinueWithoutSms,
                        shape = RoundedCornerShape(AppRadius.xl),
                        border = BorderStroke(1.dp, c.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("sim_bl_sms_skip_button")
                    ) {
                        Text(
                            text = stringResource(R.string.sim_bl_sms_consent_skip),
                            style = t.buttonSm,
                            color = c.inkPrimary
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
                                    if (sim.operator.isUnderDevelopment) c.warningSoft else c.mintSoft
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.SimCard,
                                contentDescription = null,
                                tint = if (sim.operator.isUnderDevelopment) c.warning else c.mintOnSoft,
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
                            val subtitle = when {
                                sim.operator.isUnderDevelopment -> stringResource(R.string.sim_balance_airtel_badge)
                                !sim.expiryDate.isNullOrBlank() -> stringResource(R.string.sim_balance_expiry_format, sim.expiryDate)
                                !sim.errorMessage.isNullOrBlank() -> sim.errorMessage
                                else -> sim.carrierLabel
                            }
                            Text(
                                text = subtitle,
                                style = t.caption5,
                                color = if (!sim.errorMessage.isNullOrBlank() && !sim.operator.isUnderDevelopment) {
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

                    if (!sim.minutes.isNullOrBlank() || !sim.dataPack.isNullOrBlank()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            sim.minutes?.takeIf { it.isNotBlank() }?.let { mins ->
                                Surface(
                                    shape = CircleShape,
                                    color = c.surfaceMuted,
                                    border = BorderStroke(1.dp, c.outline)
                                ) {
                                    Text(
                                        text = "$mins min",
                                        style = t.monoCaption,
                                        color = c.inkSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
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
    hasBanglalinkSmsPermission: Boolean,
    onRefreshNow: () -> Unit,
    onSelectOperator: (BdSimOperator) -> Unit,
    onRequestBanglalinkSmsConsent: () -> Unit,
    onDismiss: () -> Unit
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
                        Text(
                            text = state.carrierLabel,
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
                                text = stringResource(R.string.sim_balance_airtel_desc),
                                style = t.caption5,
                                color = c.inkPrimary
                            )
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
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when {
                                            state.status == SimBalanceStatus.CHECKING ->
                                                stringResource(R.string.sim_balance_checking)
                                            state.hasBalance -> state.formattedBalance.orEmpty()
                                            state.status == SimBalanceStatus.WAITING_FOR_SMS ->
                                                stringResource(R.string.sim_balance_waiting_sms)
                                            else -> "--"
                                        },
                                        style = t.heading4,
                                        color = c.inkPrimary
                                    )
                                    val subLine = buildList {
                                        state.expiryDate?.takeIf { it.isNotBlank() }?.let {
                                            add(stringResource(R.string.sim_balance_expiry_format, it))
                                        }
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

                                if (state.operator.isSupportedForCheck) {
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

                            if (!state.minutes.isNullOrBlank() || !state.dataPack.isNullOrBlank()) {
                                HorizontalDivider(color = c.outline)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                                ) {
                                    state.minutes?.takeIf { it.isNotBlank() }?.let { mins ->
                                        Text(
                                            text = "Minutes: $mins min",
                                            style = t.monoCaption,
                                            color = c.inkPrimary
                                        )
                                    }
                                    state.dataPack?.takeIf { it.isNotBlank() }?.let { data ->
                                        Text(
                                            text = "Data: $data",
                                            style = t.monoCaption,
                                            color = c.inkPrimary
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
                        }
                    }

                    if (state.operator == BdSimOperator.BANGLALINK && !hasBanglalinkSmsPermission) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadius.lg))
                                .pressScale()
                                .clickable(onClick = onRequestBanglalinkSmsConsent)
                                .testTag("sim_balance_detail_bl_sms_cta"),
                            shape = RoundedCornerShape(AppRadius.lg),
                            color = c.mintSoft,
                            border = BorderStroke(1.dp, c.mint.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.ChatCircleText,
                                    contentDescription = null,
                                    tint = c.mintOnSoft,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Enable automatic Banglalink SMS balance reading",
                                    style = t.caption3,
                                    color = c.mintOnSoft,
                                    modifier = Modifier.weight(1f)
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

                // Inline operator switcher
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.sim_balance_change_operator),
                        style = t.caption4,
                        color = c.inkSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BdSimOperator.selectableOptions.forEach { option ->
                            val isSelected = state.operator == option
                            val bg = when {
                                isSelected && option.isUnderDevelopment -> c.warningSoft
                                isSelected -> c.mintSoft
                                else -> c.surfaceMuted
                            }
                            val fg = when {
                                isSelected && option.isUnderDevelopment -> c.warning
                                isSelected -> c.mintOnSoft
                                else -> c.inkSecondary
                            }
                            Surface(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .pressScale()
                                    .clickable { onSelectOperator(option) }
                                    .testTag("sim_detail_op_${option.name}"),
                                shape = CircleShape,
                                color = bg,
                                border = BorderStroke(1.dp, if (isSelected) fg.copy(alpha = 0.65f) else c.outline)
                            ) {
                                Text(
                                    text = option.shortLabel,
                                    style = t.caption3,
                                    color = fg,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
