package com.arigatolabs.seen1hr.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private data class UnifiedLogEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val durationLabel: String?,
    val isExtended: Boolean,
    val sortTimestamp: String,
)

private data class MinimalDayLogGroup(
    val dateKey: String,
    val displayLabel: String,
    val entries: List<UnifiedLogEntry>,
    val totalMinutes: Int,
)

private fun formatMinimalDateLabel(dateKey: String, todayKey: String): String {
    if (dateKey == todayKey) return "Today"
    return try {
        val d = LocalDate.parse(dateKey)
        val today = LocalDate.parse(todayKey)
        if (d == today.minusDays(1)) {
            "Yesterday"
        } else {
            d.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
        }
    } catch (_: Exception) {
        dateKey
    }
}

private fun formatMinimalClock(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    return try {
        Instant.parse(iso).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("h:mm a"))
    } catch (_: Exception) {
        ""
    }
}

private fun formatMinutesCompact(mins: Int): String {
    if (mins < 60) return "${mins}m"
    val h = mins / 60
    val m = mins % 60
    return if (m == 0) "${h}h" else "${h}h ${m}m"
}

@Composable
fun LogsScreen(
    session: PairedSession,
    flow: OneHourFlow?,
    todayKey: String,
    sessions: List<FocusSessionRecord>,
) {
    var selectedDateFilter by remember { mutableStateOf<String?>(null) }
    // Every day card starts collapsed (unexpanded); tap header/arrow to expand smoothly
    var expandedDates by remember { mutableStateOf<Set<String>>(emptySet()) }

    val dayGroups = remember(flow, sessions, todayKey) {
        val cleanSessions = OneHourRepository.dedupeFocusSessions(sessions)
        val sessionsByDay = cleanSessions.groupBy { it.dateKey.ifBlank { todayKey } }
        val doneStepsByDay = (flow?.steps ?: emptyList())
            .filter { it.done }
            .groupBy { step ->
                val compDay = step.completedAt?.takeIf { it.length >= 10 }?.substring(0, 10)
                step.dateKey ?: compDay ?: todayKey
            }

        val allDates = (sessionsByDay.keys + doneStepsByDay.keys)
            .filter { it.isNotBlank() }
            .distinct()
            .sortedDescending()

        allDates.map { dKey ->
            val daySessions = (sessionsByDay[dKey] ?: emptyList())
                .sortedByDescending { it.completedAt }
            val daySteps = doneStepsByDay[dKey] ?: emptyList()

            val coveredTaskIds = daySessions.mapNotNull { it.taskId }.toSet()
            val coveredTitles = daySessions.map { it.taskTitle.trim().lowercase() }.toSet()

            val sessionEntries = daySessions.map { sess ->
                val clock = formatMinimalClock(sess.completedAt)
                val meta = buildString {
                    if (clock.isNotBlank()) append(clock)
                    if (sess.extendedMinutes > 0) {
                        if (isNotEmpty()) append(" · ")
                        append("+${sess.extendedMinutes}m ext")
                    }
                }
                UnifiedLogEntry(
                    id = "s_${sess.id}",
                    title = sess.taskTitle,
                    subtitle = meta.ifBlank { "Timed session" },
                    durationLabel = "${sess.totalMinutes}m",
                    isExtended = sess.extendedMinutes > 0,
                    sortTimestamp = sess.completedAt,
                )
            }

            // Include manually checked tasks on this date without duplicating timed ones
            val manualEntries = daySteps
                .filter { st ->
                    st.id !in coveredTaskIds && st.title.trim().lowercase() !in coveredTitles
                }
                .map { st ->
                    val clock = formatMinimalClock(st.completedAt)
                    UnifiedLogEntry(
                        id = "t_${st.id}",
                        title = st.title,
                        subtitle = if (clock.isNotBlank()) "$clock · Completed" else "Completed",
                        durationLabel = null,
                        isExtended = false,
                        sortTimestamp = st.completedAt ?: "",
                    )
                }

            val combined = (sessionEntries + manualEntries)
                .sortedByDescending { it.sortTimestamp }

            MinimalDayLogGroup(
                dateKey = dKey,
                displayLabel = formatMinimalDateLabel(dKey, todayKey),
                entries = combined,
                totalMinutes = daySessions.sumOf { it.totalMinutes },
            )
        }.filter { it.entries.isNotEmpty() }
    }

    val visibleGroups = remember(dayGroups, selectedDateFilter) {
        if (selectedDateFilter == null) dayGroups
        else dayGroups.filter { it.dateKey == selectedDateFilter }
    }

    val totalFocusMins = remember(dayGroups) { dayGroups.sumOf { it.totalMinutes } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SeenColors.Canvas),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text(
                        text = "Logs",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Serif,
                        color = SeenColors.Ink,
                    )
                    Text(
                        text = if (dayGroups.isEmpty()) "No history yet" else "${dayGroups.size} day(s) · ${formatMinutesCompact(totalFocusMins)} focused",
                        fontSize = 12.sp,
                        color = SeenColors.Muted,
                    )
                }
            }
        }

        if (dayGroups.size > 1) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        MinimalDateChip(
                            label = "All",
                            selected = selectedDateFilter == null,
                            onClick = { selectedDateFilter = null },
                        )
                    }
                    items(dayGroups, key = { it.dateKey }) { group ->
                        MinimalDateChip(
                            label = if (group.dateKey == todayKey) "Today" else group.dateKey.drop(5),
                            selected = selectedDateFilter == group.dateKey,
                            onClick = {
                                selectedDateFilter =
                                    if (selectedDateFilter == group.dateKey) null else group.dateKey
                            },
                        )
                    }
                }
            }
        }

        if (visibleGroups.isEmpty()) {
            item {
                Surface(
                    color = SeenColors.SurfaceSoft,
                    border = BorderStroke(1.dp, SeenColors.Hairline),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = SeenColors.Muted,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = "No completed tasks logged yet",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = SeenColors.Ink,
                        )
                    }
                }
            }
        } else {
            items(visibleGroups, key = { it.dateKey }) { group ->
                val isExpanded = group.dateKey in expandedDates
                MinimalDayCard(
                    group = group,
                    expanded = isExpanded,
                    onToggleExpand = {
                        expandedDates = if (isExpanded) {
                            expandedDates - group.dateKey
                        } else {
                            expandedDates + group.dateKey
                        }
                    },
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(2.dp))
            ArigatoFooterCard(siteUrl = session.siteUrl)
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun MinimalDateChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) SeenColors.Ink else SeenColors.SurfaceSoft,
        border = BorderStroke(1.dp, if (selected) SeenColors.Ink else SeenColors.Hairline),
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (selected) SeenColors.Canvas else SeenColors.Body,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun MinimalDayCard(
    group: MinimalDayLogGroup,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "dayExpandArrow",
    )

    Surface(
        color = SeenColors.SurfaceSoft,
        border = BorderStroke(1.dp, SeenColors.Hairline),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = group.displayLabel,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SeenColors.Ink,
                    )
                    Text(
                        text = group.dateKey,
                        fontSize = 11.sp,
                        color = SeenColors.Muted,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (group.totalMinutes > 0) {
                            "${group.entries.size} · ${formatMinutesCompact(group.totalMinutes)}"
                        } else {
                            "${group.entries.size} done"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SeenColors.PrimaryActive,
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = SeenColors.Muted,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(arrowRotation),
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(150)),
            ) {
                Column {
                    HorizontalDivider(color = SeenColors.Hairline, thickness = 1.dp)

                    group.entries.forEachIndexed { idx, entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(SeenColors.SuccessBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = SeenColors.SuccessText,
                                    modifier = Modifier.size(13.dp),
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = SeenColors.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = entry.subtitle,
                                    fontSize = 11.sp,
                                    color = if (entry.isExtended) Color(0xFFB45309) else SeenColors.Muted,
                                )
                            }

                            if (entry.durationLabel != null) {
                                Surface(
                                    color = if (entry.isExtended) Color(0xFFFFEDD5) else SeenColors.Canvas,
                                    border = BorderStroke(1.dp, SeenColors.Hairline),
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text(
                                        text = entry.durationLabel,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (entry.isExtended) Color(0xFF9A3412) else SeenColors.Ink,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                        if (idx < group.entries.lastIndex) {
                            HorizontalDivider(
                                color = SeenColors.Hairline.copy(alpha = 0.7f),
                                thickness = 1.dp,
                                modifier = Modifier.padding(horizontal = 14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
