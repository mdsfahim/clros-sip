package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.sip.SipAccountBillingUiState
import com.example.sip.SipBalanceConsent
import com.example.sip.SipBalanceTier
import com.example.sip.SipBillingClient
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale

/**
 * Safely opens the fixed official Telegram support URL (`https://t.me/Fahim_Dev`).
 */
fun openTelegramSupportLink(context: Context, onNotify: (String) -> Unit) {
    val uri = Uri.parse(SipBillingClient.TELEGRAM_SUPPORT_URL)
    if (!uri.scheme.equals("https", ignoreCase = true) || !uri.host.equals("t.me", ignoreCase = true)) {
        return
    }
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        onNotify("Open ${SipBillingClient.TELEGRAM_SUPPORT_URL} in Telegram or browser")
    }
}

/**
 * Compact, non-clipping single-row Taka balance pill designed to sit cleanly on the right side
 * of SIP popup and account-picker rows while supporting small (`৳1.56`) and large (`৳10,000.00`,
 * `৳1.25M`) amounts, plus yellow (`< 20`) and red (`< 10`) low-balance warning colors.
 */
@Composable
fun SipBalanceBadgePill(
    billing: SipAccountBillingUiState,
    isAccountOnline: Boolean,
    compactForTightChip: Boolean = true,
    onClick: (() -> Unit)? = null,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    val label: String
    val bgColor: androidx.compose.ui.graphics.Color
    val fgColor: androidx.compose.ui.graphics.Color
    val borderColor: androidx.compose.ui.graphics.Color

    when {
        billing.balanceConsent != SipBalanceConsent.ENABLED -> {
            label = stringResource(R.string.sip_balance_label)
            bgColor = c.surfaceMuted
            fgColor = c.inkPrimary
            borderColor = c.outline
        }
        !billing.isSupported -> {
            label = stringResource(R.string.sip_balance_unavailable_short)
            bgColor = c.destructiveSoft
            fgColor = c.destructive
            borderColor = c.destructive.copy(alpha = 0.35f)
        }
        billing.isLoading -> {
            label = "Checking…"
            bgColor = c.surfaceMuted
            fgColor = c.inkSecondary
            borderColor = c.outline
        }
        billing.hasError -> {
            label = "Error"
            bgColor = c.destructiveSoft
            fgColor = c.destructive
            borderColor = c.destructive.copy(alpha = 0.38f)
        }
        billing.balance != null -> {
            label = SipBillingClient.formatTakaBalance(
                amount = billing.balance,
                compactForTightChip = compactForTightChip
            )
            when (SipBillingClient.resolveBalanceTier(billing.balance)) {
                SipBalanceTier.CRITICAL_RED -> {
                    bgColor = c.destructiveSoft
                    fgColor = c.destructive
                    borderColor = c.destructive.copy(alpha = 0.40f)
                }
                SipBalanceTier.LOW_YELLOW -> {
                    bgColor = c.warningSoft
                    fgColor = c.warning
                    borderColor = c.warning.copy(alpha = 0.45f)
                }
                SipBalanceTier.NORMAL -> {
                    bgColor = c.mintSoft
                    fgColor = c.mintOnSoft
                    borderColor = c.mint.copy(alpha = 0.35f)
                }
            }
        }
        !isAccountOnline -> {
            label = "Offline"
            bgColor = c.surfaceMuted
            fgColor = c.inkSecondary
            borderColor = c.outline
        }
        else -> {
            label = "—"
            bgColor = c.surfaceMuted
            fgColor = c.inkSecondary
            borderColor = c.outline
        }
    }

    val pillContent: @Composable (Modifier) -> Unit = { pillModifier ->
        Surface(
            modifier = pillModifier,
            shape = CircleShape,
            color = bgColor,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (billing.balanceConsent == SipBalanceConsent.ENABLED && billing.isSupported && billing.hasError) {
                    Icon(
                        imageVector = PhosphorIcons.Lock,
                        contentDescription = null,
                        tint = fgColor,
                        modifier = Modifier.size(11.dp)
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
                .clip(RoundedCornerShape(AppRadius.md))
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
 * Top opt-in prompt banner shown in the main top banner slot for any SIP account whose balance
 * display preference has not yet been chosen (`UNASKED`).
 */
@Composable
fun SipBalanceOptInTopBanner(
    billing: SipAccountBillingUiState,
    onConfirmYes: () -> Unit,
    onDeclineNo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = metrics.horizontalGutter,
                vertical = AppSpacing.s50
            )
            .testTag("sip_balance_opt_in_banner"),
        shape = RoundedCornerShape(AppRadius.xl),
        color = c.surface,
        border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppSpacing.s100,
                    end = AppSpacing.s100,
                    top = AppSpacing.s75,
                    bottom = AppSpacing.s75
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(c.mintSoft),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "৳",
                    style = t.heading6,
                    color = c.mintOnSoft
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = stringResource(R.string.sip_balance_opt_in_title),
                    style = t.caption2,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        R.string.sip_balance_opt_in_subtitle,
                        billing.accountLabel,
                        billing.username
                    ),
                    style = t.caption5,
                    color = c.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                onClick = onDeclineNo,
                shape = CircleShape,
                color = c.surfaceMuted,
                border = BorderStroke(1.dp, c.outline),
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .pressScale()
                    .testTag("sip_balance_opt_in_no_btn")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.sip_balance_opt_in_no),
                        style = t.buttonSm,
                        color = c.inkSecondary,
                        maxLines = 1
                    )
                }
            }

            Surface(
                onClick = onConfirmYes,
                shape = CircleShape,
                color = c.mint,
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .pressScale()
                    .testTag("sip_balance_opt_in_yes_btn")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.sip_balance_opt_in_yes),
                        style = t.buttonSm,
                        color = c.onAccent,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Confirmation dialog opened when the user taps a `"Balance"` pill to re-ask Yes / No.
 */
