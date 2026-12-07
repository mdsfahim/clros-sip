package com.example.data

import com.example.data.local.CallDirection
import com.example.data.local.CallLogEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil

enum class CallUsageFilter(val label: String) {
    ALL("All"),
    SIP("SIP"),
    SIM("SIM")
}

data class DailyCallUsageBucket(
    val dayStartMillis: Long,
    val shortDayLabel: String,
    val fullDateLabel: String,
    val isToday: Boolean,
    val totalDurationSeconds: Int,
    val totalCalls: Int,
    val outgoingDurationSeconds: Int,
    val outgoingCalls: Int,
    val incomingDurationSeconds: Int,
    val incomingCalls: Int,
    val missedCalls: Int,
    val sipDurationSeconds: Int,
    val sipCalls: Int,
    val simDurationSeconds: Int,
    val simCalls: Int,
    val longestCallSeconds: Int
)

data class WeeklyCallUsageSummary(
    val filter: CallUsageFilter,
    val days: List<DailyCallUsageBucket>,
    val totalDurationSeconds: Int,
    val totalCalls: Int,
    val averageDailySeconds: Int,
    val peakDay: DailyCallUsageBucket?,
    val dateRangeLabel: String,
    val chartCeilingSeconds: Int
) {
    val todayBucket: DailyCallUsageBucket?
        get() = days.lastOrNull()

    val hasAnyDuration: Boolean
        get() = totalDurationSeconds > 0
}

/**
 * Aggregates call logs into a 7-day local-calendar window (today and the preceding 6 days)
 * with per-day duration, direction breakdowns, SIP vs SIM splits, and nice chart axis ceilings.
 */
object CallUsageStatsCalculator {

    const val DAYS_IN_WEEK = 7

    /**
     * System Android SIM call logs carry negative synthetic IDs (`id < 0L`), while SIP/CDR logs
     * persisted in Room carry positive IDs (`id >= 0L`) and CLros SIP copies written into the
     * Android CallLog carry the `device_sip_slot_` marker.
     */
    fun isSimCallLog(log: CallLogEntity): Boolean =
        log.id < 0L && !com.example.telecom.TelecomHelper.isTaggedDeviceSipLog(log)

