package com.clros.ui.screens

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clros.R
import com.clros.data.backup.BackupFileEntry
import com.clros.data.backup.BackupFileNameFormatter
import com.clros.data.backup.BackupRestoreMode
import com.clros.data.backup.BackupUiState
import com.clros.ui.components.BackupDeleteConfirmDialog
import com.clros.ui.components.BackupRestoreModeDialog
import com.clros.ui.components.BackupSetPasswordDialog
import com.clros.ui.components.BackupUnlockPasswordDialog
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupRestoreScreen(
    state: BackupUiState,
    onBack: () -> Unit,
    onToggleCallLogs: (Boolean) -> Unit,
    onToggleSipAccounts: (Boolean) -> Unit,
    onToggleAppSettings: (Boolean) -> Unit,
    onBaseNameChange: (String) -> Unit,
    onChooseFolder: () -> Unit,
    onResetFolder: () -> Unit,
    onOpenCreatePasswordDialog: () -> Unit,
    onDismissCreatePasswordDialog: () -> Unit,
    onConfirmBackupPassword: (String) -> Unit,
    onRefreshList: () -> Unit,
    onPickExternalBackup: () -> Unit,
    onRequestUnlockBackup: (BackupFileEntry) -> Unit,
    onDismissUnlockDialog: () -> Unit,
    onSubmitUnlockPassword: (String) -> Unit,
    onDismissRestoreModeDialog: () -> Unit,
    onConfirmRestoreMode: (BackupRestoreMode) -> Unit,
    onRequestDeleteBackup: (BackupFileEntry) -> Unit,
    onDismissDeleteDialog: () -> Unit,
    onConfirmDeleteBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    val previewName = remember(state.baseNameInput) {
        BackupFileNameFormatter.formatTimestampedFileName(state.baseNameInput)
    }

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
                        .testTag("backup_restore_back_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.ArrowLeft,
                        contentDescription = stringResource(R.string.diagnostic_logs_back_cd),
                        tint = c.inkPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.s50))
                Text(
                    text = stringResource(R.string.backup_restore_title),
                    style = t.heading6,
                    color = c.inkPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onRefreshList,
                    enabled = !state.isLoadingList && !state.isBusy,
                    modifier = Modifier
                        .size(48.dp)
                        .pressScale()
                        .testTag("backup_refresh_list_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.ArrowsClockwise,
                        contentDescription = stringResource(R.string.backup_refresh_list_cd),
                        tint = c.inkSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                // Section 1: Create Backup Card
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_create_card"),
                    shape = RoundedCornerShape(AppRadius.xxl),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = metrics.cardPaddingHorizontal,
                                vertical = metrics.cardPaddingVertical
                            ),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.backup_create_section_title),
                                style = t.heading6,
                                color = c.inkPrimary
                            )
                            Text(
                                text = stringResource(R.string.backup_create_section_desc),
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)) {
                            BackupCategoryCheckboxRow(
                                title = stringResource(R.string.backup_category_call_logs),
                                subtitle = stringResource(R.string.backup_category_call_logs_desc),
                                checked = state.categories.callLogs,
                                onCheckedChange = onToggleCallLogs,
                                testTag = "backup_checkbox_call_logs"
                            )
                            HorizontalDivider(color = c.outline.copy(alpha = 0.7f))
                            BackupCategoryCheckboxRow(
                                title = stringResource(R.string.backup_category_sip_accounts),
                                subtitle = stringResource(R.string.backup_category_sip_accounts_desc),
                                checked = state.categories.sipAccounts,
                                onCheckedChange = onToggleSipAccounts,
                                testTag = "backup_checkbox_sip_accounts"
                            )
                            HorizontalDivider(color = c.outline.copy(alpha = 0.7f))
                            BackupCategoryCheckboxRow(
                                title = stringResource(R.string.backup_category_app_settings),
                                subtitle = stringResource(R.string.backup_category_app_settings_desc),
                                checked = state.categories.appSettings,
                                onCheckedChange = onToggleAppSettings,
                                testTag = "backup_checkbox_app_settings"
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = state.baseNameInput,
                                onValueChange = onBaseNameChange,
                                label = { Text(stringResource(R.string.backup_filename_label)) },
                                singleLine = true,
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
                                    .testTag("backup_filename_input")
                            )
                            Text(
                                text = stringResource(R.string.backup_filename_preview, previewName),
                                style = t.monoCaption,
                                color = c.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("backup_filename_preview")
                            )
                        }

                        // Save Location Selector
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_location_card"),
                            shape = RoundedCornerShape(AppRadius.lg),
                            color = c.surfaceMuted,
                            border = BorderStroke(1.dp, c.outline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.FolderOpen,
                                        contentDescription = null,
                                        tint = c.mintOnSoft,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.backup_location_label),
                                            style = t.caption3,
                                            color = c.inkPrimary
                                        )
                                        Text(
                                            text = stringResource(
                                                if (state.locationConfig.isCustomFolder) {
                                                    R.string.backup_location_custom
                                                } else {
                                                    R.string.backup_location_default
                                                },
                                                state.locationConfig.displayLocation
                                            ),
                                            style = t.caption5,
                                            color = c.inkSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("backup_location_display")
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onChooseFolder,
                                        enabled = !state.isBusy,
                                        shape = RoundedCornerShape(AppRadius.lg),
                                        border = BorderStroke(1.dp, c.outline),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .pressScale()
                                            .testTag("backup_choose_folder_btn")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.backup_location_choose),
                                            style = t.buttonSm,
                                            color = c.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (state.locationConfig.isCustomFolder) {
                                        TextButton(
                                            onClick = onResetFolder,
                                            enabled = !state.isBusy,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("backup_reset_folder_btn")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.backup_location_reset),
                                                style = t.buttonSm,
                                                color = c.mint
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Lock,
                                contentDescription = null,
                                tint = c.inkSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.backup_password_required_note),
                                style = t.caption5,
                                color = c.inkSecondary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        state.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                            Text(
                                text = err,
                                style = t.caption5,
                                color = c.destructive,
                                modifier = Modifier.testTag("backup_error_banner")
                            )
                        }

                        Button(
                            onClick = onOpenCreatePasswordDialog,
                            enabled = state.categories.hasAnySelected && !state.isBusy,
                            shape = RoundedCornerShape(AppRadius.xl),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.mint,
                                contentColor = c.onAccent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .pressScale()
                                .testTag("backup_create_button")
                        ) {
                            if (state.isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = c.onAccent
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = stringResource(R.string.backup_create_cta),
                                style = t.buttonMd
                            )
                        }
                    }
                }

                // Section 2: Previous Backups & External Import
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_previous_card"),
                    shape = RoundedCornerShape(AppRadius.xxl),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = metrics.cardPaddingHorizontal,
                                vertical = metrics.cardPaddingVertical
                            ),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.backup_previous_section_title),
                                style = t.heading6,
                                color = c.inkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = onPickExternalBackup,
                                enabled = !state.isBusy,
                                shape = RoundedCornerShape(AppRadius.lg),
                                border = BorderStroke(1.dp, c.outline),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .pressScale()
                                    .testTag("backup_browse_external_btn")
                            ) {
                                Text(
                                    text = stringResource(R.string.backup_pick_external_cta),
                                    style = t.caption3,
                                    color = c.inkPrimary
                                )
                            }
                        }

                        state.customFolderWarning?.takeIf { it.isNotBlank() }?.let { warn ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(AppRadius.lg),
                                color = c.warningSoft,
                                border = BorderStroke(1.dp, c.warning.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = warn,
                                    style = t.caption5,
                                    color = c.warning,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }

                        if (state.isLoadingList) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = AppSpacing.s100),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = c.mint
                                )
                            }
                        } else if (state.previousBackups.isEmpty()) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("backup_previous_empty"),
                                shape = RoundedCornerShape(AppRadius.lg),
                                color = c.surfaceMuted,
                                border = BorderStroke(1.dp, c.outline)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(AppSpacing.s100),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.backup_empty_title),
                                        style = t.body4,
                                        color = c.inkPrimary
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.backup_empty_desc,
                                            state.locationConfig.displayLocation
                                        ),
                                        style = t.caption5,
                                        color = c.inkSecondary
                                    )
                                }
                            }
                        } else {
                            state.previousBackups.forEachIndexed { idx, entry ->
                                val sizeText = remember(entry.sizeBytes) {
                                    Formatter.formatShortFileSize(context, entry.sizeBytes.coerceAtLeast(0L))
                                }
                                val dateText = remember(entry.lastModifiedMillis) {
                                    runCatching {
                                        SimpleDateFormat("MMM d, yyyy • hh:mm a", Locale.getDefault())
                                            .format(Date(entry.lastModifiedMillis))
                                    }.getOrDefault("")
                                }
                                PreviousBackupEntryCard(
                                    entry = entry,
                                    sizeText = sizeText,
                                    dateText = dateText,
                                    enabled = !state.isBusy,
                                    onRestore = { onRequestUnlockBackup(entry) },
                                    onDelete = { onRequestDeleteBackup(entry) },
                                    testTagIndex = idx
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }

    if (state.showCreatePasswordDialog) {
        BackupSetPasswordDialog(
            isBusy = state.isBusy,
            onDismiss = onDismissCreatePasswordDialog,
            onConfirmPassword = onConfirmBackupPassword
        )
    }

    state.pendingUnlockTarget?.let { unlockTarget ->
        BackupUnlockPasswordDialog(
            entry = unlockTarget,
            isBusy = state.isBusy,
            errorMessage = state.unlockErrorMessage,
            onDismiss = onDismissUnlockDialog,
            onUnlock = onSubmitUnlockPassword
        )
    }

    state.pendingRestoreCandidate?.let { candidate ->
        BackupRestoreModeDialog(
            candidate = candidate,
            isBusy = state.isBusy,
            onDismiss = onDismissRestoreModeDialog,
            onSelectMode = onConfirmRestoreMode
        )
    }

    state.pendingDeleteTarget?.let { deleteTarget ->
        BackupDeleteConfirmDialog(
            entry = deleteTarget,
            onDismiss = onDismissDeleteDialog,
            onConfirmDelete = onConfirmDeleteBackup
        )
    }
}

@Composable
private fun BackupCategoryCheckboxRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(AppRadius.md))
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = onCheckedChange
            )
            .padding(vertical = AppSpacing.s25)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
                checkedColor = c.mint,
                uncheckedColor = c.inkSecondary,
                checkmarkColor = c.onAccent
            )
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = t.body3,
                color = c.inkPrimary
            )
            Text(
                text = subtitle,
                style = t.caption5,
                color = c.inkSecondary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreviousBackupEntryCard(
    entry: BackupFileEntry,
    sizeText: String,
    dateText: String,
    enabled: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    testTagIndex: Int
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val meta = entry.metadata
    val chips = buildList {
        if (meta != null) {
            if (meta.categories.callLogs) add("${meta.callLogCount} logs")
            if (meta.categories.sipAccounts) add("${meta.sipAccountCount} SIP")
            if (meta.categories.appSettings) add("Settings")
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("backup_entry_card_$testTagIndex"),
        shape = RoundedCornerShape(AppRadius.xl),
        color = c.surfaceMuted,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = entry.fileName,
                        style = t.body4,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOf(dateText, sizeText).filter { it.isNotBlank() }.joinToString(" • "),
                        style = t.caption5,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDelete,
                    enabled = enabled,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("backup_entry_delete_$testTagIndex")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.Trash,
                        contentDescription = stringResource(R.string.backup_delete_cd),
                        tint = c.destructive,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (entry.isCorruptOrUnsupported || chips.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (entry.isCorruptOrUnsupported) {
                        Surface(
                            shape = CircleShape,
                            color = c.destructiveSoft,
                            border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = stringResource(R.string.backup_corrupt_badge),
                                style = t.monoCaption,
                                color = c.destructive,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    } else {
                        chips.forEach { label ->
                            Surface(
                                shape = CircleShape,
                                color = c.surface,
                                border = BorderStroke(1.dp, c.outline)
                            ) {
                                Text(
                                    text = label,
                                    style = t.monoCaption,
                                    color = c.inkSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (!entry.isCorruptOrUnsupported) {
                Button(
                    onClick = onRestore,
                    enabled = enabled,
                    shape = RoundedCornerShape(AppRadius.lg),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.mintSoft,
                        contentColor = c.mintOnSoft
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .pressScale()
                        .testTag("backup_entry_restore_$testTagIndex")
                ) {
                    Text(
                        text = stringResource(R.string.backup_restore_cta),
                        style = t.buttonSm
                    )
                }
            }
        }
    }
}
