package com.clros.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clros.R
import com.clros.sip.CallNetworkQuality
import com.clros.sip.DiagnosticMetricFilter
import com.clros.sip.NetworkDiagnosticsGraphPolicy
import com.clros.sip.NetworkTelemetrySample
import com.clros.ui.screens.LiveDeviceNetworkStatus
import com.clros.ui.theme.AppMotion
import com.clros.ui.theme.AppRadius
import com.clros.ui.theme.AppSpacing
import com.clros.ui.theme.LocalAppColors
import com.clros.ui.theme.LocalAppTextStyles
import com.clros.ui.theme.SignalExcellentGreen
import com.clros.ui.theme.SignalFairAmber
import com.clros.ui.theme.SignalPoorRed
import com.clros.ui.theme.pressScale
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Real-time rolling 60-second Compose [Canvas] network diagnostics chart for active SIP VoIP calls.
 * Supports multi-series normalized comparison (`All`) as well as isolated single-metric inspection
 * (`Latency`, `Jitter`, `Loss`) with horizontal touch-scrubbing.
 */
@Composable
fun NetworkDiagnosticsGraphCard(
    quality: CallNetworkQuality,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val history = quality.qualityHistory
    val latestHistory by rememberUpdatedState(history)
    var selectedFilter by remember { mutableStateOf(DiagnosticMetricFilter.ALL) }
    var scrubbedIndex by remember { mutableStateOf<Int?>(null) }
    val chartCd = stringResource(R.string.network_diagnostics_chart_cd)

    val safeScrubbedIndex = scrubbedIndex?.takeIf { it in history.indices }
    val activeSample = safeScrubbedIndex?.let { idx -> history[idx] } ?: history.lastOrNull()
    val yAxisCeil = remember(history, selectedFilter) {
        NetworkDiagnosticsGraphPolicy.computeYAxisCeil(history, selectedFilter)
    }

    val pulseAlpha = if (history.isEmpty() && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "diag_baseline_pulse")
        val anim by transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.70f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = AppMotion.EaseOutExpo),
                repeatMode = RepeatMode.Reverse
            ),
            label = "diag_baseline_alpha"
        )
        anim
    } else {
        0.45f
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("network_diagnostics_graph_card"),
        shape = RoundedCornerShape(AppRadius.xl),
        color = c.surfaceMuted,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = AppSpacing.s200, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
        ) {
            // Card header: title + window/scrub timestamp pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.network_diagnostics_chart_title),
                        style = t.caption3,
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val timeLabel = when {
                        safeScrubbedIndex != null && activeSample != null ->
                            "Sample @ ${NetworkDiagnosticsGraphPolicy.formatDurationTick(activeSample.elapsedSeconds)}"
                        history.isNotEmpty() ->
                            "${stringResource(R.string.network_diagnostics_window_label)} • ${history.size}s"
                        else -> stringResource(R.string.network_diagnostics_chart_collecting)
                    }
                    Text(
                        text = timeLabel,
                        style = t.caption5,
                        color = if (safeScrubbedIndex != null) c.mint else c.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Live Y-axis upper bound badge
                val scaleLabel = when (selectedFilter) {
                    DiagnosticMetricFilter.ALL -> "Normalized"
                    DiagnosticMetricFilter.LATENCY -> "0–${yAxisCeil.toInt()} ms"
                    DiagnosticMetricFilter.JITTER -> "0–${yAxisCeil.toInt()} ms"
                    DiagnosticMetricFilter.PACKET_LOSS -> "0–${yAxisCeil.toInt()}%"
                }
                Surface(
                    shape = CircleShape,
                    color = c.surface,
                    border = BorderStroke(1.dp, c.outline)
                ) {
                    Text(
                        text = scaleLabel,
                        style = t.monoCaption,
                        color = c.inkSecondary,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("diagnostics_scale_label")
                    )
                }
            }

            // Metric filter pills (All, Latency, Jitter, Loss)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.s75),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DiagnosticMetricFilter.entries.forEach { filter ->
                    DiagnosticFilterPill(
                        filter = filter,
                        selected = selectedFilter == filter,
                        onClick = {
                            selectedFilter = filter
                            scrubbedIndex = null
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Compose Canvas real-time plot
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(AppRadius.lg))
                    .background(c.surface.copy(alpha = 0.60f))
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { contentDescription = chartCd }
                        .testTag("network_diagnostics_canvas")
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    val list = latestHistory
                                    if (list.isNotEmpty() && size.width > 0) {
                                        scrubbedIndex = mapXToSampleIndex(
                                            x = offset.x,
                                            widthPx = size.width.toFloat(),
                                            count = list.size
                                        )
                                    }
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    val list = latestHistory
                                    if (list.isNotEmpty() && size.width > 0) {
                                        scrubbedIndex = mapXToSampleIndex(
                                            x = change.position.x,
                                            widthPx = size.width.toFloat(),
                                            count = list.size
                                        )
                                    }
                                },
                                onDragEnd = { scrubbedIndex = null },
                                onDragCancel = { scrubbedIndex = null }
                            )
                        }
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val list = latestHistory
                                if (list.isNotEmpty() && size.width > 0) {
                                    val tapped = mapXToSampleIndex(
                                        x = offset.x,
                                        widthPx = size.width.toFloat(),
                                        count = list.size
                                    )
                                    scrubbedIndex = if (scrubbedIndex == tapped) null else tapped
                                }
                            }
                        }
                ) {
                    val gridColor = c.outline.copy(alpha = 0.45f)
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()), 0f)

                    // Horizontal guide lines at 0%, 50%, 100%
                    listOf(0.04f, 0.50f, 0.96f).forEach { fraction ->
                        val y = size.height * fraction
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (fraction == 0.50f) dashEffect else null
                        )
                    }

                    if (history.isEmpty()) {
                        val baselineY = size.height * 0.72f
                        drawLine(
                            color = SignalExcellentGreen.copy(alpha = pulseAlpha),
                            start = Offset(0f, baselineY),
                            end = Offset(size.width, baselineY),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        return@Canvas
                    }

                    when (selectedFilter) {
                        DiagnosticMetricFilter.ALL -> {
                            drawMetricSeries(
                                history = history,
                                metric = DiagnosticMetricFilter.LATENCY,
                                ceil = NetworkDiagnosticsGraphPolicy.ALL_MODE_LATENCY_CEIL_MS,
                                color = SignalExcellentGreen,
                                fillArea = false,
                                scrubbedIndex = safeScrubbedIndex,
                                surfaceBg = c.surface
                            )
                            drawMetricSeries(
                                history = history,
                                metric = DiagnosticMetricFilter.JITTER,
                                ceil = NetworkDiagnosticsGraphPolicy.ALL_MODE_JITTER_CEIL_MS,
                                color = SignalFairAmber,
                                fillArea = false,
                                scrubbedIndex = safeScrubbedIndex,
                                surfaceBg = c.surface
                            )
                            drawMetricSeries(
                                history = history,
                                metric = DiagnosticMetricFilter.PACKET_LOSS,
                                ceil = NetworkDiagnosticsGraphPolicy.ALL_MODE_LOSS_CEIL_PCT,
                                color = SignalPoorRed,
                                fillArea = false,
                                scrubbedIndex = safeScrubbedIndex,
                                surfaceBg = c.surface
                            )
                        }
                        DiagnosticMetricFilter.LATENCY -> {
                            drawMetricSeries(
                                history = history,
                                metric = DiagnosticMetricFilter.LATENCY,
                                ceil = yAxisCeil,
                                color = SignalExcellentGreen,
                                fillArea = true,
                                scrubbedIndex = safeScrubbedIndex,
                                surfaceBg = c.surface
                            )
                        }
                        DiagnosticMetricFilter.JITTER -> {
                            drawMetricSeries(
                                history = history,
                                metric = DiagnosticMetricFilter.JITTER,
                                ceil = yAxisCeil,
                                color = SignalFairAmber,
                                fillArea = true,
                                scrubbedIndex = safeScrubbedIndex,
                                surfaceBg = c.surface
                            )
                        }
                        DiagnosticMetricFilter.PACKET_LOSS -> {
                            drawMetricSeries(
                                history = history,
                                metric = DiagnosticMetricFilter.PACKET_LOSS,
                                ceil = yAxisCeil,
                                color = SignalPoorRed,
                                fillArea = true,
                                scrubbedIndex = safeScrubbedIndex,
                                surfaceBg = c.surface
                            )
                        }
                    }

                    // Draw crosshair when inspecting a historical sample
                    val idx = safeScrubbedIndex
                    if (idx != null && idx in history.indices) {
                        val x = sampleIndexToX(idx, history.size, size.width)
                        drawLine(
                            color = c.inkSecondary.copy(alpha = 0.65f),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 1.25.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    }
                }
            }

            // Bottom X-axis time bounds
            if (history.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = NetworkDiagnosticsGraphPolicy.formatDurationTick(history.first().elapsedSeconds),
                        style = t.monoCaption,
                        color = c.inkTertiary
                    )
                    Text(
                        text = NetworkDiagnosticsGraphPolicy.formatDurationTick(history.last().elapsedSeconds),
                        style = t.monoCaption,
                        color = c.inkTertiary
                    )
                }
            }

            HorizontalDivider(color = c.outline.copy(alpha = 0.7f))

            // Legend & live / scrubbed / summary stats footer
            if (selectedFilter == DiagnosticMetricFilter.ALL) {
                val rttDisplay = activeSample?.let { "${it.rttMs}ms" }
                    ?: if (quality.rttMs > 0) "${quality.rttMs}ms" else "—"
                val jitDisplay = activeSample?.let { "${it.jitterMs}ms" }
                    ?: if (quality.jitterMs > 0) "${quality.jitterMs}ms" else "—"
                val lossVal = activeSample?.packetLossPercent ?: quality.packetLossPercent
                val lossDisplay = String.format(Locale.US, "%.1f%%", lossVal)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SeriesLegendBadge(
                        color = SignalExcellentGreen,
                        label = stringResource(R.string.network_diagnostics_filter_latency),
                        value = rttDisplay
                    )
                    SeriesLegendBadge(
                        color = SignalFairAmber,
                        label = stringResource(R.string.network_diagnostics_filter_jitter),
                        value = jitDisplay
                    )
                    SeriesLegendBadge(
                        color = SignalPoorRed,
                        label = stringResource(R.string.network_diagnostics_filter_loss),
                        value = lossDisplay
                    )
                }
            } else {
                val stats = remember(history, selectedFilter) {
                    NetworkDiagnosticsGraphPolicy.summarizeMetric(history, selectedFilter)
                }
                val formatValue: (Float) -> String = { v ->
                    when (selectedFilter) {
                        DiagnosticMetricFilter.PACKET_LOSS -> String.format(Locale.US, "%.1f%%", v)
                        DiagnosticMetricFilter.LATENCY,
                        DiagnosticMetricFilter.JITTER -> "${v.roundToInt()} ms"
                        DiagnosticMetricFilter.ALL -> "${v.roundToInt()} ms"
                    }
                }
                val currentValue = activeSample?.let {
                    when (selectedFilter) {
                        DiagnosticMetricFilter.LATENCY -> it.rttMs.toFloat()
                        DiagnosticMetricFilter.JITTER -> it.jitterMs.toFloat()
                        DiagnosticMetricFilter.PACKET_LOSS -> it.packetLossPercent
                        DiagnosticMetricFilter.ALL -> 0f
                    }
                } ?: stats.current

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SeriesSummaryStat(
                        label = if (safeScrubbedIndex != null) "Sample" else "Current",
                        value = formatValue(currentValue),
                        valueColor = seriesColorFor(selectedFilter)
                    )
                    SeriesSummaryStat(
                        label = "Average",
                        value = formatValue(stats.avg),
                        valueColor = c.inkPrimary
                    )
                    SeriesSummaryStat(
                        label = "Peak",
                        value = formatValue(stats.peak),
                        valueColor = c.inkPrimary
                    )
                }
            }
        }
    }
}