    fun computeLast7Days(
        logs: List<CallLogEntity>,
        filter: CallUsageFilter,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale.getDefault()
    ): WeeklyCallUsageSummary {
        val cal = Calendar.getInstance(timeZone, locale).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStartMillis = cal.timeInMillis

        // Build 8 local-midnight boundaries so DST transitions are handled accurately:
        // [day0Start, day1Start, ..., todayStart, tomorrowStart]
        val dayStarts = LongArray(DAYS_IN_WEEK + 1)
        val cursor = Calendar.getInstance(timeZone, locale).apply {
            timeInMillis = todayStartMillis
            add(Calendar.DAY_OF_YEAR, -(DAYS_IN_WEEK - 1))
        }
        for (i in 0..DAYS_IN_WEEK) {
            dayStarts[i] = cursor.timeInMillis
            cursor.add(Calendar.DAY_OF_YEAR, 1)
        }

        val windowStart = dayStarts[0]
        val windowEndExclusive = dayStarts[DAYS_IN_WEEK]

        val totalDur = IntArray(DAYS_IN_WEEK)
        val totalCnt = IntArray(DAYS_IN_WEEK)
        val outDur = IntArray(DAYS_IN_WEEK)
        val outCnt = IntArray(DAYS_IN_WEEK)
        val inDur = IntArray(DAYS_IN_WEEK)
        val inCnt = IntArray(DAYS_IN_WEEK)
        val missCnt = IntArray(DAYS_IN_WEEK)
        val sipDur = IntArray(DAYS_IN_WEEK)
        val sipCnt = IntArray(DAYS_IN_WEEK)
        val simDur = IntArray(DAYS_IN_WEEK)
        val simCnt = IntArray(DAYS_IN_WEEK)
        val longestDur = IntArray(DAYS_IN_WEEK)

        for (log in logs) {
            val ts = log.timestampMillis
            if (ts < windowStart || ts >= windowEndExclusive) continue

            val isSim = isSimCallLog(log)
            when (filter) {
                CallUsageFilter.ALL -> Unit
                CallUsageFilter.SIP -> if (isSim) continue
                CallUsageFilter.SIM -> if (!isSim) continue
            }

            // Locate the exact local calendar day index (0..6)
            var idx = -1
            for (d in 0 until DAYS_IN_WEEK) {
                if (ts >= dayStarts[d] && ts < dayStarts[d + 1]) {
                    idx = d
                    break
                }
            }
            if (idx < 0) continue

            val duration = log.durationSeconds.coerceAtLeast(0)
            totalDur[idx] += duration
            totalCnt[idx] += 1
            if (duration > longestDur[idx]) {
                longestDur[idx] = duration
            }

            if (isSim) {
                simDur[idx] += duration
                simCnt[idx] += 1
            } else {
                sipDur[idx] += duration
                sipCnt[idx] += 1
            }

            when (log.callDirection) {
                CallDirection.OUTGOING -> {
                    outDur[idx] += duration
                    outCnt[idx] += 1
                }
                CallDirection.INCOMING -> {
                    inDur[idx] += duration
                    inCnt[idx] += 1
                }
                CallDirection.MISSED -> {
                    missCnt[idx] += 1
                }
            }
        }

        val shortDayFmt = SimpleDateFormat("EEE", locale).apply { this.timeZone = timeZone }
        val fullDateFmt = SimpleDateFormat("EEE, MMM d", locale).apply { this.timeZone = timeZone }
        val rangeFmt = SimpleDateFormat("MMM d", locale).apply { this.timeZone = timeZone }

        val buckets = (0 until DAYS_IN_WEEK).map { idx ->
            val dayDate = Date(dayStarts[idx])
            DailyCallUsageBucket(
                dayStartMillis = dayStarts[idx],
                shortDayLabel = shortDayFmt.format(dayDate),
                fullDateLabel = fullDateFmt.format(dayDate),
                isToday = idx == DAYS_IN_WEEK - 1,
                totalDurationSeconds = totalDur[idx],
                totalCalls = totalCnt[idx],
                outgoingDurationSeconds = outDur[idx],
                outgoingCalls = outCnt[idx],
                incomingDurationSeconds = inDur[idx],
                incomingCalls = inCnt[idx],
                missedCalls = missCnt[idx],
                sipDurationSeconds = sipDur[idx],
                sipCalls = sipCnt[idx],
                simDurationSeconds = simDur[idx],
                simCalls = simCnt[idx],
                longestCallSeconds = longestDur[idx]
            )
        }

        val weeklyTotalSeconds = buckets.sumOf { it.totalDurationSeconds }
        val weeklyTotalCalls = buckets.sumOf { it.totalCalls }
        val avgDailySeconds = weeklyTotalSeconds / DAYS_IN_WEEK
        val peakDay = buckets
            .filter { it.totalDurationSeconds > 0 }
            .maxByOrNull { it.totalDurationSeconds }
        val maxDaySeconds = peakDay?.totalDurationSeconds ?: 0
        val dateRangeLabel = "${rangeFmt.format(Date(dayStarts[0]))} – ${rangeFmt.format(Date(dayStarts[DAYS_IN_WEEK - 1]))}"

        return WeeklyCallUsageSummary(
            filter = filter,
            days = buckets,
            totalDurationSeconds = weeklyTotalSeconds,
            totalCalls = weeklyTotalCalls,
            averageDailySeconds = avgDailySeconds,
            peakDay = peakDay,
            dateRangeLabel = dateRangeLabel,
            chartCeilingSeconds = computeSmartAxisCeilingSeconds(maxDaySeconds)
        )
    }

    /**
     * Rounds the chart's maximum Y-axis value up to a clean, human-readable tick interval
     * so gridlines (`0`, `mid`, `max`) show neat labels without awkward decimals.
     */
    fun computeSmartAxisCeilingSeconds(maxSeconds: Int): Int {
        if (maxSeconds <= 0) return 60
        val niceSteps = intArrayOf(
            30, 60, 120, 300, 600, 900, 1200, 1800, 2700, 3600,
            5400, 7200, 10800, 14400, 21600, 28800, 43200, 57600, 86400
        )
        for (step in niceSteps) {
            if (maxSeconds <= step) return step
        }
        // Beyond 24 hours in a single day (edge case): round up to next 2-hour step
        val twoHours = 7200
        return ceil(maxSeconds.toDouble() / twoHours).toInt() * twoHours
    }

    /**
     * Compact axis / bar-top label (e.g. `0m`, `45s`, `12m`, `1.5h`, `2h`).
     */
    fun formatDurationForAxis(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        return when {
            safe == 0 -> "0m"
            safe < 60 -> "${safe}s"
            safe < 3600 -> {
                val mins = safe / 60
                val remSec = safe % 60
                if (remSec == 0 || mins >= 5) "${mins}m" else "${mins}m ${remSec}s"
            }
            else -> {
                val hours = safe / 3600
                val remMins = (safe % 3600) / 60
                when {
                    remMins == 0 -> "${hours}h"
                    remMins == 30 -> "${hours}.5h"
                    else -> "${hours}h ${remMins}m"
                }
            }
        }
    }

    /**
     * Readable summary duration (e.g. `0s`, `38s`, `4m 15s`, `1h 22m`).
     */
    fun formatDurationReadable(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        return when {
            safe < 60 -> "${safe}s"
            safe < 3600 -> {
                val m = safe / 60
                val s = safe % 60
                if (s == 0) "${m}m" else "${m}m ${s}s"
            }
            else -> {
                val h = safe / 3600
                val m = (safe % 3600) / 60
                if (m == 0) "${h}h" else "${h}h ${m}m"
            }
        }
    }
}