@Composable
fun SipBalanceOptInDialog(
    billing: SipAccountBillingUiState,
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
                .testTag("sip_balance_opt_in_dialog"),
            shape = RoundedCornerShape(AppRadius.xxl),
            color = c.surface,
            border = BorderStroke(1.dp, c.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.s300),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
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
                        Text(
                            text = "৳",
                            style = t.heading6,
                            color = c.mintOnSoft
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.sip_balance_opt_in_dialog_title),
                            style = t.heading6,
                            color = c.inkPrimary
                        )
                        Text(
                            text = billing.accountLabel,
                            style = t.caption5,
                            color = c.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    text = stringResource(
                        R.string.sip_balance_opt_in_dialog_desc,
                        billing.accountLabel,
                        billing.username
                    ),
                    style = t.body5,
                    color = c.inkSecondary
                )

                Spacer(modifier = Modifier.height(AppSpacing.s25))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDeclineNo,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, c.outline),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("sip_balance_dialog_no_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.sip_balance_opt_in_no),
                            style = t.buttonSm,
                            color = c.inkSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.s75))
                    Button(
                        onClick = onConfirmYes,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("sip_balance_dialog_yes_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.sip_balance_opt_in_yes),
                            style = t.buttonSm
                        )
                    }
                }
            }
        }
    }
}

/**
 * Popup dialog shown when a user enables balance display on a SIP provider other than
 * AmarIP / BanglaCall or Weblink, offering direct Telegram Contact support.
 */
@Composable
fun SipBalanceUnavailableDialog(
    billing: SipAccountBillingUiState,
    onContactSupport: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sip_balance_unavailable_dialog"),
            shape = RoundedCornerShape(AppRadius.xxl),
            color = c.surface,
            border = BorderStroke(1.dp, c.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.s300),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(c.destructiveSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Prohibit,
                            contentDescription = null,
                            tint = c.destructive,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.sip_balance_unavailable_dialog_title),
                            style = t.heading6,
                            color = c.inkPrimary
                        )
                        Text(
                            text = billing.accountLabel,
                            style = t.caption5,
                            color = c.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    text = stringResource(
                        R.string.sip_balance_unavailable_dialog_desc,
                        billing.accountLabel,
                        billing.username
                    ),
                    style = t.body5,
                    color = c.inkSecondary
                )

                Spacer(modifier = Modifier.height(AppSpacing.s25))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("sip_balance_unavailable_close_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.sip_balance_unavailable_close),
                            style = t.buttonSm,
                            color = c.inkSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.s75))
                    Button(
                        onClick = {
                            onDismiss()
                            onContactSupport()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("sip_balance_unavailable_support_btn")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.TelegramLogo,
                            contentDescription = null,
                            tint = c.onAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.sip_balance_contact_support),
                            style = t.buttonSm
                        )
                    }
                }
            }
        }
    }
}