/**
 * Carrier Signal Status card displayed for native SIM cellular calls where Android Telecom does
 * not expose packet-level RTP latency, jitter, or loss metrics.
 */
@Composable
fun CarrierSignalStatusCard(
    quality: CallNetworkQuality,
    liveNetwork: LiveDeviceNetworkStatus,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("carrier_signal_status_card"),
        shape = RoundedCornerShape(AppRadius.xl),
        color = c.surfaceMuted,
        border = BorderStroke(1.dp, c.outline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = AppSpacing.s200, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.s100)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.network_diagnostics_sim_title),
                    style = t.caption3,
                    color = c.inkPrimary
                )
                Text(
                    text = if (quality.isWifiCalling) "VoWiFi • ${quality.bars}/4"
                    else "${liveNetwork.cellularTechLabel} • ${quality.bars}/4",
                    style = t.monoCaption,
                    color = c.mintOnSoft
                )
            }
            Text(
                text = stringResource(R.string.network_diagnostics_sim_body),
                style = t.caption5,
                color = c.inkSecondary
            )
        }
    }
}

@Composable
private fun DiagnosticFilterPill(
    filter: DiagnosticMetricFilter,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    val accentColor = seriesColorFor(filter)
    val bgColor by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.16f) else c.surface,
        animationSpec = AppMotion.stateSpec(),
        label = "diag_filter_bg_${filter.name}"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.65f) else c.outline,
        animationSpec = AppMotion.stateSpec(),
        label = "diag_filter_border_${filter.name}"
    )
    val labelText = when (filter) {
        DiagnosticMetricFilter.ALL -> stringResource(R.string.network_diagnostics_filter_all)
        DiagnosticMetricFilter.LATENCY -> stringResource(R.string.network_diagnostics_filter_latency)
        DiagnosticMetricFilter.JITTER -> stringResource(R.string.network_diagnostics_filter_jitter)
        DiagnosticMetricFilter.PACKET_LOSS -> stringResource(R.string.network_diagnostics_filter_loss)
    }
    val tag = when (filter) {
        DiagnosticMetricFilter.ALL -> "diagnostics_filter_all"
        DiagnosticMetricFilter.LATENCY -> "diagnostics_filter_latency"
        DiagnosticMetricFilter.JITTER -> "diagnostics_filter_jitter"
        DiagnosticMetricFilter.PACKET_LOSS -> "diagnostics_filter_loss"
    }

    // Wrap compact pill inside a 48dp minimum interactive height touch container
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .pressScale()
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            color = bgColor,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (filter != DiagnosticMetricFilter.ALL) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
                Text(
                    text = labelText,
                    style = t.caption5,
                    color = if (selected) c.inkPrimary else c.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SeriesLegendBadge(
    color: Color,
    label: String,
    value: String
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = t.caption5,
            color = c.inkSecondary
        )
        Text(
            text = value,
            style = t.monoCaption,
            color = c.inkPrimary
        )
    }
}

