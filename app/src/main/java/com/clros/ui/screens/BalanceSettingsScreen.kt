package com.clros.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.clros.R
import com.clros.data.SipNotificationDisplayMode
import com.clros.simbalance.SimBalanceStatus
import com.clros.simbalance.SimBalanceUiState
import com.clros.sip.AppCallingMode
import com.clros.sip.BalanceRefreshRateLimiter
import com.clros.sip.MizuBalanceUiState
import com.clros.sip.SipAccountBillingUiState
import com.clros.sip.SipAccountConfig
import com.clros.sip.SipAccountRuntimeState
import com.clros.sip.SipBalanceConsent
import com.clros.sip.SipConnectionState
import com.clros.ui.components.MizuBalanceBadgePill
import com.clros.ui.components.SimBalanceBadgePill
import com.clros.ui.components.SipBalanceBadgePill
import kotlinx.coroutines.delay
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale
import com.clros.util.DeviceCapabilities

/**
 * Unified Balance hub launched from Settings -> Balance or the top SIP pill popup -> Balance.
 * Displays live SIM balances and SIP balances, with a top-right Settings icon leading to
 * [BalanceSettingsScreen] (Universal SIP balance toggle + SIM balance toggle & SIM setup).
 */
@Composable
fun BalanceOverviewScreen(
    callingMode: AppCallingMode,
    sipFeatureEnabled: Boolean,
    accounts: List<SipAccountConfig>,
    accountStates: List<SipAccountRuntimeState>,
    billingStates: Map<String, SipAccountBillingUiState>,
    universalSipBalanceEnabled: Boolean,
    mizuBalanceStates: Map<String, MizuBalanceUiState>,
    simBalanceEnabled: Boolean,
    simBalanceStates: List<SimBalanceUiState>,
    onBack: () -> Unit,
    onOpenBalanceSettings: () -> Unit,
    onRefreshSimBalance: (String) -> Unit,
    onOpenSimBalanceDetail: (String) -> Unit,
    onRetrySipBalance: (String) -> Unit,
    onOpenSipBalanceOptIn: (String) -> Unit,
    onOpenSipBalanceUnavailable: (String) -> Unit,
    onOpenMizuBalanceDialog: (String) -> Unit,
    refreshCooldownUntilByKey: Map<String, Long> = emptyMap(),
    onCooldownsExpired: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("balance_overview_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Top bar with Back, Balance title, and top-right Balance Settings icon button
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
                        .testTag("balance_overview_back_button")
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
                    text = stringResource(R.string.balance_hub_title),
                    style = t.heading6,
                    color = c.inkPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onOpenBalanceSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .pressScale()
                        .testTag("balance_hub_settings_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.GearSix,
                        contentDescription = stringResource(R.string.balance_hub_settings_cd),
                        tint = c.inkPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            BalanceOverviewContent(
                callingMode = callingMode,
                sipFeatureEnabled = sipFeatureEnabled,
                accounts = accounts,
                accountStates = accountStates,
                billingStates = billingStates,
                universalSipBalanceEnabled = universalSipBalanceEnabled,
                mizuBalanceStates = mizuBalanceStates,
                simBalanceEnabled = simBalanceEnabled,
                simBalanceStates = simBalanceStates,
                onOpenBalanceSettings = onOpenBalanceSettings,
                onRefreshSimBalance = onRefreshSimBalance,
                onOpenSimBalanceDetail = onOpenSimBalanceDetail,
                onRetrySipBalance = onRetrySipBalance,
                onOpenSipBalanceOptIn = onOpenSipBalanceOptIn,
                onOpenSipBalanceUnavailable = onOpenSipBalanceUnavailable,
                onOpenMizuBalanceDialog = onOpenMizuBalanceDialog,
                refreshCooldownUntilByKey = refreshCooldownUntilByKey,
                onCooldownsExpired = onCooldownsExpired,
                bottomContentPadding = AppSpacing.s200,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Shared scrollable SIM & SIP balance content rendered both inside [BalanceOverviewScreen]
 * and inline as the third pager tab when Bottom navigation mode is enabled.
 */
@Composable
fun BalanceOverviewContent(
    callingMode: AppCallingMode,
    sipFeatureEnabled: Boolean,
    accounts: List<SipAccountConfig>,
    accountStates: List<SipAccountRuntimeState>,
    billingStates: Map<String, SipAccountBillingUiState>,
    universalSipBalanceEnabled: Boolean,
    mizuBalanceStates: Map<String, MizuBalanceUiState>,
    simBalanceEnabled: Boolean,
    simBalanceStates: List<SimBalanceUiState>,
    onOpenBalanceSettings: () -> Unit,
    onRefreshSimBalance: (String) -> Unit,
    onOpenSimBalanceDetail: (String) -> Unit,
    onRetrySipBalance: (String) -> Unit,
    onOpenSipBalanceOptIn: (String) -> Unit,
    onOpenSipBalanceUnavailable: (String) -> Unit,
    onOpenMizuBalanceDialog: (String) -> Unit,
    refreshCooldownUntilByKey: Map<String, Long> = emptyMap(),
    onCooldownsExpired: () -> Unit = {},
    showInlineSettingsAction: Boolean = false,
    bottomContentPadding: Dp = AppSpacing.s200,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val cardRadius = AppRadius.xxl
    val isDefaultMode = callingMode == AppCallingMode.DEFAULT_DIALER_PLUS_SIP
    val stateById = remember(accountStates) { accountStates.associateBy { it.id } }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(refreshCooldownUntilByKey) {
        if (refreshCooldownUntilByKey.isEmpty()) return@LaunchedEffect
        while (true) {
            val current = System.currentTimeMillis()
            nowMs = current
            if (refreshCooldownUntilByKey.values.none { it > current }) {
                onCooldownsExpired()
                break
            }
            delay(1_000L)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = metrics.horizontalGutter,
                end = metrics.horizontalGutter,
                top = AppSpacing.s75,
                bottom = bottomContentPadding
            ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
    ) {
                // 1. SIM Balances section (+ inline Settings text action in Bottom nav mode)
                if (showInlineSettingsAction) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.balance_hub_sim_section),
                            style = t.caption3,
                            color = c.inkSecondary,
                            modifier = Modifier.padding(horizontal = AppSpacing.s50)
                        )
                        TextButton(
                            onClick = onOpenBalanceSettings,
                            contentPadding = PaddingValues(horizontal = AppSpacing.s100, vertical = 0.dp),
                            colors = ButtonDefaults.textButtonColors(contentColor = c.mintOnSoft),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .pressScale()
                                .testTag("inline_balance_settings_button")
                        ) {
                            Text(
                                text = stringResource(R.string.settings_title),
                                style = t.buttonSm,
                                color = c.mintOnSoft
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.balance_hub_sim_section),
                        style = t.caption3,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s50)
                    )
                }

                when {
                    !isDefaultMode -> {
                        BalanceInfoNoteCard(
                            icon = PhosphorIcons.SimCard,
                            message = stringResource(R.string.balance_settings_sim_mode_note),
                            testTag = "balance_hub_sim_mode_note"
                        )
                    }
                    !simBalanceEnabled -> {
                        BalanceInfoNoteCard(
                            icon = PhosphorIcons.SimCard,
                            message = stringResource(R.string.balance_hub_sim_disabled_note),
                            actionLabel = stringResource(R.string.balance_hub_open_settings_cta),
                            onAction = onOpenBalanceSettings,
                            testTag = "balance_hub_sim_disabled_card"
                        )
                    }
                    simBalanceStates.isEmpty() -> {
                        BalanceInfoNoteCard(
                            icon = PhosphorIcons.SimCard,
                            message = stringResource(R.string.balance_hub_sim_empty_note),
                            testTag = "balance_hub_sim_empty_card"
                        )
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                            simBalanceStates.forEach { sim ->
                                val simDotColor = when {
                                    sim.operator.isUnderDevelopment -> c.warning
                                    sim.status == SimBalanceStatus.ERROR ||
                                        sim.status == SimBalanceStatus.PERMISSION_REQUIRED -> c.destructive
                                    else -> c.mint
                                }
                                val compactExpiry = sim.compactExpiryDate
                                val subtitle = when {
                                    sim.operator.isUnderDevelopment -> stringResource(R.string.sim_balance_airtel_badge)
                                    !compactExpiry.isNullOrBlank() ->
                                        stringResource(R.string.sim_balance_expiry_format, compactExpiry)
                                    !sim.errorMessage.isNullOrBlank() -> sim.errorMessage
                                    else -> sim.carrierLabel
                                }
                                val simCooldownRemainingMs = (
                                    (refreshCooldownUntilByKey[BalanceRefreshRateLimiter.simKey(sim.storageKey)] ?: 0L) - nowMs
                                ).coerceAtLeast(0L)
                                val simInCooldown = simCooldownRemainingMs > 0L &&
                                    sim.status != SimBalanceStatus.CHECKING
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(cardRadius))
                                        .clickable { onOpenSimBalanceDetail(sim.storageKey) }
                                        .testTag("balance_hub_sim_card_${sim.slotIndex}"),
                                    shape = RoundedCornerShape(cardRadius),
                                    color = if (simInCooldown) c.surfaceMuted.copy(alpha = 0.55f) else c.surface,
                                    border = BorderStroke(1.dp, c.outline)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                horizontal = metrics.cardPaddingHorizontal,
                                                vertical = metrics.cardPaddingVertical
                                            ),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(simDotColor.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.SimCard,
                                                contentDescription = null,
                                                tint = simDotColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "SIM ${sim.slotIndex} • ${sim.operator.shortLabel}",
                                                style = t.body3,
                                                color = c.inkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = subtitle,
                                                style = t.caption5,
                                                color = c.inkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            AnimatedVisibility(visible = simInCooldown) {
                                                Text(
                                                    text = stringResource(
                                                        R.string.balance_hub_cooldown_format,
                                                        BalanceRefreshRateLimiter.formatCompactWait(simCooldownRemainingMs)
                                                    ),
                                                    style = t.caption3,
                                                    color = c.inkTertiary,
                                                    maxLines = 1,
                                                    modifier = Modifier
                                                        .padding(top = AppSpacing.s25)
                                                        .testTag("balance_hub_sim_cooldown_${sim.slotIndex}")
                                                )
                                            }
                                        }
                                        SimBalanceBadgePill(
                                            state = sim,
                                            onClick = { onOpenSimBalanceDetail(sim.storageKey) },
                                            testTag = "balance_hub_sim_pill_${sim.slotIndex}"
                                        )
                                        if (sim.operator.isSupportedForCheck && !sim.operator.isUnderDevelopment) {
                                            IconButton(
                                                onClick = { onRefreshSimBalance(sim.storageKey) },
                                                enabled = sim.status != SimBalanceStatus.CHECKING,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .pressScale()
                                                    .testTag("balance_hub_sim_refresh_${sim.slotIndex}")
                                            ) {
                                                Icon(
                                                    imageVector = PhosphorIcons.ArrowsClockwise,
                                                    contentDescription = stringResource(R.string.sim_balance_refresh),
                                                    tint = if (simInCooldown) c.inkTertiary else c.mintOnSoft,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s50))

                // 2. SIP Balances section
                Text(
                    text = stringResource(R.string.balance_hub_sip_section),
                    style = t.caption3,
                    color = c.inkSecondary,
                    modifier = Modifier.padding(horizontal = AppSpacing.s50)
                )

                when {
                    !sipFeatureEnabled -> {
                        BalanceInfoNoteCard(
                            icon = PhosphorIcons.Globe,
                            message = stringResource(R.string.balance_hub_sip_disabled_note),
                            testTag = "balance_hub_sip_disabled_card"
                        )
                    }
                    accounts.isEmpty() -> {
                        BalanceInfoNoteCard(
                            icon = PhosphorIcons.Globe,
                            message = stringResource(R.string.balance_hub_sip_empty_note),
                            testTag = "balance_hub_sip_empty_card"
                        )
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                            accounts.forEachIndexed { idx, acc ->
                                val runtime = stateById[acc.id]
                                val isOnline = runtime?.state == SipConnectionState.REGISTERED
                                val dotColor = when {
                                    runtime?.isPaused == true -> c.inkTertiary
                                    isOnline -> c.mint
                                    runtime?.state == SipConnectionState.CONNECTING -> c.warning
                                    else -> c.destructive
                                }
                                val billing = billingStates[acc.id]
                                val mizu = mizuBalanceStates[acc.id]
                                val useBuiltInBilling = billing != null && billing.isSupported
                                val useUniversalBilling = !useBuiltInBilling && universalSipBalanceEnabled && mizu != null
                                val sipLimitKey = if (useUniversalBilling) {
                                    BalanceRefreshRateLimiter.mizuKey(acc.id)
                                } else {
                                    BalanceRefreshRateLimiter.sipKey(acc.id)
                                }
                                val sipCooldownRemainingMs = (
                                    (refreshCooldownUntilByKey[sipLimitKey] ?: 0L) - nowMs
                                ).coerceAtLeast(0L)
                                val sipLoading = (useBuiltInBilling && billing.isLoading) ||
                                    (useUniversalBilling && mizu.isLoading)
                                val sipInCooldown = sipCooldownRemainingMs > 0L && !sipLoading

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(cardRadius))
                                        .clickable {
                                            when {
                                                useBuiltInBilling && billing.balanceConsent != SipBalanceConsent.ENABLED ->
                                                    onOpenSipBalanceOptIn(acc.id)
                                                useBuiltInBilling ->
                                                    onRetrySipBalance(acc.id)
                                                useUniversalBilling ->
                                                    onOpenMizuBalanceDialog(acc.id)
                                                else ->
                                                    onOpenSipBalanceUnavailable(acc.id)
                                            }
                                        }
                                        .testTag("balance_hub_sip_card_${idx + 1}"),
                                    shape = RoundedCornerShape(cardRadius),
                                    color = if (sipInCooldown) c.surfaceMuted.copy(alpha = 0.55f) else c.surface,
                                    border = BorderStroke(1.dp, c.outline)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                horizontal = metrics.cardPaddingHorizontal,
                                                vertical = metrics.cardPaddingVertical
                                            ),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(dotColor.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = PhosphorIcons.Globe,
                                                contentDescription = null,
                                                tint = dotColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = acc.callLineLabel(idx + 1),
                                                style = t.body3,
                                                color = c.inkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${acc.username} • ${runtime?.statusMessage ?: "Offline"}",
                                                style = t.monoCaption,
                                                color = c.inkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            AnimatedVisibility(visible = sipInCooldown) {
                                                Text(
                                                    text = stringResource(
                                                        R.string.balance_hub_cooldown_format,
                                                        BalanceRefreshRateLimiter.formatCompactWait(sipCooldownRemainingMs)
                                                    ),
                                                    style = t.caption3,
                                                    color = c.inkTertiary,
                                                    maxLines = 1,
                                                    modifier = Modifier
                                                        .padding(top = AppSpacing.s25)
                                                        .testTag("balance_hub_sip_cooldown_${idx + 1}")
                                                )
                                            }
                                        }
                                        when {
                                            useBuiltInBilling -> {
                                                SipBalanceBadgePill(
                                                    billing = billing,
                                                    isAccountOnline = isOnline,
                                                    compactForTightChip = false,
                                                    onClick = {
                                                        if (billing.balanceConsent == SipBalanceConsent.ENABLED) {
                                                            onRetrySipBalance(acc.id)
                                                        } else {
                                                            onOpenSipBalanceOptIn(acc.id)
                                                        }
                                                    },
                                                    testTag = "balance_hub_sip_pill_${idx + 1}"
                                                )
                                            }
                                            useUniversalBilling -> {
                                                MizuBalanceBadgePill(
                                                    state = mizu,
                                                    isAccountOnline = isOnline,
                                                    compactForTightChip = false,
                                                    onClick = { onOpenMizuBalanceDialog(acc.id) },
                                                    testTag = "balance_hub_mizu_pill_${idx + 1}"
                                                )
                                            }
                                            else -> {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = c.surfaceMuted,
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .clickable { onOpenBalanceSettings() }
                                                ) {
                                                    Text(
                                                        text = "Universal off",
                                                        style = t.caption3,
                                                        color = c.inkSecondary,
                                                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s25)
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

                Spacer(modifier = Modifier.height(AppSpacing.s100))
    }
}

@Composable
private fun BalanceInfoNoteCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    testTag: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = c.inkSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = message,
                    style = t.caption5,
                    color = c.inkSecondary
                )
            }
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                OutlinedButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(AppRadius.lg),
                    border = BorderStroke(1.dp, c.outline),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(text = actionLabel, style = t.body5, color = c.inkPrimary)
                }
            }
        }
    }
}

