package com.clros.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.clros.R
import com.clros.diagnostics.DiagnosticErrorLogger
import com.clros.diagnostics.DiagnosticLogEntry
import com.clros.diagnostics.DiagnosticLogSeverity
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppDisplayMetrics
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.PhosphorIcons
import com.clros.ui.theme.pressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class DiagnosticLogFilter {
    ALL,
    CRASH,
    ERROR,
    WARN
}

@Composable
fun DiagnosticLogsScreen(
    onBack: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    val loggingEnabled by DiagnosticErrorLogger.isEnabled.collectAsStateWithLifecycle()
    val entries by DiagnosticErrorLogger.entries.collectAsStateWithLifecycle()

    var selectedFilter by remember { mutableStateOf(DiagnosticLogFilter.ALL) }
    var showClearDialog by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            DiagnosticErrorLogger.reloadFromDisk()
        }
    }

    val crashCount = remember(entries) { entries.count { it.severity == DiagnosticLogSeverity.CRASH } }
    val errorCount = remember(entries) { entries.count { it.severity == DiagnosticLogSeverity.ERROR } }
    val warnCount = remember(entries) { entries.count { it.severity == DiagnosticLogSeverity.WARN } }

    val filteredEntries = remember(entries, selectedFilter) {
        when (selectedFilter) {
            DiagnosticLogFilter.ALL -> entries
            DiagnosticLogFilter.CRASH -> entries.filter { it.severity == DiagnosticLogSeverity.CRASH }
            DiagnosticLogFilter.ERROR -> entries.filter { it.severity == DiagnosticLogSeverity.ERROR }
            DiagnosticLogFilter.WARN -> entries.filter { it.severity == DiagnosticLogSeverity.WARN }
        }
    }

    val cardRadius = AppRadius.xxl
    val nestedIconRadius = AppRadius.nested(cardRadius, metrics.cardPaddingHorizontal)
    val shareErrorMsg = stringResource(R.string.diagnostic_logs_share_failed)
    val clearedMsg = stringResource(R.string.diagnostic_logs_cleared_toast)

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
            // Top Bar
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
                        .testTag("diagnostic_logs_back_button")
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
                    text = stringResource(R.string.settings_diagnostic_logs_title),
                    style = t.heading6,
                    color = c.inkPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (entries.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = if (crashCount > 0 || errorCount > 0) c.destructiveSoft else c.warningSoft
                    ) {
                        Text(
                            text = "${entries.size}",
                            style = t.monoCaption,
                            color = if (crashCount > 0 || errorCount > 0) c.destructive else c.warning,
                            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s50)
                        )
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.s75))
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = metrics.horizontalGutter,
                    end = metrics.horizontalGutter,
                    top = AppSpacing.s50,
                    bottom = AppSpacing.s200
                ),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
            ) {
                // Master toggle card
                item(key = "toggle_card") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(cardRadius))
                            .toggleable(
                                value = loggingEnabled,
                                role = Role.Switch,
                                onValueChange = { next ->
                                    DiagnosticErrorLogger.setEnabled(context, next)
                                }
                            )
                            .testTag("diagnostic_logs_toggle_row"),
                        shape = RoundedCornerShape(cardRadius),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 68.dp)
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
                                    .background(if (loggingEnabled) c.mintSoft else c.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = PhosphorIcons.Note,
                                    contentDescription = null,
                                    tint = if (loggingEnabled) c.mintOnSoft else c.inkSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s100))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.diagnostic_logs_toggle_title),
                                    style = t.body3,
                                    color = c.inkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.diagnostic_logs_toggle_desc),
                                    style = t.caption5,
                                    color = c.inkSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(AppSpacing.s75))
                            Switch(
                                checked = loggingEnabled,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = c.onAccent,
                                    checkedTrackColor = c.mint,
                                    uncheckedThumbColor = c.inkSecondary,
                                    uncheckedTrackColor = c.surfaceMuted,
                                    uncheckedBorderColor = c.outline
                                ),
                                modifier = Modifier.testTag("diagnostic_logs_toggle_switch")
                            )
                        }
                    }
                }

                // Action Buttons Row (Share as .txt + Clear)
                item(key = "actions_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        Button(
                            onClick = {
                                if (isExporting) return@Button
                                isExporting = true
                                scope.launch {
                                    val shareIntent = withContext(Dispatchers.IO) {
                                        runCatching {
                                            DiagnosticErrorLogger.buildShareTxtIntent(context)
                                        }.getOrNull()
                                    }
                                    isExporting = false
                                    if (shareIntent != null) {
                                        runCatching {
                                            context.startActivity(shareIntent)
                                        }.onFailure {
                                            onNotify(shareErrorMsg)
                                        }
                                    } else {
                                        onNotify(shareErrorMsg)
                                    }
                                }
                            },
                            enabled = !isExporting,
                            shape = RoundedCornerShape(AppRadius.xl),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.mint,
                                contentColor = c.onAccent
                            ),
                            contentPadding = PaddingValues(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .pressScale()
                                .testTag("diagnostic_logs_share_button")
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.ShareNetwork,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.s75))
                            Text(
                                text = stringResource(R.string.diagnostic_logs_share_txt_button),
                                style = t.body4
                            )
                        }

                        OutlinedButton(
                            onClick = { showClearDialog = true },
                            enabled = entries.isNotEmpty(),
                            shape = RoundedCornerShape(AppRadius.xl),
                            border = BorderStroke(
                                1.dp,
                                if (entries.isNotEmpty()) c.destructive.copy(alpha = 0.45f) else c.outline
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (entries.isNotEmpty()) c.destructive else c.inkTertiary
                            ),
                            contentPadding = PaddingValues(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
                            modifier = Modifier
                                .heightIn(min = 50.dp)
                                .testTag("diagnostic_logs_clear_button")
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.Trash,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(AppSpacing.s50))
                            Text(
                                text = stringResource(R.string.diagnostic_logs_clear_button),
                                style = t.body4
                            )
                        }
                    }
                }

                // Privacy notice pill
                item(key = "privacy_note") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.xl),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.ShieldCheck,
                                contentDescription = null,
                                tint = c.mintOnSoft,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.diagnostic_logs_privacy_note),
                                style = t.caption5,
                                color = c.inkSecondary
                            )
                        }
                    }
                }

                // Severity Filter Chips
                item(key = "filter_chips") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
                    ) {
                        DiagnosticFilterChip(
                            label = stringResource(R.string.diagnostic_logs_filter_all, entries.size),
                            selected = selectedFilter == DiagnosticLogFilter.ALL,
                            onClick = { selectedFilter = DiagnosticLogFilter.ALL },
                            testTag = "diagnostic_logs_filter_all"
                        )
                        DiagnosticFilterChip(
                            label = stringResource(R.string.diagnostic_logs_filter_crashes, crashCount),
                            selected = selectedFilter == DiagnosticLogFilter.CRASH,
                            onClick = { selectedFilter = DiagnosticLogFilter.CRASH },
                            testTag = "diagnostic_logs_filter_crashes"
                        )
                        DiagnosticFilterChip(
                            label = stringResource(R.string.diagnostic_logs_filter_errors, errorCount),
                            selected = selectedFilter == DiagnosticLogFilter.ERROR,
                            onClick = { selectedFilter = DiagnosticLogFilter.ERROR },
                            testTag = "diagnostic_logs_filter_errors"
                        )
                        DiagnosticFilterChip(
                            label = stringResource(R.string.diagnostic_logs_filter_warnings, warnCount),
                            selected = selectedFilter == DiagnosticLogFilter.WARN,
                            onClick = { selectedFilter = DiagnosticLogFilter.WARN },
                            testTag = "diagnostic_logs_filter_warnings"
                        )
                    }
                }

                // Empty State OR Log Entries
                if (filteredEntries.isEmpty()) {
                    item(key = "empty_state") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = AppSpacing.s75)
                                .testTag("diagnostic_logs_empty_state"),
                            shape = RoundedCornerShape(cardRadius),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.outline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s300),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(c.mintSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.CheckCircle,
                                        contentDescription = null,
                                        tint = c.mintOnSoft,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Text(
                                    text = if (entries.isEmpty()) {
                                        stringResource(R.string.diagnostic_logs_empty_title)
                                    } else {
                                        stringResource(R.string.diagnostic_logs_filter_empty_title)
                                    },
                                    style = t.body3,
                                    color = c.inkPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (entries.isEmpty()) {
                                        stringResource(R.string.diagnostic_logs_empty_desc)
                                    } else {
                                        stringResource(R.string.diagnostic_logs_filter_empty_desc)
                                    },
                                    style = t.caption5,
                                    color = c.inkSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filteredEntries,
                        key = { _, item -> item.id }
                    ) { index, entry ->
                        DiagnosticLogEntryCard(
                            entry = entry,
                            cardRadius = cardRadius,
                            modifier = Modifier.testTag("diagnostic_log_entry_$index")
                        )
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = c.surface,
            title = {
                Text(
                    text = stringResource(R.string.diagnostic_logs_clear_confirm_title),
                    style = t.heading6,
                    color = c.inkPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.diagnostic_logs_clear_confirm_desc),
                    style = t.body4,
                    color = c.inkSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        DiagnosticErrorLogger.clearLogs()
                        onNotify(clearedMsg)
                    },
                    modifier = Modifier.testTag("diagnostic_logs_clear_confirm_button")
                ) {
                    Text(
                        text = stringResource(R.string.diagnostic_logs_clear_button),
                        color = c.destructive,
                        style = t.body4
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = c.inkSecondary,
                        style = t.body4
                    )
                }
            }
        )
    }
}

