package com.clros.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clros.R
import com.clros.sip.OfflineMissedAccountStatusRow
import com.clros.sip.OfflineMissedAccountStatusTone
import com.clros.sip.SipBillingClient
import com.clros.ui.components.openTelegramSupportLink
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale

/**
 * Full settings page under Calling accounts -> 3-dot menu -> Missed calls.
 * Gives users a global on/off switch, combined 5/10/20-minute offline wait + cooldown selector,
 * plain-language provider and account safety notice (AmarIP / BanglaCall & Weblink only, Balance
 * check requirement), a formal Contact support request card for adding other SIP providers, and
 * per-account live status rows with a Resume button when paused or resting.
 */
@Composable
fun OfflineMissedCallsSettingsScreen(
    enabled: Boolean,
    selectedMinutes: Int,
    accountStatuses: List<OfflineMissedAccountStatusRow>,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onResumeAccount: (String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val context = LocalContext.current
    val reducedMotion = remember(context) { AppMotion.isReducedMotion(context) }

    val timerCardAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.55f,
        animationSpec = if (reducedMotion) androidx.compose.animation.core.snap() else AppMotion.stateSpec(),
        label = "missed_calls_timer_alpha"
    )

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
            CustomizationTopBar(
                title = stringResource(R.string.missed_calls_settings_title),
                backTestTag = "missed_calls_settings_back_button",
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
            ) {
                // 1. Global on/off toggle card
                Surface(
                    shape = RoundedCornerShape(AppRadius.xxl),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Switch) { onToggleEnabled(!enabled) }
                            .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100 + 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (enabled) c.mintSoft else c.surfaceMuted),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.PhoneMissed,
                                contentDescription = null,
                                tint = if (enabled) c.mintOnSoft else c.inkTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.missed_calls_checker_toggle_title),
                                style = t.body4,
                                color = c.inkPrimary
                            )
                            Text(
                                text = stringResource(R.string.missed_calls_checker_toggle_desc),
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = onToggleEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = c.mint,
                                uncheckedThumbColor = c.inkTertiary,
                                uncheckedTrackColor = c.surfaceMuted,
                                uncheckedBorderColor = c.outline
                            ),
                            modifier = Modifier.testTag("missed_calls_checker_toggle")
                        )
                    }
                }

                // 2. Minimum offline timer selector (5, 10, 20 minutes)
                Surface(
                    shape = RoundedCornerShape(AppRadius.xxl),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(timerCardAlpha)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.s200),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                    ) {
                        Text(
                            text = stringResource(R.string.missed_calls_timer_title),
                            style = t.body4,
                            color = c.inkPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            SipBillingClient.OFFLINE_MISSED_CHECK_MINUTE_OPTIONS.forEach { minutes ->
                                val isSelected = selectedMinutes == minutes
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSelected) c.mintSoft else c.surfaceMuted,
                                    border = if (isSelected) BorderStroke(1.5.dp, c.mint) else BorderStroke(1.dp, c.outline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(CircleShape)
                                        .pressScale(enabled = enabled)
                                        .clickable(
                                            enabled = enabled,
                                            role = Role.RadioButton
                                        ) { onSelectMinutes(minutes) }
                                        .semantics { selected = isSelected }
                                        .testTag("missed_calls_timer_${minutes}m")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = stringResource(R.string.missed_calls_timer_option_min, minutes),
                                            style = if (isSelected) t.caption2 else t.caption3,
                                            color = if (isSelected) c.mintOnSoft else c.inkSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = stringResource(
                                R.string.missed_calls_timer_caption,
                                SipBillingClient.OFFLINE_MISSED_MAX_DAILY_CHECKS
                            ),
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                    }
                }

                // 3. Plain-language warning & supported provider notice (no codes)
                Surface(
                    shape = RoundedCornerShape(AppRadius.xxl),
                    color = c.warning.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, c.warning.copy(alpha = 0.30f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("missed_calls_warning_note")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.s200),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Info,
                                contentDescription = null,
                                tint = c.warning,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.missed_calls_warning_title),
                                style = t.body4.copy(fontWeight = FontWeight.SemiBold),
                                color = c.inkPrimary
                            )
                        }
                        WarningBulletRow(stringResource(R.string.missed_calls_warning_providers))
                        WarningBulletRow(stringResource(R.string.missed_calls_warning_balance_required))
                        WarningBulletRow(stringResource(R.string.missed_calls_warning_account_safety))
                        WarningBulletRow(stringResource(R.string.missed_calls_warning_auto_protection))
                    }
                }

                // 4. Formal Contact support card for requesting new SIP providers
                Surface(
                    shape = RoundedCornerShape(AppRadius.xxl),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline),
                    modifier = Modifier.fillMaxWidth()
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
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(c.mintSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.ChatCircleText,
                                    contentDescription = null,
                                    tint = c.mintOnSoft,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.missed_calls_support_title),
                                    style = t.body4,
                                    color = c.inkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.missed_calls_support_desc),
                                    style = t.caption5,
                                    color = c.inkSecondary
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = c.mintSoft,
                            border = BorderStroke(1.dp, c.mint.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .pressScale()
                                .clickable(role = Role.Button) {
                                    openTelegramSupportLink(context, onNotify)
                                }
                                .testTag("missed_calls_contact_support_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = AppSpacing.s200),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.ChatCircleText,
                                    contentDescription = null,
                                    tint = c.mintOnSoft,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(AppSpacing.s75))
                                Text(
                                    text = stringResource(R.string.missed_calls_support_cta),
                                    style = t.caption2,
                                    color = c.mintOnSoft,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // 5. Account check status list
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                    Text(
                        text = stringResource(R.string.missed_calls_accounts_section_label),
                        style = t.caption2,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s50)
                    )

                    if (accountStatuses.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(AppRadius.xxl),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppSpacing.s300),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.PhoneMissed,
                                    contentDescription = null,
                                    tint = c.inkTertiary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = stringResource(R.string.missed_calls_empty_title),
                                    style = t.body4,
                                    color = c.inkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.missed_calls_empty_desc),
                                    style = t.caption5,
                                    color = c.inkSecondary
                                )
                            }
                        }
                    } else {
                        accountStatuses.forEach { row ->
                            MissedCallAccountStatusCard(
                                row = row,
                                onResume = { onResumeAccount(row.accountId) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}

@Composable
private fun WarningBulletRow(text: String) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "•",
            style = t.caption3,
            color = c.warning
        )
        Text(
            text = text,
            style = t.caption5,
            color = c.inkSecondary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MissedCallAccountStatusCard(
    row: OfflineMissedAccountStatusRow,
    onResume: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    val pillBg = when (row.tone) {
        OfflineMissedAccountStatusTone.READY -> c.mintSoft
        OfflineMissedAccountStatusTone.ATTENTION -> c.warning.copy(alpha = 0.14f)
        OfflineMissedAccountStatusTone.MUTED -> c.surfaceMuted
    }
    val pillFg = when (row.tone) {
        OfflineMissedAccountStatusTone.READY -> c.mintOnSoft
        OfflineMissedAccountStatusTone.ATTENTION -> c.warning
        OfflineMissedAccountStatusTone.MUTED -> c.inkSecondary
    }

    Surface(
        shape = RoundedCornerShape(AppRadius.xl),
        color = c.surface,
        border = BorderStroke(1.dp, c.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("missed_calls_account_card_${row.accountId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.s200),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = row.accountLabel,
                        style = t.body4,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (row.providerName.isNotBlank()) {
                        Text(
                            text = row.providerName,
                            style = t.caption5,
                            color = c.inkTertiary,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = pillBg
                ) {
                    Text(
                        text = row.statusLabel,
                        style = t.caption5.copy(fontWeight = FontWeight.Medium),
                        color = pillFg,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                    )
                }
            }

            Text(
                text = row.detailText,
                style = t.caption5,
                color = c.inkSecondary
            )

            if (row.canResume) {
                Surface(
                    shape = CircleShape,
                    color = c.mint,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .pressScale()
                        .clickable(role = Role.Button, onClick = onResume)
                        .testTag("missed_calls_resume_${row.accountId}")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = AppSpacing.s200),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.missed_calls_resume_action),
                            style = t.caption2,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
