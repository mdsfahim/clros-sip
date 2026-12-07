package com.example.ui.components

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.sip.MizuBalanceEngine
import com.example.sip.MizuBalanceUiState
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
 * Isolated MizuDroid-style Balance pill for non-BanglaCall / non-Weblink SIP accounts.
 * Mirrors the exact compact visual footprint of [SipBalanceBadgePill] so all SIP accounts
 * sit seamlessly side-by-side in the SIP menu and account pickers.
 */
@Composable
fun MizuBalanceBadgePill(
    state: MizuBalanceUiState,
    isAccountOnline: Boolean,
    compactForTightChip: Boolean = true,
    onClick: (() -> Unit)? = null,
    testTag: String,
    modifier: Modifier = Modifier,
    compactInRow: Boolean = false
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    val label: String
    val bgColor: androidx.compose.ui.graphics.Color
    val fgColor: androidx.compose.ui.graphics.Color
    val borderColor: androidx.compose.ui.graphics.Color

    when {
        state.isLoading -> {
            label = stringResource(R.string.mizu_balance_checking)
            bgColor = c.surfaceMuted
            fgColor = c.inkSecondary
            borderColor = c.outline
        }
        state.hasBalance -> {
            val formatted = if (state.amount != null) {
                MizuBalanceEngine.formatBalanceDisplay(
                    amount = state.amount,
                    currency = state.currency,
                    compactForTightChip = compactForTightChip
                )
            } else {
                state.balanceText.orEmpty()
            }
            label = formatted
            when {
                state.amount != null && state.amount <= 1.0 -> {
                    bgColor = c.destructiveSoft
                    fgColor = c.destructive
                    borderColor = c.destructive.copy(alpha = 0.40f)
                }
                state.amount != null && state.amount <= 5.0 -> {
                    bgColor = c.warningSoft
                    fgColor = c.warning
                    borderColor = c.warning.copy(alpha = 0.45f)
                }
                else -> {
                    bgColor = c.mintSoft
                    fgColor = c.mintOnSoft
                    borderColor = c.mint.copy(alpha = 0.35f)
                }
            }
        }
        !state.errorMessage.isNullOrBlank() -> {
            label = stringResource(R.string.mizu_balance_error_short)
            bgColor = c.destructiveSoft
            fgColor = c.destructive
            borderColor = c.destructive.copy(alpha = 0.38f)
        }
        !isAccountOnline && state.hasApiUrl -> {
            label = stringResource(R.string.mizu_balance_offline_short)
            bgColor = c.surfaceMuted
            fgColor = c.inkSecondary
            borderColor = c.outline
        }
        else -> {
            label = stringResource(R.string.sip_balance_label)
            bgColor = c.surfaceMuted
            fgColor = c.inkPrimary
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
                if (state.isLoading) {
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
                    .clip(RoundedCornerShape(AppRadius.md))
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
 * Isolated MizuDroid-style Balance Detail & API URL Configuration dialog for third-party SIP
 * accounts. Displays live SIP-header/API balance, lets the user tap Refresh, and provides a
 * guarded Balance API URL input with quick-insert MizuDroid placeholder chips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MizuBalanceSetupDialog(
    state: MizuBalanceUiState,
    onSaveApiUrl: (String) -> Unit,
    onRefreshNow: () -> Unit,
    onClearApiUrl: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current

    var urlInput by remember(state.accountId, state.apiUrl) { mutableStateOf(state.apiUrl) }
    var localValidationError by remember(state.accountId) { mutableStateOf<String?>(null) }

    val formattedSyncTime = remember(state.lastSyncedAtMillis) {
        if (state.lastSyncedAtMillis > 0L) {
            runCatching {
                SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(state.lastSyncedAtMillis))
            }.getOrNull()
        } else {
            null
        }
    }

    val submitUrl: () -> Unit = {
        val trimmed = urlInput.trim()
        if (trimmed.isEmpty()) {
            localValidationError = null
            onClearApiUrl()
        } else {
            val check = MizuBalanceEngine.validateAndNormalizeUrl(trimmed)
            if (check.isValid && check.normalizedUrl != null) {
                localValidationError = null
                onSaveApiUrl(check.normalizedUrl)
            } else {
                localValidationError = check.errorMessage ?: "Enter a valid https:// Balance API URL"
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("mizu_balance_setup_dialog"),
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
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.mizu_balance_dialog_title),
                            style = t.heading6,
                            color = c.inkPrimary
                        )
                        Text(
                            text = "${state.accountLabel} • ${state.username}",
                            style = t.monoCaption,
                            color = c.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mizu_balance_dialog_close")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.X,
                            contentDescription = stringResource(R.string.action_close),
                            tint = c.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Current Balance Summary Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(AppRadius.xl),
                    color = c.surfaceMuted,
                    border = BorderStroke(1.dp, c.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = when {
                                    state.isLoading -> stringResource(R.string.mizu_balance_checking)
                                    state.hasBalance -> state.balanceText.orEmpty()
                                    else -> stringResource(R.string.mizu_balance_not_detected_yet)
                                },
                                style = if (state.hasBalance) t.heading5 else t.body4,
                                color = if (state.hasBalance) c.inkPrimary else c.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val metaLine = buildString {
                                state.source?.let { append(it.label) }
                                    ?: append(stringResource(R.string.mizu_balance_auto_header_hint))
                                if (!formattedSyncTime.isNullOrBlank()) {
                                    append(" • ")
                                    append(formattedSyncTime)
                                }
                            }
                            Text(
                                text = metaLine,
                                style = t.monoCaption,
                                color = c.inkSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(AppSpacing.s75))
                        OutlinedButton(
                            onClick = onRefreshNow,
                            enabled = !state.isLoading,
                            shape = RoundedCornerShape(AppRadius.lg),
                            border = BorderStroke(1.dp, c.outline),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("mizu_balance_refresh_btn")
                        ) {
                            if (state.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = c.mint
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.mizu_balance_refresh_cta),
                                    style = t.buttonSm,
                                    color = c.inkPrimary
                                )
                            }
                        }
                    }
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.lg),
                        color = c.destructiveSoft,
                        border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = state.errorMessage,
                            style = t.body6,
                            color = c.destructive,
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75)
                        )
                    }
                }

                // Optional MizuDroid-style Balance API URL input
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)) {
                    Text(
                        text = stringResource(R.string.mizu_balance_url_label),
                        style = t.body5,
                        color = c.inkPrimary
                    )
                    Text(
                        text = stringResource(R.string.mizu_balance_url_helper),
                        style = t.caption4,
                        color = c.inkSecondary
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = {
                            urlInput = it
                            localValidationError = null
                        },
                        placeholder = {
                            Text(
                                text = "https://provider.com/balance?user=USERNAME&pass=PASSWORD",
                                style = t.monoCaption,
                                color = c.inkTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        isError = localValidationError != null,
                        supportingText = localValidationError?.let { err ->
                            {
                                Text(
                                    text = err,
                                    style = t.caption4,
                                    color = c.destructive
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitUrl() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = c.mint,
                            unfocusedBorderColor = c.outline,
                            focusedTextColor = c.inkPrimary,
                            unfocusedTextColor = c.inkPrimary,
                            cursorColor = c.mint
                        ),
                        shape = RoundedCornerShape(AppRadius.lg),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mizu_balance_url_input")
                    )

                    // Quick-insert MizuDroid placeholder chips
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                    ) {
                        MizuBalanceEngine.PLACEHOLDER_CHIPS.forEach { token ->
                            Surface(
                                shape = CircleShape,
                                color = c.surfaceMuted,
                                border = BorderStroke(1.dp, c.outline),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(CircleShape)
                                    .pressScale()
                                    .clickable {
                                        urlInput += token
                                        localValidationError = null
                                    }
                                    .testTag("mizu_placeholder_chip_$token")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "+ $token",
                                        style = t.monoCaption,
                                        color = c.inkPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.s25))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.hasApiUrl) {
                        TextButton(
                            onClick = {
                                urlInput = ""
                                localValidationError = null
                                onClearApiUrl()
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("mizu_balance_clear_url_btn")
                        ) {
                            Text(
                                text = stringResource(R.string.mizu_balance_clear_url),
                                style = t.buttonSm,
                                color = c.destructive
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = t.buttonSm,
                            color = c.inkSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.s50))
                    Button(
                        onClick = submitUrl,
                        enabled = !state.isLoading,
                        shape = RoundedCornerShape(AppRadius.lg),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("mizu_balance_save_url_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.mizu_balance_save_and_check),
                            style = t.buttonSm
                        )
                    }
                }
            }
        }
    }
}