/**
 * Top banner shown in the same slot as the Default Phone prompt when an AmarIP or Weblink
 * balance check fails. Offers "Use different password", "Retry" (removed automatically after 2
 * failed retries), and an "X" close button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SipBalanceErrorTopBanner(
    billing: SipAccountBillingUiState,
    onEnterDifferentPassword: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = metrics.horizontalGutter,
                vertical = AppSpacing.s50
            )
            .testTag("sip_balance_error_banner"),
        shape = RoundedCornerShape(AppRadius.xl),
        color = c.destructiveSoft,
        border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppSpacing.s200, end = AppSpacing.s75, top = AppSpacing.s75, bottom = AppSpacing.s100),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(c.destructive.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PhosphorIcons.Lock,
                        contentDescription = null,
                        tint = c.destructive,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = "${stringResource(R.string.sip_balance_error_title)} · ${billing.accountLabel}",
                        style = t.caption2,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = billing.errorMessage ?: "Could not verify web billing login",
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
                        .testTag("sip_balance_error_banner_dismiss")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.X,
                        contentDescription = stringResource(R.string.sip_balance_dismiss_cd),
                        tint = c.inkSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                Surface(
                    onClick = onEnterDifferentPassword,
                    shape = CircleShape,
                    color = c.destructive,
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .pressScale()
                        .testTag("sip_balance_use_password_btn")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.sip_balance_use_different_password),
                            style = t.buttonSm,
                            color = c.onAccent,
                            maxLines = 1
                        )
                    }
                }

                // Automatically removed after 2 failed retries per user specification
                if (billing.canRetry) {
                    Surface(
                        onClick = onRetry,
                        enabled = !billing.isLoading,
                        shape = CircleShape,
                        color = c.surface,
                        border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .pressScale()
                            .testTag("sip_balance_retry_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.ArrowsClockwise,
                                contentDescription = null,
                                tint = c.destructive,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (billing.isLoading) "Retrying…" else stringResource(R.string.sip_balance_retry),
                                style = t.buttonSm,
                                color = c.destructive,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shown inside the top SIP status popup for unsupported SIP providers (anything other than
 * BanglaCall/AmarIP or Weblink): "Balance unavailable", "Contact support" (t.me/Fahim_Dev), and X.
 */
