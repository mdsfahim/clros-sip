package com.clros.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.clros.R
import com.clros.data.backup.BackupFileEntry
import com.clros.data.backup.BackupRestoreCandidate
import com.clros.data.backup.BackupRestoreMode
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale

@Composable
fun BackupSetPasswordDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmPassword: (String) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val minLengthMsg = stringResource(R.string.backup_password_min_length_error)
    val mismatchMsg = stringResource(R.string.backup_password_mismatch_error)

    Dialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("backup_set_password_dialog"),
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
                            imageVector = PhosphorIcons.Lock,
                            contentDescription = null,
                            tint = c.mintOnSoft,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.backup_password_dialog_title),
                        style = t.heading6,
                        color = c.inkPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = stringResource(R.string.backup_password_dialog_desc),
                    style = t.caption5,
                    color = c.inkSecondary
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        validationError = null
                    },
                    label = { Text(stringResource(R.string.backup_password_label)) },
                    singleLine = true,
                    enabled = !isBusy,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassword = !showPassword },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("backup_set_password_toggle")
                        ) {
                            Icon(
                                imageVector = if (showPassword) PhosphorIcons.EyeSlash else PhosphorIcons.Eye,
                                contentDescription = stringResource(
                                    if (showPassword) R.string.backup_password_hide_cd else R.string.backup_password_show_cd
                                ),
                                tint = c.inkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.mint,
                        unfocusedBorderColor = c.outline,
                        focusedLabelColor = c.mint,
                        unfocusedLabelColor = c.inkSecondary,
                        focusedTextColor = c.inkPrimary,
                        unfocusedTextColor = c.inkPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_set_password_input")
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        validationError = null
                    },
                    label = { Text(stringResource(R.string.backup_password_confirm_label)) },
                    singleLine = true,
                    enabled = !isBusy,
                    visualTransformation = if (showConfirm) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = { showConfirm = !showConfirm },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("backup_confirm_password_toggle")
                        ) {
                            Icon(
                                imageVector = if (showConfirm) PhosphorIcons.EyeSlash else PhosphorIcons.Eye,
                                contentDescription = stringResource(
                                    if (showConfirm) R.string.backup_password_hide_cd else R.string.backup_password_show_cd
                                ),
                                tint = c.inkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.mint,
                        unfocusedBorderColor = c.outline,
                        focusedLabelColor = c.mint,
                        unfocusedLabelColor = c.inkSecondary,
                        focusedTextColor = c.inkPrimary,
                        unfocusedTextColor = c.inkPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_confirm_password_input")
                )

                validationError?.let { err ->
                    Text(
                        text = err,
                        style = t.caption5,
                        color = c.destructive,
                        modifier = Modifier.testTag("backup_set_password_error")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isBusy,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("backup_set_password_cancel")
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = t.buttonSm,
                            color = c.inkSecondary
                        )
                    }
                    Button(
                        onClick = {
                            when {
                                password.length < 4 -> validationError = minLengthMsg
                                password != confirmPassword -> validationError = mismatchMsg
                                else -> onConfirmPassword(password)
                            }
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(AppRadius.xl),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("backup_set_password_confirm")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = c.onAccent
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.backup_create_cta),
                                style = t.buttonSm
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BackupUnlockPasswordDialog(
    entry: BackupFileEntry,
    isBusy: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onUnlock: (String) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    var password by remember(entry.uriString) { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("backup_unlock_password_dialog"),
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
                            imageVector = PhosphorIcons.Lock,
                            contentDescription = null,
                            tint = c.mintOnSoft,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.backup_restore_password_title),
                        style = t.heading6,
                        color = c.inkPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = stringResource(R.string.backup_restore_password_desc, entry.fileName),
                    style = t.caption5,
                    color = c.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.backup_password_label)) },
                    singleLine = true,
                    enabled = !isBusy,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassword = !showPassword },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("backup_unlock_password_toggle")
                        ) {
                            Icon(
                                imageVector = if (showPassword) PhosphorIcons.EyeSlash else PhosphorIcons.Eye,
                                contentDescription = stringResource(
                                    if (showPassword) R.string.backup_password_hide_cd else R.string.backup_password_show_cd
                                ),
                                tint = c.inkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.mint,
                        unfocusedBorderColor = c.outline,
                        focusedLabelColor = c.mint,
                        unfocusedLabelColor = c.inkSecondary,
                        focusedTextColor = c.inkPrimary,
                        unfocusedTextColor = c.inkPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_unlock_password_input")
                )

                errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                    Text(
                        text = err,
                        style = t.caption5,
                        color = c.destructive,
                        modifier = Modifier.testTag("backup_unlock_error_text")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isBusy,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("backup_unlock_cancel")
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = t.buttonSm,
                            color = c.inkSecondary
                        )
                    }
                    Button(
                        onClick = { onUnlock(password) },
                        enabled = !isBusy && password.isNotEmpty(),
                        shape = RoundedCornerShape(AppRadius.xl),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pressScale()
                            .testTag("backup_unlock_confirm")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = c.onAccent
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.backup_unlock_cta),
                                style = t.buttonSm
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupRestoreModeDialog(
    candidate: BackupRestoreCandidate,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSelectMode: (BackupRestoreMode) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val payload = candidate.payload
    val summaryChips = buildList {
        if (payload.categories.callLogs) add("${payload.callLogs.size} call log(s)")
        if (payload.categories.sipAccounts) add("${payload.sipAccounts.size} SIP account(s)")
        if (payload.categories.appSettings && payload.appSettings != null) add("App settings")
    }

    Dialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("backup_restore_mode_dialog"),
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
                Text(
                    text = stringResource(R.string.backup_restore_mode_title),
                    style = t.heading6,
                    color = c.inkPrimary
                )
                Text(
                    text = candidate.entry.fileName,
                    style = t.monoCaption,
                    color = c.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (summaryChips.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        summaryChips.forEach { label ->
                            Surface(
                                shape = CircleShape,
                                color = c.mintSoft,
                                border = BorderStroke(1.dp, c.mint.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = label,
                                    style = t.caption3,
                                    color = c.mintOnSoft,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.backup_restore_mode_desc),
                    style = t.caption5,
                    color = c.inkSecondary
                )

                RestoreModeOptionCard(
                    title = stringResource(R.string.backup_restore_mode_merge),
                    description = stringResource(R.string.backup_restore_mode_merge_desc),
                    isDestructive = false,
                    enabled = !isBusy,
                    onClick = { onSelectMode(BackupRestoreMode.MERGE) },
                    testTag = "backup_restore_merge_btn"
                )

                RestoreModeOptionCard(
                    title = stringResource(R.string.backup_restore_mode_replace),
                    description = stringResource(R.string.backup_restore_mode_replace_desc),
                    isDestructive = true,
                    enabled = !isBusy,
                    onClick = { onSelectMode(BackupRestoreMode.REPLACE) },
                    testTag = "backup_restore_replace_btn"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isBusy,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("backup_restore_mode_cancel")
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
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
private fun RestoreModeOptionCard(
    title: String,
    description: String,
    isDestructive: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(AppRadius.xl))
            .pressScale()
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(AppRadius.xl),
        color = if (isDestructive) c.destructiveSoft.copy(alpha = 0.45f) else c.mintSoft.copy(alpha = 0.55f),
        border = BorderStroke(
            1.dp,
            if (isDestructive) c.destructive.copy(alpha = 0.45f) else c.mint.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = t.body3,
                color = if (isDestructive) c.destructive else c.mintOnSoft
            )
            Text(
                text = description,
                style = t.caption5,
                color = c.inkSecondary
            )
        }
    }
}

@Composable
fun BackupDeleteConfirmDialog(
    entry: BackupFileEntry,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Text(
                text = stringResource(R.string.backup_delete_confirm_title),
                style = t.heading6,
                color = c.inkPrimary
            )
        },
        text = {
            Text(
                text = stringResource(R.string.backup_delete_confirm_desc, entry.fileName),
                style = t.body4,
                color = c.inkSecondary
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirmDelete,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("backup_delete_confirm_btn")
            ) {
                Text(
                    text = stringResource(R.string.action_delete),
                    style = t.buttonSm,
                    color = c.destructive
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("backup_delete_cancel_btn")
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = t.buttonSm,
                    color = c.inkSecondary
                )
            }
        }
    )
}
