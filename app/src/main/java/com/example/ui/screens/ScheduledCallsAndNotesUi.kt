package com.example.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.local.CallNoteEntity
import com.example.data.local.ScheduledCallEntity
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Popup dialog opened when tapping a `Note` pill on a call log row.
 * Lets the user view, add, or remove text with two buttons: Delete and Save.
 * Saving with blank text routes through [onDelete] so the 5-second Undo toast appears identically.
 */
@Composable
fun CallNoteEditorDialog(
    note: CallNoteEntity,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onDelete: () -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    var draftText by remember(note.id, note.noteText) { mutableStateOf(note.noteText) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(AppRadius.xxl),
            color = c.surface,
            border = BorderStroke(1.dp, c.outline),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .testTag("call_note_editor_dialog")
        ) {
            Column(
                modifier = Modifier.padding(AppSpacing.s200),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(c.mintSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Note,
                                contentDescription = null,
                                tint = c.mintOnSoft,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.call_note_popup_title),
                                style = t.title2,
                                color = c.inkPrimary
                            )
                            Text(
                                text = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
                                    .format(Date(note.callTimestampMillis)),
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("call_note_dialog_close")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.X,
                            contentDescription = stringResource(R.string.action_close),
                            tint = c.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.call_note_placeholder),
                            style = t.body5,
                            color = c.inkTertiary
                        )
                    },
                    textStyle = t.body5.copy(color = c.inkPrimary),
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(AppRadius.xl),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.mint,
                        unfocusedBorderColor = c.outline,
                        focusedContainerColor = c.surfaceMuted,
                        unfocusedContainerColor = c.surfaceMuted,
                        cursorColor = c.mint
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("call_note_dialog_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                ) {
                    OutlinedButton(
                        onClick = onDelete,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, c.destructive.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = c.destructive
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("call_note_dialog_delete_button")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Trash,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_delete),
                            style = t.buttonSm
                        )
                    }

                    Button(
                        onClick = {
                            val trimmed = draftText.trim()
                            if (trimmed.isEmpty()) {
                                onDelete()
                            } else {
                                onSave(trimmed)
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.mint,
                            contentColor = c.onAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("call_note_dialog_save_button")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_save),
                            style = t.buttonSm
                        )
                    }
                }
            }
        }
    }
}