@Composable
fun SipUnsupportedBalanceRow(
    onContactSupport: () -> Unit,
    onDismiss: () -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_unsupported_balance"),
        shape = RoundedCornerShape(AppRadius.lg),
        color = c.surfaceMuted,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stringResource(R.string.sip_balance_unavailable),
                style = t.caption5,
                color = c.inkSecondary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                onClick = onContactSupport,
                shape = CircleShape,
                color = c.mintSoft,
                border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f)),
                modifier = Modifier
                    .pressScale()
                    .testTag("${testTagPrefix}_contact_support")
            ) {
                Text(
                    text = stringResource(R.string.sip_balance_contact_support),
                    style = t.caption3,
                    color = c.mintOnSoft,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("${testTagPrefix}_dismiss_unsupported")
            ) {
                Icon(
                    imageVector = PhosphorIcons.X,
                    contentDescription = stringResource(R.string.sip_balance_dismiss_cd),
                    tint = c.inkSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/**
 * Compact suggestion banner shown on Recent Calls ONLY in SIP Only mode after a successful
 * AmarIP/Weblink balance check with unimported CDR records.
 */
@Composable
fun SipCdrImportBanner(
    pendingCount: Int,
    isImporting: Boolean = false,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s50)
            .testTag("sip_cdr_import_banner"),
        shape = RoundedCornerShape(AppRadius.xl),
        color = c.mintSoft,
        border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppSpacing.s100, end = AppSpacing.s50, top = AppSpacing.s75, bottom = AppSpacing.s75),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(c.mint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = PhosphorIcons.ClockCounterClockwise,
                    contentDescription = null,
                    tint = c.mintOnSoft,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = stringResource(R.string.sip_cdr_import_title),
                    style = t.caption2,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isImporting) {
                        stringResource(R.string.call_log_importer_status_importing)
                    } else {
                        stringResource(R.string.sip_cdr_import_subtitle, pendingCount)
                    },
                    style = t.caption5,
                    color = c.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                onClick = onImport,
                enabled = !isImporting,
                shape = CircleShape,
                color = if (isImporting) c.mint.copy(alpha = 0.70f) else c.mint,
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .pressScale()
                    .testTag("sip_cdr_import_action_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isImporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 2.dp,
                            color = c.onAccent
                        )
                        Text(
                            text = stringResource(R.string.sip_cdr_importing_action),
                            style = t.buttonSm,
                            color = c.onAccent,
                            maxLines = 1
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.sip_cdr_import_action),
                            style = t.buttonSm,
                            color = c.onAccent,
                            maxLines = 1
                        )
                    }
                }
            }
            IconButton(
                onClick = onDismiss,
                enabled = !isImporting,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("sip_cdr_import_dismiss_btn")
            ) {
                Icon(
                    imageVector = PhosphorIcons.X,
                    contentDescription = stringResource(R.string.suggestion_dismiss_cd),
                    tint = if (isImporting) c.inkTertiary else c.inkSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

/**
 * Dialog allowing users to enter/update a separate web billing portal password for an AmarIP
 * or Weblink account without modifying the SIP registration password.
 */
@Composable
fun SipBillingPasswordDialog(
    billing: SipAccountBillingUiState,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    var password by remember(billing.accountId) { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("sip_billing_password_dialog"),
            shape = RoundedCornerShape(AppRadius.xxl),
            color = c.surface,
            border = BorderStroke(1.dp, c.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.s300),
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
                            imageVector = PhosphorIcons.Lock,
                            contentDescription = null,
                            tint = c.mintOnSoft,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.sip_billing_password_dialog_title),
                            style = t.heading6,
                            color = c.inkPrimary
                        )
                        Text(
                            text = billing.provider?.displayName ?: billing.accountLabel,
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                    }
                }

                if (billing.balance != null) {
                    Surface(
                        shape = RoundedCornerShape(AppRadius.lg),
                        color = c.mintSoft,
                        border = BorderStroke(1.dp, c.mint.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Current balance",
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                            Text(
                                text = SipBillingClient.formatTakaBalance(billing.balance, compactForTightChip = false),
                                style = t.monoCaption,
                                color = c.mintOnSoft
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(
                        R.string.sip_billing_password_dialog_desc,
                        billing.accountLabel,
                        billing.username
                    ),
                    style = t.body5,
                    color = c.inkSecondary
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.sip_billing_password_label)) },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (password.trim().isNotEmpty()) {
                                onSubmit(password.trim())
                            }
                        }
                    ),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) PhosphorIcons.EyeSlash else PhosphorIcons.Eye,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                tint = c.inkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.mint,
                        unfocusedBorderColor = c.outline,
                        focusedLabelColor = c.mintOnSoft,
                        cursorColor = c.mint
                    ),
                    shape = RoundedCornerShape(AppRadius.lg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sip_billing_password_input")
                )

                Spacer(modifier = Modifier.height(AppSpacing.s25))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("sip_billing_password_cancel")
                    ) {
                        Text(
                            text = "Cancel",
                            style = t.buttonSm,
                            color = c.inkSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.s75))
                    Button(
                        onClick = { onSubmit(password.trim()) },
                        enabled = password.trim().isNotEmpty(),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("sip_billing_password_save")
                    ) {
                        Text(
                            text = stringResource(R.string.sip_billing_password_save_check),
                            style = t.buttonSm
                        )
                    }
                }
            }
        }
    }
}