@Composable
private fun SeriesSummaryStat(
    label: String,
    value: String,
    valueColor: Color
) {
    val c = LocalAppColors.current
    val t = LocalAppTextStyles.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = t.caption5,
            color = c.inkSecondary
        )
        Text(
            text = value,
            style = t.monoCaption,
            color = valueColor
        )
    }
}

@Composable
private fun seriesColorFor(filter: DiagnosticMetricFilter): Color = when (filter) {
    DiagnosticMetricFilter.ALL -> LocalAppColors.current.mint
    DiagnosticMetricFilter.LATENCY -> SignalExcellentGreen
    DiagnosticMetricFilter.JITTER -> SignalFairAmber
    DiagnosticMetricFilter.PACKET_LOSS -> SignalPoorRed
}

private fun mapXToSampleIndex(x: Float, widthPx: Float, count: Int): Int {
    if (count <= 1 || widthPx <= 0f) return 0
    val fraction = (x / widthPx).coerceIn(0f, 1f)
    return (fraction * (count - 1)).roundToInt().coerceIn(0, count - 1)
}

private fun sampleIndexToX(index: Int, count: Int, widthPx: Float): Float {
    if (count <= 1) return widthPx * 0.5f
    return (index.toFloat() / (count - 1).toFloat()) * widthPx
}