/**
 * Bottom sheet for creating or editing a scheduled call with Date, Time, Purpose Note,
 * and multi-select notification reminders (`1 hour`, `30 min`, `10 min`, `5 min` before).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleCallModalSheet(
    number: String,
    displayName: String?,
    editingSchedule: ScheduledCallEntity? = null,
    onDismiss: () -> Unit,
    onSave: (scheduledAtMillis: Long, note: String, reminderOffsetsMinutes: Set<Int>) -> Unit
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val initialCal = remember(editingSchedule?.id) {
        Calendar.getInstance().apply {
            if (editingSchedule != null) {
                timeInMillis = editingSchedule.scheduledAtMillis
            } else {
                add(Calendar.MINUTE, 30)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        }
    }

    var selectedMillis by remember(editingSchedule?.id) {
        mutableLongStateOf(initialCal.timeInMillis)
    }
    var noteText by remember(editingSchedule?.id) {
        mutableStateOf(editingSchedule?.note.orEmpty())
    }
    var selectedOffsets by remember(editingSchedule?.id) {
        mutableStateOf(
            editingSchedule?.reminderOffsetsMinutes ?: setOf(10)
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val dateFormatter = remember { SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()) }
    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }

    val pastTimeErrorText = stringResource(R.string.schedule_call_past_time_error)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.inkPrimary,
        shape = RoundedCornerShape(topStart = AppRadius.xxl, topEnd = AppRadius.xxl),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = AppSpacing.s100, bottom = AppSpacing.s50)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(c.outline)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.s200)
                .padding(bottom = AppSpacing.s200),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                        imageVector = PhosphorIcons.CalendarClock,
                        contentDescription = null,
                        tint = c.mintOnSoft,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            if (editingSchedule != null) R.string.schedule_call_edit_title
                            else R.string.schedule_call_sheet_title
                        ),
                        style = t.title2,
                        color = c.inkPrimary
                    )
                    Text(
                        text = displayName?.takeIf { it.isNotBlank() }
                            ?.let { "$it • $number" } ?: number,
                        style = t.caption4,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Quick schedule presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                val quickPresets = listOf(
                    "+15 min" to {
                        Calendar.getInstance().apply {
                            add(Calendar.MINUTE, 15)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    },
                    "+1 hour" to {
                        Calendar.getInstance().apply {
                            add(Calendar.HOUR_OF_DAY, 1)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    },
                    "Tomorrow 10 AM" to {
                        Calendar.getInstance().apply {
                            add(Calendar.DAY_OF_YEAR, 1)
                            set(Calendar.HOUR_OF_DAY, 10)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    }
                )
                quickPresets.forEach { (label, computeMillis) ->
                    Surface(
                        onClick = {
                            selectedMillis = computeMillis()
                            validationError = null
                        },
                        shape = CircleShape,
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline),
                        modifier = Modifier.pressScale()
                    ) {
                        Text(
                            text = label,
                            style = t.caption4,
                            color = c.inkPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // Date & Time picker triggers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                Surface(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(AppRadius.xl),
                    color = c.surfaceMuted,
                    border = BorderStroke(1.dp, c.outline),
                    modifier = Modifier
                        .weight(1.25f)
                        .testTag("schedule_pick_date_button")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.schedule_call_date_label),
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                        Text(
                            text = dateFormatter.format(Date(selectedMillis)),
                            style = t.buttonSm,
                            color = c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    onClick = { showTimePicker = true },
                    shape = RoundedCornerShape(AppRadius.xl),
                    color = c.surfaceMuted,
                    border = BorderStroke(1.dp, c.outline),
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("schedule_pick_time_button")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.schedule_call_time_label),
                            style = t.caption5,
                            color = c.inkSecondary
                        )
                        Text(
                            text = timeFormatter.format(Date(selectedMillis)),
                            style = t.buttonSm,
                            color = c.inkPrimary,
                            maxLines = 1
                        )
                    }
                }
            }

            if (validationError != null) {
                Text(
                    text = validationError!!,
                    style = t.caption4,
                    color = c.destructive
                )
            }

            // Note (why calling)
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)) {
                Text(
                    text = stringResource(R.string.schedule_call_note_label),
                    style = t.buttonSm,
                    color = c.inkPrimary
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.schedule_call_note_placeholder),
                            style = t.body5,
                            color = c.inkTertiary
                        )
                    },
                    textStyle = t.body5.copy(color = c.inkPrimary),
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(AppRadius.xl),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.mint,
                        unfocusedBorderColor = c.outline,
                        focusedContainerColor = c.surfaceMuted,
                        unfocusedContainerColor = c.surfaceMuted,
                        cursorColor = c.mint
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("schedule_call_note_input")
                )
            }

            // Multi-select reminder chips (1 hour, 30 min, 10 min, 5 min)
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)) {
                Text(
                    text = stringResource(R.string.schedule_call_notify_before_label),
                    style = t.buttonSm,
                    color = c.inkPrimary
                )
                Text(
                    text = stringResource(R.string.schedule_call_notify_hint),
                    style = t.caption5,
                    color = c.inkSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val options = listOf(
                        60 to stringResource(R.string.schedule_call_reminder_1h),
                        30 to stringResource(R.string.schedule_call_reminder_30m),
                        10 to stringResource(R.string.schedule_call_reminder_10m),
                        5 to stringResource(R.string.schedule_call_reminder_5m)
                    )
                    options.forEach { (minutes, label) ->
                        val isSelected = minutes in selectedOffsets
                        Surface(
                            onClick = {
                                selectedOffsets = if (isSelected) {
                                    selectedOffsets - minutes
                                } else {
                                    selectedOffsets + minutes
                                }
                            },
                            shape = CircleShape,
                            color = if (isSelected) c.mintSoft else c.surfaceMuted,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) c.mint else c.outline
                            ),
                            modifier = Modifier
                                .pressScale()
                                .testTag("schedule_offset_chip_$minutes")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = PhosphorIcons.Check,
                                        contentDescription = null,
                                        tint = c.mintOnSoft,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = label,
                                    style = t.buttonSm,
                                    color = if (isSelected) c.mintOnSoft else c.inkPrimary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.s25))

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, c.outline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = c.inkPrimary),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .testTag("schedule_call_cancel_button")
                ) {
                    Text(text = stringResource(R.string.action_cancel), style = t.buttonSm)
                }

                Button(
                    onClick = {
                        if (selectedMillis <= System.currentTimeMillis() + 5_000L) {
                            validationError = pastTimeErrorText
                            return@Button
                        }
                        onSave(selectedMillis, noteText.trim(), selectedOffsets)
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.mint,
                        contentColor = c.onAccent
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("schedule_call_save_button")
                ) {
                    Text(
                        text = stringResource(
                            if (editingSchedule != null) R.string.schedule_call_update_cta
                            else R.string.schedule_call_save_cta
                        ),
                        style = t.buttonSm
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val localCal = remember(selectedMillis) {
            Calendar.getInstance().apply { timeInMillis = selectedMillis }
        }
        val utcInitialMillis = remember(selectedMillis) {
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(
                    localCal.get(Calendar.YEAR),
                    localCal.get(Calendar.MONTH),
                    localCal.get(Calendar.DAY_OF_MONTH)
                )
            }.timeInMillis
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = utcInitialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { pickedUtc ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = pickedUtc
                            }
                            val merged = Calendar.getInstance().apply {
                                timeInMillis = selectedMillis
                                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            selectedMillis = merged.timeInMillis
                            validationError = null
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.action_ok), color = c.mint)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel), color = c.inkSecondary)
                }
            },
            colors = DatePickerDefaults.colors(containerColor = c.surface)
        ) {
            DatePicker(
                state = datePickerState,
                colors = DatePickerDefaults.colors(
                    containerColor = c.surface,
                    selectedDayContainerColor = c.mint,
                    selectedDayContentColor = c.onAccent,
                    todayDateBorderColor = c.mint,
                    todayContentColor = c.mint
                )
            )
        }
    }

    if (showTimePicker) {
        val localCal = remember(selectedMillis) {
            Calendar.getInstance().apply { timeInMillis = selectedMillis }
        }
        val timePickerState = rememberTimePickerState(
            initialHour = localCal.get(Calendar.HOUR_OF_DAY),
            initialMinute = localCal.get(Calendar.MINUTE),
            is24Hour = false
        )
        Dialog(onDismissRequest = { showTimePicker = false }) {
            Surface(
                shape = RoundedCornerShape(AppRadius.xxl),
                color = c.surface,
                border = BorderStroke(1.dp, c.outline)
            ) {
                Column(
                    modifier = Modifier.padding(AppSpacing.s200),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                ) {
                    Text(
                        text = stringResource(R.string.schedule_call_time_label),
                        style = t.title2,
                        color = c.inkPrimary,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TimePicker(
                        state = timePickerState,
                        colors = TimePickerDefaults.colors(
                            selectorColor = c.mint,
                            clockDialSelectedContentColor = c.onAccent,
                            timeSelectorSelectedContainerColor = c.mintSoft,
                            timeSelectorSelectedContentColor = c.mintOnSoft,
                            periodSelectorSelectedContainerColor = c.mintSoft,
                            periodSelectorSelectedContentColor = c.mintOnSoft
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showTimePicker = false }) {
                            Text(stringResource(R.string.action_cancel), color = c.inkSecondary)
                        }
                        TextButton(
                            onClick = {
                                val merged = Calendar.getInstance().apply {
                                    timeInMillis = selectedMillis
                                    set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                                    set(Calendar.MINUTE, timePickerState.minute)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }
                                selectedMillis = merged.timeInMillis
                                validationError = null
                                showTimePicker = false
                            }
                        ) {
                            Text(stringResource(R.string.action_ok), color = c.mint)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact card showing a scheduled call inside Call Details, Contact Details, or Settings.
 */
