package com.arigatolabs.seen1hr.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arigatolabs.seen1hr.data.FocusSessionRecord
import com.arigatolabs.seen1hr.data.OneHourFlow
import com.arigatolabs.seen1hr.data.OneHourRepository
import com.arigatolabs.seen1hr.data.PairedSession
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private data class DayBarMetric(
    val dateKey: String,
    val shortLabel: String,
    val minutes: Int,
)

private data class TaskBreakdownMetric(
    val title: String,
    val minutes: Int,
    val sessionsCount: Int,
)

private fun formatTotalDuration(minutes: Int): String {
    if (minutes < 60) return "${minutes}m"
    val hrs = minutes / 60
    val rem = minutes % 60
    return if (rem == 0) "${hrs}h" else "${hrs}h ${rem}m"
}

@Composable
fun AnalyticsScreen(
    session: PairedSession,
    flow: OneHourFlow?,
    todayKey: String,
    sessions: List<FocusSessionRecord>,
) {
    val metrics = remember(flow, sessions, todayKey) {
        val totalMinutes = sessions.sumOf { it.totalMinutes }
        val todayMinutes = sessions.filter { it.dateKey == todayKey }.sumOf { it.totalMinutes }
        val extendedCount = sessions.count { it.extendedMinutes > 0 }
        val avgMinutes = if (sessions.isEmpty()) 0 else totalMinutes / sessions.size

        val activeTodaySteps = if (flow == null) emptyList() else OneHourRepository.activeStepsToday(flow, todayKey)
        val todayDone = activeTodaySteps.count { it.done }
        val todayTotal = activeTodaySteps.size
        val todayCompletionPct = if (todayTotal == 0) 0 else (todayDone * 100) / todayTotal

        val activeDates = buildSet {
            sessions.forEach { if (it.dateKey.isNotBlank()) add(it.dateKey) }
            flow?.steps?.filter { it.done }?.forEach { st ->
                val dk = st.dateKey ?: st.completedAt?.takeIf { it.length >= 10 }?.substring(0, 10)
                if (!dk.isNullOrBlank()) add(dk)
            }
        }

        val todayDate = try {
            LocalDate.parse(todayKey)
        } catch (_: Exception) {
            LocalDate.now()
        }
        var streak = 0
        var cursor = if (todayKey in activeDates) todayDate else todayDate.minusDays(1)
        while (cursor.toString() in activeDates && streak < 365) {
            streak += 1
            cursor = cursor.minusDays(1)
        }

        val last7Days = (6 downTo 0).map { offset ->
            val d = todayDate.minusDays(offset.toLong())
            val key = d.toString()
            val mins = sessions.filter { it.dateKey == key }.sumOf { it.totalMinutes }
            val label = if (offset == 0) "Today" else d.format(DateTimeFormatter.ofPattern("EEE")).take(3)
            DayBarMetric(key, label, mins)
        }

        val topTasks = sessions
            .groupBy { it.taskTitle.trim().ifBlank { "1 Hr Deep Work" } }
            .map { (title, list) ->
                TaskBreakdownMetric(
                    title = title,
                    minutes = list.sumOf { it.totalMinutes },
                    sessionsCount = list.size,
                )
            }
            .sortedByDescending { it.minutes }
            .take(6)

        object {
            val totalMinutes = totalMinutes
            val todayMinutes = todayMinutes
            val sessionCount = sessions.size
            val extendedCount = extendedCount
            val avgMinutes = avgMinutes
            val streakDays = streak
            val todayDone = todayDone
            val todayTotal = todayTotal
            val todayCompletionPct = todayCompletionPct
            val last7Days = last7Days
            val topTasks = topTasks
            val uniqueDaysCount = activeDates.size
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SeenColors.Canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "1-HR DEEP WORK INSIGHTS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    color = SeenColors.Muted,
                )
                Text(
                    text = "Focus Analytics",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Serif,
                    color = SeenColors.Ink,
                )
                Text(
                    text = "Consistency, hours invested, and top focus blocks across desktop & mobile.",
                    fontSize = 12.sp,
                    color = SeenColors.Muted,
                )
            }
        }

        // 2x2 KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AnalyticsStatCard(
                        label = "TOTAL FOCUS TIME",
                        value = formatTotalDuration(metrics.totalMinutes),
                        sub = "${metrics.todayMinutes}m focused today",
                        modifier = Modifier.weight(1f),
                    )
                    AnalyticsStatCard(
                        label = "ACTIVE STREAK",
                        value = "${metrics.streakDays}d",
                        sub = "${metrics.uniqueDaysCount} active day(s) total",
                        accent = SeenColors.PrimaryActive,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AnalyticsStatCard(
                        label = "SESSIONS LOGGED",
                        value = "${metrics.sessionCount}",
                        sub = if (metrics.extendedCount > 0) "${metrics.extendedCount} extended · ~${metrics.avgMinutes}m avg" else "~${metrics.avgMinutes}m avg length",
                        modifier = Modifier.weight(1f),
                    )
                    AnalyticsStatCard(
                        label = "TODAY'S QUEUE",
                        value = "${metrics.todayCompletionPct}%",
                        sub = "${metrics.todayDone} of ${metrics.todayTotal} tasks done",
                        accent = SeenColors.SuccessText,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Last 7 Days Bar Chart
        item {
            val maxDayMins = (metrics.last7Days.maxOfOrNull { it.minutes } ?: 60).coerceAtLeast(60)
            Surface(
                color = SeenColors.SurfaceSoft,
                border = BorderStroke(1.dp, SeenColors.Hairline),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Last 7 Days Momentum",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SeenColors.Ink,
                            )
                            Text(
                                text = "Daily 1-hour focus minutes",
                                fontSize = 11.sp,
                                color = SeenColors.Muted,
                            )
                        }
                        Surface(
                            color = SeenColors.SurfaceCard,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = "${metrics.last7Days.sumOf { it.minutes }}m wk",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SeenColors.Ink,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                    ) {
                        val barCount = metrics.last7Days.size.coerceAtLeast(1)
                        val slotWidth = size.width / barCount
                        val barWidth = (slotWidth * 0.46f).coerceAtMost(32.dp.toPx())
                        val maxBarHeight = size.height - 6.dp.toPx()

                        metrics.last7Days.forEachIndexed { idx, day ->
                            val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                            val trackHeight = maxBarHeight
                            drawRoundRect(
                                color = Color(0xFFE9E2D6),
                                topLeft = Offset(left, 0f),
                                size = Size(barWidth, trackHeight),
                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                            )
                            if (day.minutes > 0) {
                                val frac = (day.minutes.toFloat() / maxDayMins.toFloat()).coerceIn(0.08f, 1f)
                                val h = trackHeight * frac
                                drawRoundRect(
                                    color = if (day.dateKey == todayKey) SeenColors.Primary else SeenColors.Ink,
                                    topLeft = Offset(left, trackHeight - h),
                                    size = Size(barWidth, h),
                                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        metrics.last7Days.forEach { day ->
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = if (day.minutes > 0) "${day.minutes}m" else "—",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (day.minutes > 0) SeenColors.Ink else SeenColors.Muted,
                                )
                                Text(
                                    text = day.shortLabel,
                                    fontSize = 10.sp,
                                    color = if (day.dateKey == todayKey) SeenColors.PrimaryActive else SeenColors.Muted,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top Focused Tasks Breakdown
        item {
            val topMaxMins = (metrics.topTasks.firstOrNull()?.minutes ?: 60).coerceAtLeast(1)
            Surface(
                color = SeenColors.SurfaceSoft,
                border = BorderStroke(1.dp, SeenColors.Hairline),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Top 1-Hr Work Tasks",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SeenColors.Ink,
                    )
                    if (metrics.topTasks.isEmpty()) {
                        Text(
                            text = "Complete 1-hour focus sessions to see where your deep work hours go.",
                            fontSize = 12.sp,
                            color = SeenColors.Muted,
                        )
                    } else {
                        metrics.topTasks.forEach { item ->
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = item.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = SeenColors.Ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "${formatTotalDuration(item.minutes)} (${item.sessionsCount}x)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SeenColors.PrimaryActive,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (item.minutes.toFloat() / topMaxMins.toFloat()).coerceIn(0.05f, 1f) },
                                    color = SeenColors.Primary,
                                    trackColor = SeenColors.SurfaceStrong,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            ArigatoFooterCard(siteUrl = session.siteUrl)
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun AnalyticsStatCard(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
    accent: Color = SeenColors.Ink,
) {
    Surface(
        color = SeenColors.SurfaceSoft,
        border = BorderStroke(1.dp, SeenColors.Hairline),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = SeenColors.Muted,
            )
            Text(
                text = value,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Text(
                text = sub,
                fontSize = 11.sp,
                color = SeenColors.Body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