private fun DrawScope.drawMetricSeries(
    history: List<NetworkTelemetrySample>,
    metric: DiagnosticMetricFilter,
    ceil: Float,
    color: Color,
    fillArea: Boolean,
    scrubbedIndex: Int?,
    surfaceBg: Color
) {
    if (history.isEmpty()) return
    val verticalInset = 6.dp.toPx()
    val usableHeight = (size.height - verticalInset * 2f).coerceAtLeast(1f)

    val points = history.mapIndexed { idx, sample ->
        val norm = NetworkDiagnosticsGraphPolicy.normalizeMetricValue(sample, metric, ceil)
        val x = sampleIndexToX(idx, history.size, size.width)
        val y = verticalInset + usableHeight * (1f - norm)
        Offset(x, y)
    }

    if (points.size == 1) {
        val pt = points.first()
        drawCircle(color = color.copy(alpha = 0.25f), radius = 7.dp.toPx(), center = pt)
        drawCircle(color = color, radius = 3.5.dp.toPx(), center = pt)
        return
    }

    val linePath = Path().apply {
        moveTo(points.first().x, points.first().y)
        for (i in 0 until points.lastIndex) {
            val p0 = points[i]
            val p1 = points[i + 1]
            val midX = (p0.x + p1.x) / 2f
            cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
        }
    }

    if (fillArea) {
        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(points.last().x, size.height)
            lineTo(points.first().x, size.height)
            close()
        }
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(color.copy(alpha = 0.28f), Color.Transparent)
            )
        )
    }

    drawPath(
        path = linePath,
        color = color,
        style = Stroke(
            width = 2.25.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )

    val highlightIdx = scrubbedIndex?.takeIf { it in points.indices } ?: points.lastIndex
    val highlightPt = points[highlightIdx]
    drawCircle(color = color.copy(alpha = 0.24f), radius = 6.5.dp.toPx(), center = highlightPt)
    drawCircle(color = surfaceBg, radius = 3.5.dp.toPx(), center = highlightPt)
    drawCircle(color = color, radius = 2.3.dp.toPx(), center = highlightPt)
}
