package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.sip.SipAccountBillingUiState
import com.example.sip.SipAccountConfig
import com.example.sip.SipBillingClient
import com.example.sip.SipCdrImporterStatus
import com.example.ui.components.SipBillingPasswordDialog
import com.example.ui.components.openTelegramSupportLink
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale

/**
 * Dedicated Call Log Importer screen accessible from Calling Accounts -> ⋮ -> Call logs.
 *
 * Performs a once-daily server vs. device/system call log comparison per supported SIP account:
 * - Green cards ("Import available"): server logs contain call records missing from the device.
 *   Clicking opens a focused confirmation prompt ("Want to import account call logs?" -> "Click here")
 *   with an immediate non-reentrant "Importing…" loading state to prevent repeated taps.
 * - Synced cards ("All up-to-date"): server and device/system call logs already match.
 * - Red cards: unsupported SIP providers ("Import unavailable") or accounts in silent 24h cooldown
 *   ("Import unavailable, try again later"), each with a Support button.
 */
@Composable
fun CallLogImporterScreen(
    accounts: List<SipAccountConfig>,
    billingStates: Map<String, SipAccountBillingUiState>,
    importingAccountIds: Set<String>,
    authPromptAccountId: String?,
    onBack: () -> Unit,
    onImportAccountLogs: (accountId: String) -> Unit,
    onRequestPasswordPrompt: (accountId: String) -> Unit,
    onSubmitBillingPassword: (accountId: String, password: String) -> Unit,
    onDismissAuthPrompt: () -> Unit,
    onNotify: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val context = LocalContext.current

    var confirmingAccountId by remember { mutableStateOf<String?>(null) }
    var wasConfirmingImporting by remember { mutableStateOf(false) }

    // Automatically close the confirmation modal once an active import finishes
    val isConfirmingNowImporting = confirmingAccountId != null && confirmingAccountId in importingAccountIds
    LaunchedEffect(confirmingAccountId, isConfirmingNowImporting) {
        if (confirmingAccountId == null) {
            wasConfirmingImporting = false
        } else if (isConfirmingNowImporting) {
            wasConfirmingImporting = true
        } else if (wasConfirmingImporting) {
            wasConfirmingImporting = false
            confirmingAccountId = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .testTag("call_log_importer_screen")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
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
                        .padding(horizontal = AppSpacing.s75, vertical = AppSpacing.s100),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .pressScale()
                            .testTag("call_log_importer_back_button")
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
                        text = stringResource(R.string.call_log_importer_title),
                        style = t.heading6,
                        color = c.inkPrimary
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
                ) {
                    Text(
                        text = stringResource(R.string.call_log_importer_subtitle),
                        style = t.caption2,
                        color = c.inkSecondary
                    )

                    if (accounts.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(AppRadius.xxl),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.outline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(AppSpacing.s300),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(c.surfaceMuted),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.ClockCounterClockwise,
                                        contentDescription = null,
                                        tint = c.inkSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.call_log_importer_empty_title),
                                    style = t.body3,
                                    color = c.inkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.call_log_importer_empty_subtitle),
                                    style = t.caption2,
                                    color = c.inkSecondary
                                )
                            }
                        }
                    } else {
                        val nowMillis = System.currentTimeMillis()
                        accounts.forEachIndexed { index, account ->
                            val billing = billingStates[account.id]
                            val provider = billing?.provider ?: SipBillingClient.detectBillingProvider(account)
                            val isSupported = provider != null
                            val isImporting = account.id in importingAccountIds
                            val status = billing?.resolveImporterStatus(nowMillis)
                                ?: SipBillingClient.resolveCdrImporterStatus(
                                    isSupported = isSupported,
                                    isChecking = false,
                                    lastImportAtMillis = 0L,
                                    lastCheckAtMillis = 0L,
                                    unmatchedCdrCount = 0,
                                    authRequired = false,
                                    checkFailed = false,
                                    nowMillis = nowMillis
                                )
                            val accountLabel = account.callLineLabel(index + 1)

                            CallLogImporterAccountCard(
                                account = account,
                                accountLabel = accountLabel,
                                providerLabel = provider?.displayName ?: account.serverDomain,
                                status = status,
                                isImporting = isImporting,
                                onCardClick = {
                                    if (isImporting) return@CallLogImporterAccountCard
                                    when (status) {
                                        SipCdrImporterStatus.IMPORT_AVAILABLE -> {
                                            confirmingAccountId = account.id
                                        }
                                        SipCdrImporterStatus.AUTH_REQUIRED -> {
                                            onRequestPasswordPrompt(account.id)
                                        }
                                        else -> Unit
                                    }
                                },
                                onSupportClick = {
                                    openTelegramSupportLink(context, onNotify)
                                },
                                onEnterPasswordClick = {
                                    onRequestPasswordPrompt(account.id)
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.s200))
                }
            }
        }
    }

    // Two-step confirmation dialog for Green (Import available) accounts with immediate Importing… lock
    val confirmingAccount = confirmingAccountId?.let { id ->
        accounts.withIndex().firstOrNull { it.value.id == id }
    }
    if (confirmingAccount != null) {
        val acc = confirmingAccount.value
        val accLabel = acc.callLineLabel(confirmingAccount.index + 1)
        val isImportingThis = acc.id in importingAccountIds

        Dialog(
            onDismissRequest = {
                if (!isImportingThis) {
                    confirmingAccountId = null
                }
            },
            properties = DialogProperties(
                dismissOnBackPress = !isImportingThis,
                dismissOnClickOutside = !isImportingThis
            )
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("call_log_importer_confirm_dialog"),
                shape = RoundedCornerShape(AppRadius.xxl),
                color = c.surface,
                border = BorderStroke(1.dp, c.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.s300),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(c.mintSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.ClockCounterClockwise,
                                contentDescription = null,
                                tint = c.mintOnSoft,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.call_log_importer_confirm_title),
                                style = t.heading6,
                                color = c.inkPrimary
                            )
                            Text(
                                text = accLabel,
                                style = t.caption2,
                                color = c.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.call_log_importer_confirm_body, accLabel),
                        style = t.caption2,
                        color = c.inkSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { confirmingAccountId = null },
                            enabled = !isImportingThis,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, c.outline),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("call_log_importer_confirm_cancel")
                        ) {
                            Text(
                                text = stringResource(R.string.action_cancel),
                                style = t.buttonSm,
                                color = if (isImportingThis) c.inkTertiary else c.inkPrimary
                            )
                        }
                        Button(
                            onClick = { onImportAccountLogs(acc.id) },
                            enabled = !isImportingThis,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.mint,
                                contentColor = c.onAccent,
                                disabledContainerColor = c.mint.copy(alpha = 0.65f),
                                disabledContentColor = c.onAccent
                            ),
                            modifier = Modifier
                                .weight(1.25f)
                                .heightIn(min = 48.dp)
                                .testTag("call_log_importer_confirm_cta")
                        ) {
                            if (isImportingThis) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = c.onAccent
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.sip_cdr_importing_action),
                                    style = t.buttonSm,
                                    maxLines = 1
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.call_log_importer_confirm_cta),
                                    style = t.buttonSm,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Optional billing portal password recovery dialog if portal auth fails during daily check or import
    val authBilling = authPromptAccountId?.let { billingStates[it] }
    if (authBilling != null) {
        SipBillingPasswordDialog(
            billing = authBilling,
            onSubmit = { enteredPassword ->
                onSubmitBillingPassword(authBilling.accountId, enteredPassword)
            },
            onDismiss = onDismissAuthPrompt
        )
    }
}