@Composable
fun ScheduledCallCardRow(
    item: ScheduledCallEntity,
    showCallerHeader: Boolean,
    onCallNow: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val dateTimeText = remember(item.scheduledAtMillis) {
        SimpleDateFormat("EEE, dd MMM • hh:mm a", Locale.getDefault())
            .format(Date(item.scheduledAtMillis))
    }
    val remindersLabel = remember(item.reminderOffsetsCsv) {
        formatReminderOffsetsSummary(item.reminderOffsetsMinutes)
    }
    val isPast = item.isCompleted || item.scheduledAtMillis < System.currentTimeMillis()

    Surface(
        shape = RoundedCornerShape(AppRadius.xl),
        color = c.surface,
        border = BorderStroke(1.dp, if (isPast) c.outline else c.mint.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("scheduled_call_card_${item.id}")
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.s200),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (isPast) c.surfaceMuted else c.mintSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.CalendarClock,
                            contentDescription = null,
                            tint = if (isPast) c.inkSecondary else c.mintOnSoft,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        if (showCallerHeader) {
                            Text(
                                text = item.title,
                                style = t.title3,
                                color = c.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = dateTimeText,
                                style = t.caption4,
                                color = if (isPast) c.inkSecondary else c.mintOnSoft,
                                fontWeight = FontWeight.Medium
                            )
                        } else {
                            Text(
                                text = dateTimeText,
                                style = t.buttonSm,
                                color = if (isPast) c.inkSecondary else c.inkPrimary
                            )
                            Text(
                                text = remindersLabel,
                                style = t.caption5,
                                color = c.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showCallerHeader) {
                        IconButton(
                            onClick = onCallNow,
                            modifier = Modifier.testTag("scheduled_call_now_${item.id}")
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Phone,
                                contentDescription = stringResource(R.string.action_call),
                                tint = c.mint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("scheduled_call_edit_${item.id}")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.PencilSimple,
                            contentDescription = stringResource(R.string.action_edit),
                            tint = c.inkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("scheduled_call_delete_${item.id}")
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.Trash,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = c.destructive,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (showCallerHeader) {
                Text(
                    text = "${item.number} • $remindersLabel",
                    style = t.caption5,
                    color = c.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.note.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(AppRadius.md),
                    color = c.surfaceMuted
                ) {
                    Text(
                        text = item.note,
                        style = t.body6,
                        color = c.inkPrimary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75)
                    )
                }
            }
        }
    }
}

/**
 * Full Settings sub-screen listing all Upcoming and Past scheduled calls with Call, Edit, and Cancel.
 */
@Composable
fun ScheduledCallsSettingsScreen(
    scheduledCalls: List<ScheduledCallEntity>,
    onBack: () -> Unit,
    onCallNow: (ScheduledCallEntity) -> Unit,
    onUpdateSchedule: (ScheduledCallEntity, Long, String, Set<Int>) -> Unit,
    onDeleteSchedule: (ScheduledCallEntity) -> Unit
) {
    BackHandler(onBack = onBack)

    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    var editingTarget by remember { mutableStateOf<ScheduledCallEntity?>(null) }

    val now = System.currentTimeMillis()
    val upcoming = remember(scheduledCalls, now) {
        scheduledCalls
            .filter { !it.isCompleted && it.scheduledAtMillis >= now - 60_000L }
            .sortedBy { it.scheduledAtMillis }
    }
    val past = remember(scheduledCalls, now) {
        scheduledCalls
            .filter { it.isCompleted || it.scheduledAtMillis < now - 60_000L }
            .sortedByDescending { it.scheduledAtMillis }
    }

    Box(
        modifier = Modifier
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("scheduled_calls_back_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.ArrowLeft,
                        contentDescription = "Back",
                        tint = c.inkPrimary
                    )
                }
                Text(
                    text = stringResource(R.string.settings_scheduled_calls_title),
                    style = t.title2,
                    color = c.inkPrimary
                )
            }
            HorizontalDivider(color = c.outline)

            if (scheduledCalls.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(AppSpacing.s300),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(c.mintSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.CalendarClock,
                                contentDescription = null,
                                tint = c.mintOnSoft,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.scheduled_calls_empty_title),
                            style = t.title3,
                            color = c.inkPrimary
                        )
                        Text(
                            text = stringResource(R.string.scheduled_calls_empty_subtitle),
                            style = t.body6,
                            color = c.inkSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(AppSpacing.s200),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                ) {
                    if (upcoming.isNotEmpty()) {
                        item(key = "header_upcoming") {
                            Text(
                                text = stringResource(R.string.schedule_call_section_upcoming),
                                style = t.buttonSm,
                                color = c.inkSecondary,
                                modifier = Modifier.padding(bottom = AppSpacing.s25)
                            )
                        }
                        items(upcoming, key = { "up_${it.id}" }) { item ->
                            ScheduledCallCardRow(
                                item = item,
                                showCallerHeader = true,
                                onCallNow = { onCallNow(item) },
                                onEdit = { editingTarget = item },
                                onDelete = { onDeleteSchedule(item) }
                            )
                        }
                    }

                    if (past.isNotEmpty()) {
                        item(key = "header_past") {
                            Text(
                                text = stringResource(R.string.schedule_call_section_past),
                                style = t.buttonSm,
                                color = c.inkSecondary,
                                modifier = Modifier.padding(
                                    top = if (upcoming.isNotEmpty()) AppSpacing.s100 else 0.dp,
                                    bottom = AppSpacing.s25
                                )
                            )
                        }
                        items(past, key = { "past_${it.id}" }) { item ->
                            ScheduledCallCardRow(
                                item = item,
                                showCallerHeader = true,
                                onCallNow = { onCallNow(item) },
                                onEdit = { editingTarget = item },
                                onDelete = { onDeleteSchedule(item) }
                            )
                        }
                    }
                }
            }
        }
    }

    editingTarget?.let { target ->
        ScheduleCallModalSheet(
            number = target.number,
            displayName = target.displayName,
            editingSchedule = target,
            onDismiss = { editingTarget = null },
            onSave = { scheduledAtMillis, note, offsets ->
                onUpdateSchedule(target, scheduledAtMillis, note, offsets)
                editingTarget = null
            }
        )
    }
}

fun formatReminderOffsetsSummary(offsets: Set<Int>): String {
    val parts = offsets.sortedDescending().map { min ->
        when (min) {
            60 -> "1h"
            30 -> "30m"
            10 -> "10m"
            5 -> "5m"
            else -> "${min}m"
        }
    }
    return if (parts.isEmpty()) {
        "Notify at exact time"
    } else {
        "Notify ${parts.joinToString(", ")} before + on time"
    }
}