@Composable
private fun DiagnosticFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) c.mintSoft else c.surface,
        border = BorderStroke(1.dp, if (selected) c.mint else c.outline),
        modifier = Modifier
            .heightIn(min = 40.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s75),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = t.caption3,
                color = if (selected) c.mintOnSoft else c.inkSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DiagnosticLogEntryCard(
    entry: DiagnosticLogEntry,
    cardRadius: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current
    var expanded by remember(entry.id) { mutableStateOf(false) }

    val (badgeBg, badgeFg) = when (entry.severity) {
        DiagnosticLogSeverity.CRASH -> c.destructive to c.onAccent
        DiagnosticLogSeverity.ERROR -> c.destructiveSoft to c.destructive
        DiagnosticLogSeverity.WARN -> c.warningSoft to c.warning
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cardRadius),
        color = c.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (entry.severity == DiagnosticLogSeverity.CRASH) c.destructive.copy(alpha = 0.45f) else c.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = metrics.cardPaddingHorizontal,
                    vertical = metrics.cardPaddingVertical
                ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s50)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s50)
            ) {
                Surface(shape = CircleShape, color = badgeBg) {
                    Text(
                        text = entry.severity.label,
                        style = t.caption3,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = 2.dp)
                    )
                }
                Surface(shape = CircleShape, color = c.surfaceMuted) {
                    Text(
                        text = entry.tag,
                        style = t.monoCaption,
                        color = c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = AppSpacing.s75, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = DiagnosticErrorLogger.formatLocalTime(entry.timestampMillis),
                    style = t.monoCaption,
                    color = c.inkTertiary,
                    maxLines = 1
                )
            }

            Text(
                text = entry.message,
                style = t.body4,
                color = c.inkPrimary
            )

            if (entry.stackTrace.isNotBlank()) {
                HorizontalDivider(color = c.outline.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadius.md))
                        .clickable { expanded = !expanded }
                        .heightIn(min = 40.dp)
                        .padding(vertical = AppSpacing.s25),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(
                            if (expanded) R.string.diagnostic_logs_hide_trace else R.string.diagnostic_logs_show_trace
                        ),
                        style = t.caption3,
                        color = c.mintOnSoft
                    )
                    Icon(
                        imageVector = if (expanded) PhosphorIcons.CaretUp else PhosphorIcons.CaretDown,
                        contentDescription = null,
                        tint = c.mintOnSoft,
                        modifier = Modifier.size(16.dp)
                    )
                }
                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppRadius.lg),
                        color = c.surfaceMuted,
                        border = BorderStroke(1.dp, c.outline)
                    ) {
                        Text(
                            text = entry.stackTrace,
                            style = t.monoCaption,
                            color = c.inkSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(AppSpacing.s75)
                        )
                    }
                }
            }
        }
    }
}
