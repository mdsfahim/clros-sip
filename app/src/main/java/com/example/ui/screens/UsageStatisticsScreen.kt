package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.CallUsageFilter
import com.example.data.CallUsageStatsCalculator
import com.example.data.DailyCallUsageBucket
import com.example.data.WeeklyCallUsageSummary
import com.example.ui.theme.AppMotion
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalAppTextStyles
import com.example.ui.theme.PhosphorIcons
import com.example.ui.theme.pressScale

/**
 * Compact inline Usage Statistics preview card rendered inside Account Settings (Calling Accounts).
 * Displays 7-day total duration, today's duration pill, and a mini Compose Canvas 7-day bar chart,
 * and opens the full-screen Usage Statistics view on tap.
 */
@Composable
fun UsageStatisticsPreviewCard(
    summary: WeeklyCallUsageSummary,
    onOpenDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val todaySeconds = summary.todayBucket?.totalDurationSeconds ?: 0
    val totalFormatted = CallUsageStatsCalculator.formatDurationReadable(summary.totalDurationSeconds)
    val todayFormatted = CallUsageStatsCalculator.formatDurationReadable(todaySeconds)
    val callsText = if (summary.totalCalls == 1) {
        stringResource(R.string.usage_stats_calls_count_single)
    } else {
        stringResource(R.string.usage_stats_calls_count_plural, summary.totalCalls)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.xxl))
            .pressScale()
            .clickable(
                role = Role.Button,
                onClick = onOpenDetails
            )
            .testTag("calling_accounts_usage_stats_card"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
        ) {
            // Top header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(c.mintSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PhosphorIcons.ChartBar,
                            contentDescription = null,
                            tint = c.mintOnSoft,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = stringResource(R.string.usage_stats_title),
                            style = t.body1,
                            color = c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${stringResource(R.string.usage_stats_preview_subtitle)} · ${summary.dateRangeLabel}",
                            style = t.caption5,
                            color = c.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.usage_stats_view_details),
                        style = t.caption3,
                        color = c.mintOnSoft
                    )
                    Icon(
                        imageVector = PhosphorIcons.CaretRight,
                        contentDescription = null,
                        tint = c.mintOnSoft,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Weekly total + Today highlight strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                ) {
                    Text(
                        text = totalFormatted,
                        style = t.heading5,
                        color = c.inkPrimary
                    )
                    Text(
                        text = callsText,
                        style = t.caption4,
                        color = c.inkSecondary,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (todaySeconds > 0) c.mintSoft else c.surfaceMuted
                ) {
                    Text(
                        text = stringResource(R.string.usage_stats_today_pill_format, todayFormatted),
                        style = t.monoCaption,
                        color = if (todaySeconds > 0) c.mintOnSoft else c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = 4.dp)
                    )
                }
            }

            // Mini 7-day Compose Canvas spark-bar preview
            val ceiling = summary.chartCeilingSeconds.coerceAtLeast(1)
            val peakMillis = summary.peakDay?.dayStartMillis
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("usage_stats_preview_chart")
                ) {
                    val count = summary.days.size.coerceAtLeast(1)
                    val slotWidth = size.width / count
                    val barWidth = (slotWidth * 0.44f).coerceIn(12.dp.toPx(), 24.dp.toPx())
                    val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    val baselineHeight = 4.dp.toPx()
                    val usableHeight = (size.height - 4.dp.toPx()).coerceAtLeast(8.dp.toPx())

                    // Subtle bottom baseline
                    drawLine(
                        color = c.outline.copy(alpha = 0.55f),
                        start = Offset(0f, size.height - 1.dp.toPx()),
                        end = Offset(size.width, size.height - 1.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
                    )

                    summary.days.forEachIndexed { index, day ->
                        val fraction = (day.totalDurationSeconds.toFloat() / ceiling.toFloat())
                            .coerceIn(0f, 1f)
                        val barHeight = if (day.totalDurationSeconds > 0) {
                            (usableHeight * fraction).coerceAtLeast(8.dp.toPx())
                        } else {
                            baselineHeight
                        }
                        val left = index * slotWidth + (slotWidth - barWidth) / 2f
                        val top = size.height - barHeight
                        val isHighlighted = day.isToday || (peakMillis != null && day.dayStartMillis == peakMillis)

                        if (day.totalDurationSeconds > 0) {
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = if (isHighlighted) {
                                        listOf(c.mint, c.mint.copy(alpha = 0.68f))
                                    } else {
                                        listOf(c.mint.copy(alpha = 0.46f), c.mint.copy(alpha = 0.24f))
                                    },
                                    startY = top,
                                    endY = size.height
                                ),
                                topLeft = Offset(left, top),
                                size = Size(barWidth, barHeight),
                                cornerRadius = corner
                            )
                        } else {
                            drawRoundRect(
                                color = c.surfaceMuted,
                                topLeft = Offset(left, top),
                                size = Size(barWidth, barHeight),
                                cornerRadius = corner
                            )
                        }
                    }
                }

                // Weekday label strip aligned with the 7 slots
                Row(modifier = Modifier.fillMaxWidth()) {
                    summary.days.forEach { day ->
                        Text(
                            text = day.shortDayLabel.take(3),
                            style = if (day.isToday) t.caption3 else t.caption5,
                            color = if (day.isToday) c.mintOnSoft else c.inkTertiary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Dedicated full-screen Usage Statistics view featuring All / SIP / SIM filter chips,
 * weekly summary KPIs, an interactive Jetpack Compose Canvas vertical bar chart over the
 * last 7 local calendar days, and a tap-to-inspect Selected Day Breakdown card.
 */
@Composable
fun UsageStatisticsScreen(
    summary: WeeklyCallUsageSummary,
    activeFilter: CallUsageFilter,
    onSelectFilter: (CallUsageFilter) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val metrics = LocalAppDisplayMetrics.current

    // Default to the latest active day, or Today (index 6) when no days have activity
    val defaultIndex = remember(summary.days) {
        val lastActive = summary.days.indexOfLast { it.totalDurationSeconds > 0 || it.totalCalls > 0 }
        if (lastActive >= 0) lastActive else (summary.days.lastIndex.coerceAtLeast(0))
    }
    var selectedDayIndex by remember { mutableIntStateOf(defaultIndex) }

    // Keep selection valid if day count changes or filter switches when previously empty
    LaunchedEffect(activeFilter) {
        if (selectedDayIndex !in summary.days.indices) {
            selectedDayIndex = defaultIndex
        } else if (summary.days[selectedDayIndex].totalCalls == 0 && summary.totalCalls > 0) {
            val latestActive = summary.days.indexOfLast { it.totalDurationSeconds > 0 || it.totalCalls > 0 }
            if (latestActive >= 0) selectedDayIndex = latestActive
        }
    }

    val selectedDay = summary.days.getOrNull(selectedDayIndex) ?: summary.days.lastOrNull()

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
                        .testTag("usage_stats_back_button")
                ) {
                    Icon(
                        imageVector = PhosphorIcons.ArrowLeft,
                        contentDescription = "Back",
                        tint = c.inkPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(AppSpacing.s50))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.usage_stats_title),
                        style = t.heading6,
                        color = c.inkPrimary
                    )
                    Text(
                        text = summary.dateRangeLabel,
                        style = t.caption5,
                        color = c.inkSecondary
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = metrics.horizontalGutter, vertical = AppSpacing.s75),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.s200)
            ) {
                // Filter chips row: All | SIP | SIM (hidden in dedicated CLros Sip edition)
                if (!BuildConfig.SIP_ONLY_EDITION) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                    ) {
                        CallUsageFilter.entries.forEach { filter ->
                            val selected = filter == activeFilter
                            val chipBg by animateColorAsState(
                                targetValue = if (selected) c.mintSoft else c.surface,
                                label = "usage_filter_bg_${filter.name}"
                            )
                            val chipBorder by animateColorAsState(
                                targetValue = if (selected) c.mint else c.outline,
                                label = "usage_filter_border_${filter.name}"
                            )
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(CircleShape)
                                    .pressScale()
                                    .clickable(
                                        role = Role.Tab,
                                        onClick = { onSelectFilter(filter) }
                                    )
                                    .testTag("usage_stats_filter_${filter.name.lowercase()}"),
                                shape = CircleShape,
                                color = chipBg,
                                border = BorderStroke(1.dp, chipBorder)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = filter.label,
                                        style = if (selected) t.buttonSm else t.body4,
                                        color = if (selected) c.mintOnSoft else c.inkSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                // Weekly summary KPI strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                ) {
                    val callsSub = if (summary.totalCalls == 1) {
                        stringResource(R.string.usage_stats_calls_count_single)
                    } else {
                        stringResource(R.string.usage_stats_calls_count_plural, summary.totalCalls)
                    }
                    UsageKpiCard(
                        label = stringResource(R.string.usage_stats_weekly_total_label),
                        value = CallUsageStatsCalculator.formatDurationReadable(summary.totalDurationSeconds),
                        subtitle = callsSub,
                        accent = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("usage_stats_kpi_total")
                    )

                    val peakSub = summary.peakDay?.let { peak ->
                        "${stringResource(R.string.usage_stats_peak_day_label)}: ${peak.shortDayLabel} (${CallUsageStatsCalculator.formatDurationForAxis(peak.totalDurationSeconds)})"
                    } ?: "${stringResource(R.string.usage_stats_peak_day_label)}: —"
                    UsageKpiCard(
                        label = stringResource(R.string.usage_stats_daily_avg_label),
                        value = CallUsageStatsCalculator.formatDurationReadable(summary.averageDailySeconds),
                        subtitle = peakSub,
                        accent = false,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("usage_stats_kpi_average")
                    )
                }

                // Interactive 7-day Compose Canvas Bar Chart Card
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("usage_stats_chart_card"),
                    shape = RoundedCornerShape(AppRadius.xxl),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.usage_stats_chart_section_title),
                                    style = t.body1,
                                    color = c.inkPrimary
                                )
                                Text(
                                    text = stringResource(R.string.usage_stats_tap_bar_hint),
                                    style = t.caption5,
                                    color = c.inkSecondary
                                )
                            }
                            selectedDay?.let { day ->
                                Surface(
                                    shape = CircleShape,
                                    color = c.mintSoft
                                ) {
                                    Text(
                                        text = "${day.shortDayLabel}: ${CallUsageStatsCalculator.formatDurationReadable(day.totalDurationSeconds)}",
                                        style = t.monoCaption,
                                        color = c.mintOnSoft,
                                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        InteractiveWeeklyBarChart(
                            days = summary.days,
                            ceilingSeconds = summary.chartCeilingSeconds,
                            selectedIndex = selectedDayIndex,
                            onSelectDay = { selectedDayIndex = it },
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (!summary.hasAnyDuration) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("usage_stats_empty_state"),
                                shape = RoundedCornerShape(AppRadius.xl),
                                color = c.surfaceMuted,
                                border = BorderStroke(1.dp, c.outline.copy(alpha = 0.7f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(AppSpacing.s100),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s100)
                                ) {
                                    Icon(
                                        imageVector = PhosphorIcons.ChartBar,
                                        contentDescription = null,
                                        tint = c.inkTertiary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = stringResource(R.string.usage_stats_empty_title),
                                            style = t.caption3,
                                            color = c.inkPrimary
                                        )
                                        Text(
                                            text = stringResource(R.string.usage_stats_empty_body),
                                            style = t.caption5,
                                            color = c.inkSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Selected Day Breakdown Card
                if (selectedDay != null) {
                    SelectedDayBreakdownCard(
                        day = selectedDay,
                        activeFilter = activeFilter,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.s200))
            }
        }
    }
}

@Composable
private fun UsageKpiCard(
    label: String,
    value: String,
    subtitle: String,
    accent: Boolean,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AppRadius.xxl),
        color = if (accent) c.mintSoft.copy(alpha = 0.55f) else c.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (accent) c.mint.copy(alpha = 0.45f) else c.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s100),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = t.caption4,
                color = if (accent) c.mintOnSoft else c.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = t.heading5,
                color = c.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = t.caption5,
                color = if (accent) c.mintOnSoft.copy(alpha = 0.85f) else c.inkTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InteractiveWeeklyBarChart(
    days: List<DailyCallUsageBucket>,
    ceilingSeconds: Int,
    selectedIndex: Int,
    onSelectDay: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val safeCeiling = ceilingSeconds.coerceAtLeast(1)

    // Spring-animated normalized heights (0f..1f) for each of the 7 day bars
    val animatedFractions = days.mapIndexed { index, day ->
        val target = (day.totalDurationSeconds.toFloat() / safeCeiling.toFloat()).coerceIn(0f, 1f)
        val animated by animateFloatAsState(
            targetValue = target,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "usage_bar_height_$index"
        )
        animated
    }

    val topAxisLabel = CallUsageStatsCalculator.formatDurationForAxis(safeCeiling)
    val midAxisLabel = CallUsageStatsCalculator.formatDurationForAxis(safeCeiling / 2)
    val bottomAxisLabel = CallUsageStatsCalculator.formatDurationForAxis(0)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Selected bar top value callout strip (keeps numbers aligned directly above their column)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 42.dp)
        ) {
            days.forEachIndexed { index, day ->
                val isSelected = index == selectedIndex
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected && day.totalDurationSeconds > 0) {
                        Text(
                            text = CallUsageStatsCalculator.formatDurationForAxis(day.totalDurationSeconds),
                            style = t.monoCaption,
                            color = c.mintOnSoft,
                            maxLines = 1,
                            softWrap = false
                        )
                    } else {
                        Text(
                            text = " ",
                            style = t.monoCaption
                        )
                    }
                }
            }
        }

        // Chart body: Y-axis labels on left + Canvas grid/bars with tap columns on right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Y-axis ticks
            Column(
                modifier = Modifier
                    .width(42.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = topAxisLabel,
                    style = t.caption5,
                    color = c.inkTertiary,
                    maxLines = 1,
                    modifier = Modifier.padding(end = 6.dp)
                )
                Text(
                    text = midAxisLabel,
                    style = t.caption5,
                    color = c.inkTertiary,
                    maxLines = 1,
                    modifier = Modifier.padding(end = 6.dp)
                )
                Text(
                    text = bottomAxisLabel,
                    style = t.caption5,
                    color = c.inkTertiary,
                    maxLines = 1,
                    modifier = Modifier.padding(end = 6.dp)
                )
            }

            // Plot canvas + accessible tap overlay
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("usage_stats_bar_canvas")
                ) {
                    val topPad = 8.dp.toPx()
                    val bottomPad = 4.dp.toPx()
                    val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(16.dp.toPx())
                    val baseY = size.height - bottomPad
                    val midY = topPad + chartHeight / 2f
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                    // Horizontal reference lines (top, mid dashed; bottom solid)
                    drawLine(
                        color = c.outline.copy(alpha = 0.55f),
                        start = Offset(0f, topPad),
                        end = Offset(size.width, topPad),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                    drawLine(
                        color = c.outline.copy(alpha = 0.55f),
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                    drawLine(
                        color = c.outline.copy(alpha = 0.85f),
                        start = Offset(0f, baseY),
                        end = Offset(size.width, baseY),
                        strokeWidth = 1.2.dp.toPx()
                    )

                    val count = days.size.coerceAtLeast(1)
                    val slotWidth = size.width / count
                    val barWidth = (slotWidth * 0.48f).coerceIn(16.dp.toPx(), 30.dp.toPx())
                    val corner = CornerRadius(8.dp.toPx(), 8.dp.toPx())

                    days.forEachIndexed { index, day ->
                        val isSelected = index == selectedIndex
                        val fraction = animatedFractions.getOrElse(index) { 0f }
                        val left = index * slotWidth + (slotWidth - barWidth) / 2f

                        // Soft vertical spotlight behind selected column
                        if (isSelected) {
                            val haloWidth = (barWidth + 10.dp.toPx()).coerceAtMost(slotWidth - 2.dp.toPx())
                            val haloLeft = index * slotWidth + (slotWidth - haloWidth) / 2f
                            drawRoundRect(
                                color = c.mintSoft.copy(alpha = 0.42f),
                                topLeft = Offset(haloLeft, 0f),
                                size = Size(haloWidth, baseY),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                            )
                        }

                        if (day.totalDurationSeconds > 0) {
                            val barHeight = (chartHeight * fraction).coerceAtLeast(10.dp.toPx())
                            val top = baseY - barHeight
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = if (isSelected) {
                                        listOf(c.mint, c.mint.copy(alpha = 0.72f))
                                    } else {
                                        listOf(c.mint.copy(alpha = 0.44f), c.mint.copy(alpha = 0.22f))
                                    },
                                    startY = top,
                                    endY = baseY
                                ),
                                topLeft = Offset(left, top),
                                size = Size(barWidth, barHeight),
                                cornerRadius = corner
                            )
                        } else {
                            val zeroHeight = 5.dp.toPx()
                            drawRoundRect(
                                color = if (isSelected) c.mint.copy(alpha = 0.45f) else c.surfaceMuted,
                                topLeft = Offset(left, baseY - zeroHeight),
                                size = Size(barWidth, zeroHeight),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }
                    }
                }

                // Accessible full-column touch targets (176.dp tall, each slot >= 48.dp touchable)
                Row(modifier = Modifier.fillMaxSize()) {
                    days.forEachIndexed { index, day ->
                        val dayDesc = "${day.fullDateLabel}, ${CallUsageStatsCalculator.formatDurationReadable(day.totalDurationSeconds)}, ${day.totalCalls} calls"
                        val interactionSource = remember(index) { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(AppRadius.md))
                                .semantics { contentDescription = dayDesc }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = ripple(bounded = true, color = c.mint),
                                    role = Role.Tab,
                                    onClick = { onSelectDay(index) }
                                )
                                .testTag("usage_stats_bar_day_$index")
                        )
                    }
                }
            }
        }

        // X-axis weekday labels (also tappable with generous height)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 42.dp)
        ) {
            days.forEachIndexed { index, day ->
                val isSelected = index == selectedIndex
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(AppRadius.sm))
                        .clickable { onSelectDay(index) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = day.shortDayLabel.take(3),
                        style = if (isSelected) t.caption3 else t.caption5,
                        color = when {
                            isSelected -> c.mintOnSoft
                            day.isToday -> c.inkPrimary
                            else -> c.inkSecondary
                        },
                        maxLines = 1,
                        textAlign = TextAlign.Center
                    )
                    Box(
                        modifier = Modifier
                            .size(if (day.isToday) 4.dp else 0.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) c.mint else c.inkTertiary)
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedDayBreakdownCard(
    day: DailyCallUsageBucket,
    activeFilter: CallUsageFilter,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val dayHeading = if (day.isToday) {
        "${stringResource(R.string.usage_stats_selected_day_today)} · ${day.fullDateLabel}"
    } else {
        day.fullDateLabel
    }
    val callsLabel = if (day.totalCalls == 1) {
        stringResource(R.string.usage_stats_calls_count_single)
    } else {
        stringResource(R.string.usage_stats_calls_count_plural, day.totalCalls)
    }

    Surface(
        modifier = modifier
            .animateContentSize(animationSpec = AppMotion.stateSpec())
            .testTag("usage_stats_selected_day_card"),
        shape = RoundedCornerShape(AppRadius.xxl),
        color = c.surface,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s200, vertical = AppSpacing.s200),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = dayHeading,
                        style = t.body1,
                        color = c.inkPrimary
                    )
                    Text(
                        text = callsLabel,
                        style = t.caption5,
                        color = c.inkSecondary
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (day.totalDurationSeconds > 0) c.mintSoft else c.surfaceMuted
                ) {
                    Text(
                        text = CallUsageStatsCalculator.formatDurationReadable(day.totalDurationSeconds),
                        style = t.buttonSm,
                        color = if (day.totalDurationSeconds > 0) c.mintOnSoft else c.inkSecondary,
                        modifier = Modifier.padding(horizontal = AppSpacing.s100, vertical = 6.dp)
                    )
                }
            }

            if (day.totalCalls == 0) {
                Text(
                    text = stringResource(R.string.usage_stats_no_calls_on_day),
                    style = t.body5,
                    color = c.inkSecondary
                )
            } else {
                HorizontalDivider(color = c.outline.copy(alpha = 0.55f))

                // Outgoing / Incoming / Missed breakdown tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75)
                ) {
                    DayMetricTile(
                        icon = PhosphorIcons.PhoneOutgoing,
                        iconTint = c.inkPrimary,
                        label = stringResource(R.string.usage_stats_outgoing_label),
                        primaryValue = CallUsageStatsCalculator.formatDurationReadable(day.outgoingDurationSeconds),
                        secondaryValue = "${day.outgoingCalls}",
                        modifier = Modifier.weight(1f)
                    )
                    DayMetricTile(
                        icon = PhosphorIcons.PhoneIncoming,
                        iconTint = c.mint,
                        label = stringResource(R.string.usage_stats_incoming_label),
                        primaryValue = CallUsageStatsCalculator.formatDurationReadable(day.incomingDurationSeconds),
                        secondaryValue = "${day.incomingCalls}",
                        modifier = Modifier.weight(1f)
                    )
                    DayMetricTile(
                        icon = PhosphorIcons.PhoneMissed,
                        iconTint = if (day.missedCalls > 0) c.destructive else c.inkTertiary,
                        label = stringResource(R.string.usage_stats_missed_label),
                        primaryValue = "${day.missedCalls}",
                        secondaryValue = if (day.missedCalls == 1) "call" else "calls",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Longest call badge
                if (day.longestCallSeconds > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.usage_stats_longest_call_label),
                            style = t.caption4,
                            color = c.inkSecondary
                        )
                        Text(
                            text = CallUsageStatsCalculator.formatDurationReadable(day.longestCallSeconds),
                            style = t.monoCaption,
                            color = c.inkPrimary
                        )
                    }
                }

                // SIP vs SIM proportional split bar when viewing All calls
                if (activeFilter == CallUsageFilter.ALL && (day.sipDurationSeconds > 0 || day.simDurationSeconds > 0)) {
                    val totalLineSec = (day.sipDurationSeconds + day.simDurationSeconds).coerceAtLeast(1)
                    val sipRatio = (day.sipDurationSeconds.toFloat() / totalLineSec.toFloat()).coerceIn(0f, 1f)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.usage_stats_line_split_label),
                                style = t.caption4,
                                color = c.inkSecondary
                            )
                            Text(
                                text = "SIP ${CallUsageStatsCalculator.formatDurationReadable(day.sipDurationSeconds)} · SIM ${CallUsageStatsCalculator.formatDurationReadable(day.simDurationSeconds)}",
                                style = t.caption5,
                                color = c.inkPrimary
                            )
                        }
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                        ) {
                            val sipWidth = size.width * sipRatio
                            drawRect(
                                color = c.surfaceMuted,
                                size = size
                            )
                            if (sipWidth > 0f) {
                                drawRect(
                                    color = c.mint,
                                    topLeft = Offset.Zero,
                                    size = Size(sipWidth, size.height)
                                )
                            }
                            if (sipWidth < size.width) {
                                drawRect(
                                    color = c.inkSecondary.copy(alpha = 0.45f),
                                    topLeft = Offset(sipWidth, 0f),
                                    size = Size(size.width - sipWidth, size.height)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayMetricTile(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    primaryValue: String,
    secondaryValue: String,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AppRadius.xl),
        color = c.surfaceMuted
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s100, vertical = AppSpacing.s100),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    style = t.caption5,
                    color = c.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = primaryValue,
                style = t.body2,
                color = c.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = secondaryValue,
                style = t.caption5,
                color = c.inkTertiary,
                maxLines = 1
            )
        }
    }
}
