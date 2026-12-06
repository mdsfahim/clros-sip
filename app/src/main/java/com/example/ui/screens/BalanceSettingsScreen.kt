package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.simbalance.SimBalanceUiState
import com.example.sip.AppCallingMode
import com.example.ui.components.CallingAccountsSimBalanceSection
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale
import com.example.util.DeviceCapabilities

/**
 * Dedicated Balance settings screen launched from Settings -> Balance.
 * Groups Universal SIP balance and SIM card balance toggles + per-SIM carrier options.
 */
@Composable
fun BalanceSettingsScreen(
    callingMode: AppCallingMode,
    sipFeatureEnabled: Boolean,
    universalSipBalanceEnabled: Boolean,
    simBalanceEnabled: Boolean,
    simBalanceStates: List<SimBalanceUiState>,
    onBack: () -> Unit,
    onToggleUniversalSipBalance: (Boolean) -> Unit,
    onToggleSimBalance: (Boolean) -> Unit,
    onOpenSimOperatorPicker: () -> Unit,
    onRefreshSimBalance: (String) -> Unit,
    onOpenSimBalanceDetail: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val cardRadius = AppRadius.xxl
    val nestedIconRadius = AppRadius.nested(cardRadius, metrics.cardPaddingHorizontal)
    val context = LocalContext.current
    val hasTelephony = remember(context) { DeviceCapabilities.hasCellularTelephony(context) }
    val isDefaultMode = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("balance_settings_screen"),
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
                    .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s100),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .pressScale()
                        .testTag("balance_settings_back_button")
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
                    text = stringResource(R.string.settings_balance_title),
                    style = t.heading6,
                    color = c.inkPrimary
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                if (sipFeatureEnabled) {
                    Text(
                        text = stringResource(R.string.balance_settings_sip_section),
                        style = t.caption3,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s50)
                    )

                    // Universal SIP balance toggle card
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(cardRadius))
                            .pressScale()
                            .toggleable(
                                value = universalSipBalanceEnabled,
                                role = Role.Switch,
                                onValueChange = onToggleUniversalSipBalance
                            )
                            .testTag("settings_universal_sip_balance_row"),
                        shape = RoundedCornerShape(cardRadius),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .padding(
                                    horizontal = metrics.cardPaddingHorizontal,
                                    vertical = metrics.cardPaddingVertical
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(nestedIconRadius))
                                    .background(if (universalSipBalanceEnabled) c.mintSoft else c.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Globe,
                                    contentDescription = null,
                                    tint = if (universalSipBalanceEnabled) c.mintOnSoft else c.inkSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s100))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_universal_sip_balance_title),
                                    style = t.body3,
                                    color = c.inkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.settings_universal_sip_balance_desc),
                                    style = t.caption5,
                                    color = c.inkSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s75))
                            Switch(
                                checked = universalSipBalanceEnabled,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = c.onAccent,
                                    checkedTrackColor = c.mint,
                                    uncheckedThumbColor = c.inkSecondary,
                                    uncheckedTrackColor = c.surfaceMuted,
                                    uncheckedBorderColor = c.outline
                                ),
                                modifier = Modifier.testTag("settings_universal_sip_balance_switch")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.s50))
                }

                Text(
                    text = stringResource(R.string.balance_settings_sim_section),
                    style = t.caption3,
                    color = c.inkSecondary,
                    modifier = Modifier.padding(horizontal = AppSpacing.s50)
                )

                if (isDefaultMode) {
                    // SIM card balance toggle card (greyed out if device has no SIM/telephony hardware)
                    val simRowActive = hasTelephony && simBalanceEnabled
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(cardRadius))
                            .then(
                                if (hasTelephony) {
                                    Modifier
                                        .pressScale()
                                        .toggleable(
                                            value = simBalanceEnabled,
                                            role = Role.Switch,
                                            onValueChange = onToggleSimBalance
                                        )
                                } else {
                                    Modifier
                                }
                            )
                            .semantics { if (!hasTelephony) disabled() }
                            .testTag("settings_sim_balance_row"),
                        shape = RoundedCornerShape(cardRadius),
                        color = if (hasTelephony) c.surface else c.surfaceMuted.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, if (hasTelephony) c.outline else c.outline.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .padding(
                                    horizontal = metrics.cardPaddingHorizontal,
                                    vertical = metrics.cardPaddingVertical
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(nestedIconRadius))
                                    .background(
                                        when {
                                            simRowActive -> c.mintSoft
                                            !hasTelephony -> c.surfaceMuted.copy(alpha = 0.7f)
                                            else -> c.surfaceMuted
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.SimCard,
                                    contentDescription = null,
                                    tint = when {
                                        simRowActive -> c.mintOnSoft
                                        !hasTelephony -> c.inkTertiary.copy(alpha = 0.6f)
                                        else -> c.inkSecondary
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s100))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_sim_balance_title),
                                    style = t.body3,
                                    color = if (hasTelephony) c.inkPrimary else c.inkTertiary
                                )
                                Text(
                                    text = if (hasTelephony) {
                                        stringResource(R.string.settings_sim_balance_desc)
                                    } else {
                                        stringResource(R.string.device_feature_requires_telephony)
                                    },
                                    style = t.caption5,
                                    color = if (hasTelephony) c.inkSecondary else c.inkTertiary
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s75))
                            Switch(
                                checked = simRowActive,
                                enabled = hasTelephony,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = c.onAccent,
                                    checkedTrackColor = c.mint,
                                    uncheckedThumbColor = c.inkSecondary,
                                    uncheckedTrackColor = c.surfaceMuted,
                                    uncheckedBorderColor = c.outline,
                                    disabledUncheckedThumbColor = c.inkTertiary.copy(alpha = 0.5f),
                                    disabledUncheckedTrackColor = c.surfaceMuted.copy(alpha = 0.5f),
                                    disabledUncheckedBorderColor = c.outline.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier.testTag("settings_sim_balance_switch")
                            )
                        }
                    }

                    AnimatedVisibility(visible = simRowActive) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            SettingsRowCard(
                                icon = PhosphorIcons.SlidersHorizontal,
                                iconBg = c.mintSoft,
                                iconTint = c.mintOnSoft,
                                title = stringResource(R.string.sim_operator_picker_title),
                                subtitle = stringResource(R.string.sim_operator_picker_subtitle),
                                onClick = onOpenSimOperatorPicker,
                                testTag = "settings_sim_operator_picker_row",
                                trailing = {
                                    Icon(
                                        imageVector = PhosphorIcons.CaretRight,
                                        contentDescription = null,
                                        tint = c.inkTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )

                            if (simBalanceStates.isNotEmpty()) {
                                CallingAccountsSimBalanceSection(
                                    simStates = simBalanceStates,
                                    onConfigureOperators = onOpenSimOperatorPicker,
                                    onRefreshSim = onRefreshSimBalance,
                                    onOpenSimDetail = onOpenSimBalanceDetail
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("balance_settings_sim_mode_note"),
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.SimCard,
                                contentDescription = null,
                                tint = c.inkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.balance_settings_sim_mode_note),
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}