@Composable
private fun CallLogImporterAccountCard(
    account: SipAccountConfig,
    accountLabel: String,
    providerLabel: String,
    status: SipCdrImporterStatus,
    isImporting: Boolean,
    onCardClick: () -> Unit,
    onSupportClick: () -> Unit,
    onEnterPasswordClick: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    val isBusy = isImporting || status == SipCdrImporterStatus.CHECKING
    val isClickable = !isBusy && (
        status == SipCdrImporterStatus.IMPORT_AVAILABLE ||
            status == SipCdrImporterStatus.AUTH_REQUIRED
        )

    val isCalmCompletedState =
        status == SipCdrImporterStatus.ALL_UP_TO_DATE ||
            status == SipCdrImporterStatus.COOLDOWN_UNAVAILABLE

    val borderColor = when {
        isImporting || status == SipCdrImporterStatus.IMPORT_AVAILABLE -> c.mint.copy(alpha = 0.55f)
        isCalmCompletedState -> c.outline
        status == SipCdrImporterStatus.CHECKING -> c.outline
        status == SipCdrImporterStatus.AUTH_REQUIRED -> c.warning.copy(alpha = 0.50f)
        else -> c.destructive.copy(alpha = 0.45f)
    }
    val statusBg = when {
        isImporting || status == SipCdrImporterStatus.IMPORT_AVAILABLE -> c.mintSoft
        isCalmCompletedState -> c.surfaceMuted
        status == SipCdrImporterStatus.CHECKING -> c.surfaceMuted
        status == SipCdrImporterStatus.AUTH_REQUIRED -> c.warningSoft
        else -> c.destructiveSoft
    }
    val statusFg = when {
        isImporting || status == SipCdrImporterStatus.IMPORT_AVAILABLE -> c.mintOnSoft
        isCalmCompletedState -> c.inkSecondary
        status == SipCdrImporterStatus.CHECKING -> c.inkSecondary
        status == SipCdrImporterStatus.AUTH_REQUIRED -> c.warning
        else -> c.destructive
    }
    val iconTint = when {
        isImporting || status == SipCdrImporterStatus.IMPORT_AVAILABLE -> c.mint
        isCalmCompletedState -> c.mint
        status == SipCdrImporterStatus.CHECKING -> c.inkSecondary
        status == SipCdrImporterStatus.AUTH_REQUIRED -> c.warning
        else -> c.destructive
    }

    val statusText = when {
        isImporting -> stringResource(R.string.call_log_importer_status_importing)
        status == SipCdrImporterStatus.IMPORT_AVAILABLE -> stringResource(R.string.call_log_importer_status_available)
        status == SipCdrImporterStatus.COOLDOWN_UNAVAILABLE -> stringResource(R.string.call_log_importer_status_imported_today)
        status == SipCdrImporterStatus.ALL_UP_TO_DATE -> stringResource(R.string.call_log_importer_status_up_to_date)
        status == SipCdrImporterStatus.CHECKING -> stringResource(R.string.call_log_importer_status_checking)
        status == SipCdrImporterStatus.AUTH_REQUIRED -> stringResource(R.string.call_log_importer_status_password_needed)
        status == SipCdrImporterStatus.CHECK_FAILED -> stringResource(R.string.call_log_importer_status_try_later)
        else -> stringResource(R.string.call_log_importer_status_unavailable)
    }

    val showComeBackLaterMessage = !isImporting && isCalmCompletedState

    val showSupportButton = !isImporting && (
        status == SipCdrImporterStatus.UNSUPPORTED ||
            status == SipCdrImporterStatus.CHECK_FAILED
        )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.xxl))
            .then(
                if (isClickable) {
                    Modifier.clickable(onClick = onCardClick)
                } else {
                    Modifier
                }
            )
            .testTag("call_log_importer_card_${account.id}"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.s200),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(statusBg),
                    contentAlignment = Alignment.Center
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = iconTint
                        )
                    } else {
                        Icon(
                            imageVector = when (status) {
                                SipCdrImporterStatus.IMPORT_AVAILABLE,
                                SipCdrImporterStatus.ALL_UP_TO_DATE,
                                SipCdrImporterStatus.COOLDOWN_UNAVAILABLE -> PhosphorIcons.CheckCircle
                                SipCdrImporterStatus.AUTH_REQUIRED -> PhosphorIcons.Lock
                                else -> PhosphorIcons.Info
                            },
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = accountLabel,
                        style = t.body3,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${account.username} • $providerLabel",
                        style = t.monoCaption,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = statusBg,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .testTag("call_log_importer_status_${account.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 1.8.dp,
                                color = statusFg
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(iconTint)
                            )
                        }
                        Text(
                            text = statusText,
                            style = t.caption3,
                            color = statusFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (status == SipCdrImporterStatus.AUTH_REQUIRED && !isImporting) {
                    Spacer(modifier = Modifier.width(AppSpacing.s100))
                    Surface(
                        onClick = onEnterPasswordClick,
                        shape = CircleShape,
                        color = c.warningSoft,
                        border = BorderStroke(1.dp, c.warning.copy(alpha = 0.40f)),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .pressScale()
                            .testTag("call_log_importer_password_${account.id}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.call_log_importer_enter_password_button),
                                style = t.buttonSm,
                                color = c.warning,
                                maxLines = 1
                            )
                        }
                    }
                } else if (showSupportButton) {
                    Spacer(modifier = Modifier.width(AppSpacing.s100))
                    Surface(
                        onClick = onSupportClick,
                        shape = CircleShape,
                        color = c.destructiveSoft,
                        border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.40f)),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .pressScale()
                            .testTag("call_log_importer_support_${account.id}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.call_log_importer_support_button),
                                style = t.buttonSm,
                                color = c.destructive,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (showComeBackLaterMessage) {
                Text(
                    text = stringResource(R.string.call_log_importer_come_back_later_message),
                    style = t.caption2,
                    color = c.inkSecondary,
                    modifier = Modifier.testTag("call_log_importer_come_back_later_${account.id}")
                )
            }
        }
    }
}
