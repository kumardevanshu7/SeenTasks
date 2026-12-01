package com.arigatolabs.seen1hr.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arigatolabs.seen1hr.data.FocusSessionRecord
import com.arigatolabs.seen1hr.data.OneHourFlow
import com.arigatolabs.seen1hr.data.OneHourStep
import com.arigatolabs.seen1hr.data.PairedSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private data class DayLogGroup(
    val dateKey: String,
    val displayLabel: String,
    val sessions: List<FocusSessionRecord>,
    val completedSteps: List<OneHourStep>,
    val totalMinutes: Int,
)

private fun formatDateLabel(dateKey: String, todayKey: String): String {
    if (dateKey == todayKey) return "Today · $dateKey"
    return try {
        val d = LocalDate.parse(dateKey)
        val today = LocalDate.parse(todayKey)
        if (d == today.minusDays(1)) {
            "Yesterday · $dateKey"
        } else {
            d.format(DateTimeFormatter.ofPattern("EEE, MMM d · yyyy"))
        }
    } catch (_: Exception) {
        dateKey
    }
}

private fun formatClockFromIso(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    return try {
        val zdt = Instant.parse(iso).atZone(ZoneId.systemDefault())
        zdt.format(DateTimeFormatter.ofPattern("hh:mm a"))
    } catch (_: Exception) {
        ""
    }
}

@Composable
fun LogsScreen(
    session: PairedSession,
    flow: OneHourFlow?,
    todayKey: String,
    sessions: List<FocusSessionRecord>,
) {
    var selectedDateFilter by remember { mutableStateOf<String?>(null) }

    val dayGroups = remember(flow, sessions, todayKey) {
        val sessionsByDay = sessions.groupBy { it.dateKey.ifBlank { todayKey } }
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
            val mins = daySessions.sumOf { it.totalMinutes }
            DayLogGroup(
                dateKey = dKey,
                displayLabel = formatDateLabel(dKey, todayKey),
                sessions = daySessions,
                completedSteps = daySteps,
                totalMinutes = mins,
            )
        }
    }

    val visibleGroups = remember(dayGroups, selectedDateFilter) {
        if (selectedDateFilter == null) dayGroups
        else dayGroups.filter { it.dateKey == selectedDateFilter }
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
                    text = "ACTIVITY & FOCUS HISTORY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    color = SeenColors.Muted,
                )
                Text(
                    text = "1-Hr Work Logs",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Serif,
                    color = SeenColors.Ink,
                )
                Text(
                    text = "Date-wise breakdown of completed 1-hour tasks and timed focus sessions.",
                    fontSize = 12.sp,
                    color = SeenColors.Muted,
                )
            }
        }

        if (dayGroups.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedDateFilter == null,
                            onClick = { selectedDateFilter = null },
                            label = { Text("All (${dayGroups.size}d)", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SeenColors.Ink,
                                selectedLabelColor = SeenColors.Canvas,
                            ),
                        )
                    }
                    items(dayGroups, key = { it.dateKey }) { group ->
                        FilterChip(
                            selected = selectedDateFilter == group.dateKey,
                            onClick = {
                                selectedDateFilter =
                                    if (selectedDateFilter == group.dateKey) null else group.dateKey
                            },
                            label = {
                                Text(
                                    text = if (group.dateKey == todayKey) "Today" else group.dateKey.drop(5),
                                    fontSize = 12.sp,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SeenColors.Primary,
                                selectedLabelColor = Color.White,
                            ),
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
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = SeenColors.Muted,
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = "No completed logs yet",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SeenColors.Ink,
                        )
                        Text(
                            text = "Finish a 1-hour timer or tick off a task — every date's record stays organized here.",
                            fontSize = 12.sp,
                            color = SeenColors.Muted,
                        )
                    }
                }
            }
        } else {
            items(visibleGroups, key = { it.dateKey }) { group ->
                DayLogCard(group = group)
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
private fun DayLogCard(group: DayLogGroup) {
    Surface(
        color = SeenColors.SurfaceSoft,
        border = BorderStroke(1.dp, SeenColors.Hairline),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = group.displayLabel,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SeenColors.Ink,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (group.completedSteps.isNotEmpty()) {
                        Surface(
                            color = SeenColors.SuccessBg,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = "${group.completedSteps.size} done",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SeenColors.SuccessText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (group.totalMinutes > 0) {
                        Surface(
                            color = SeenColors.SurfaceCard,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text(
                                text = "${group.totalMinutes} min",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SeenColors.Ink,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            if (group.sessions.isNotEmpty()) {
                Text(
                    text = "TIMED SESSIONS (${group.sessions.size})",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = SeenColors.Muted,
                )
                group.sessions.forEach { sess ->
                    Surface(
                        color = SeenColors.Canvas,
                        border = BorderStroke(1.dp, SeenColors.Hairline),
                        shape = RoundedCornerShape(11.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFFEFE7)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = SeenColors.PrimaryActive,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sess.taskTitle,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = SeenColors.Ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val timeStr = formatClockFromIso(sess.completedAt)
                                Text(
                                    text = buildString {
                                        append("${sess.durationMinutes}m base")
                                        if (sess.extendedMinutes > 0) append(" + ${sess.extendedMinutes}m ext")
                                        if (timeStr.isNotBlank()) append(" · $timeStr")
                                    },
                                    fontSize = 11.sp,
                                    color = SeenColors.Muted,
                                )
                            }
                            Surface(
                                color = SeenColors.SurfaceCard,
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = "${sess.totalMinutes}m",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SeenColors.Ink,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (group.completedSteps.isNotEmpty()) {
                Text(
                    text = "TASKS TICKED DONE (${group.completedSteps.size})",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = SeenColors.Muted,
                )
                group.completedSteps.forEach { step ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = SeenColors.Success,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = step.title,
                            fontSize = 13.sp,
                            color = SeenColors.Ink,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val doneTime = formatClockFromIso(step.completedAt)
                        if (doneTime.isNotBlank()) {
                            Text(
                                text = doneTime,
                                fontSize = 11.sp,
                                color = SeenColors.Muted,
                            )
                        }
                    }
                }
            }
        }
    }
}