/**
 * Dedicated Balance Settings sub-screen opened from the top-right Settings gear button in
 * [BalanceOverviewScreen]. Holds the Universal SIP balance toggle and SIM balance toggle + SIM setup.
 */
@Composable
fun BalanceSettingsScreen(
    callingMode: AppCallingMode,
    sipFeatureEnabled: Boolean,
    universalSipBalanceEnabled: Boolean,
    sipNotificationDisplayMode: SipNotificationDisplayMode = SipNotificationDisplayMode.PROVIDER_NAME,
    hideSipUsernameInNotification: Boolean = false,
    simBalanceEnabled: Boolean,
    simBalanceStates: List<SimBalanceUiState>,
    showSimBalanceOnNotification: Boolean = true,
    includeSimPacksOnNotification: Boolean = false,
    onBack: () -> Unit,
    onToggleUniversalSipBalance: (Boolean) -> Unit,
    onSetSipNotificationDisplayMode: (SipNotificationDisplayMode) -> Unit = {},
    onToggleHideSipUsernameInNotification: (Boolean) -> Unit = {},
    onToggleSimBalance: (Boolean) -> Unit,
    onToggleShowSimBalanceOnNotification: (Boolean) -> Unit = {},
    onToggleIncludeSimPacksOnNotification: (Boolean) -> Unit = {},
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
                    text = stringResource(R.string.balance_settings_screen_title),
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

                    // SIP Notification detail selector (Off / Provider name / Balance)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("balance_settings_sip_notif_card"),
                        shape = RoundedCornerShape(cardRadius),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = metrics.cardPaddingHorizontal,
                                    vertical = 12.dp
                                ),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                        ) {
                            Text(
                                text = stringResource(R.string.balance_settings_sip_notif_title),
                                style = t.body3,
                                color = c.inkPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                            ) {
                                val options = listOf(
                                    Triple(
                                        SipNotificationDisplayMode.OFF,
                                        stringResource(R.string.sip_notif_display_off),
                                        "notif_display_mode_off"
                                    ),
                                    Triple(
                                        SipNotificationDisplayMode.PROVIDER_NAME,
                                        stringResource(R.string.sip_notif_display_provider),
                                        "notif_display_mode_provider"
                                    ),
                                    Triple(
                                        SipNotificationDisplayMode.BALANCE,
                                        stringResource(R.string.sip_notif_display_balance),
                                        "notif_display_mode_balance"
                                    )
                                )
                                options.forEach { (mode, label, tag) ->
                                    val selected = sipNotificationDisplayMode == mode
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(AppRadius.lg))
                                            .pressScale()
                                            .clickable { onSetSipNotificationDisplayMode(mode) }
                                            .testTag(tag),
                                        shape = RoundedCornerShape(AppRadius.lg),
                                        color = if (selected) c.mintSoft else c.surfaceMuted,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) c.mint else c.outline
                                        )
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = AppSpacing.s50)
                                        ) {
                                            Text(
                                                text = label,
                                                style = if (selected) t.buttonSm else t.body5,
                                                color = if (selected) c.mintOnSoft else c.inkSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = c.outline)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(AppRadius.lg))
                                    .toggleable(
                                        value = hideSipUsernameInNotification,
                                        role = Role.Switch,
                                        onValueChange = onToggleHideSipUsernameInNotification
                                    )
                                    .padding(vertical = AppSpacing.s25)
                                    .testTag("settings_sip_notif_hide_username_row"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.balance_settings_sip_notif_hide_username_title),
                                        style = t.body4,
                                        color = c.inkPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.balance_settings_sip_notif_hide_username_desc),
                                        style = t.caption5,
                                        color = c.inkSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Switch(
                                    checked = hideSipUsernameInNotification,
                                    onCheckedChange = null,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = c.onAccent,
                                        checkedTrackColor = c.mint,
                                        uncheckedThumbColor = c.inkSecondary,
                                        uncheckedTrackColor = c.surfaceMuted,
                                        uncheckedBorderColor = c.outline
                                    ),
                                    modifier = Modifier.testTag("settings_sip_notif_hide_username_switch")
                                )
                            }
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
                    }

                    // Show SIM balance on expanded notification toggle
                    val simNotifActive = hasTelephony && showSimBalanceOnNotification
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(cardRadius))
                            .then(
                                if (hasTelephony) {
                                    Modifier
                                        .pressScale()
                                        .toggleable(
                                            value = showSimBalanceOnNotification,
                                            role = Role.Switch,
                                            onValueChange = onToggleShowSimBalanceOnNotification
                                        )
                                } else {
                                    Modifier
                                }
                            )
                            .semantics { if (!hasTelephony) disabled() }
                            .testTag("settings_sim_notif_balance_row"),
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
                                    .background(if (simNotifActive) c.mintSoft else c.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Bell,
                                    contentDescription = null,
                                    tint = if (simNotifActive) c.mintOnSoft else c.inkSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s100))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.balance_settings_sim_notif_title),
                                    style = t.body3,
                                    color = if (hasTelephony) c.inkPrimary else c.inkTertiary
                                )
                                Text(
                                    text = stringResource(R.string.balance_settings_sim_notif_desc),
                                    style = t.caption5,
                                    color = if (hasTelephony) c.inkSecondary else c.inkTertiary
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s75))
                            Switch(
                                checked = simNotifActive,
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
                                modifier = Modifier.testTag("settings_sim_notif_balance_switch")
                            )
                        }
                    }

                    // Include minutes and data packs toggle (shown when SIM notification balance is ON)
                    AnimatedVisibility(visible = simNotifActive) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(cardRadius))
                                .pressScale()
                                .toggleable(
                                    value = includeSimPacksOnNotification,
                                    role = Role.Switch,
                                    onValueChange = onToggleIncludeSimPacksOnNotification
                                )
                                .testTag("settings_sim_notif_packs_row"),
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
                                        .background(if (includeSimPacksOnNotification) c.mintSoft else c.surfaceMuted),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.ChartBar,
                                        contentDescription = null,
                                        tint = if (includeSimPacksOnNotification) c.mintOnSoft else c.inkSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s100))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.balance_settings_sim_notif_packs_title),
                                        style = t.body3,
                                        color = c.inkPrimary
                                    )
                                    Text(
                                        text = stringResource(R.string.balance_settings_sim_notif_packs_desc),
                                        style = t.caption5,
                                        color = c.inkSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Switch(
                                    checked = includeSimPacksOnNotification,
                                    onCheckedChange = null,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = c.onAccent,
                                        checkedTrackColor = c.mint,
                                        uncheckedThumbColor = c.inkSecondary,
                                        uncheckedTrackColor = c.surfaceMuted,
                                        uncheckedBorderColor = c.outline
                                    ),
                                    modifier = Modifier.testTag("settings_sim_notif_packs_switch")
                                )
                            }
                        }
                    }
                } else {
                    BalanceInfoNoteCard(
                        icon = PhosphorIcons.SimCard,
                        message = stringResource(R.string.balance_settings_sim_mode_note),
                        testTag = "balance_settings_sim_mode_note"
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}
