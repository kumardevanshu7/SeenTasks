package com.arigatolabs.seen1hr.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arigatolabs.seen1hr.data.TimerUiState
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val EXTEND_OPTIONS = listOf(10, 20, 30, 40, 50)

fun formatSecondsMmSs(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(mins, secs)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimerDialCard(
    timer: TimerUiState,
    onDialMinutesChange: (Int) -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onExtendMinutes: (Int) -> Unit,
    onCompleteAndLog: () -> Unit,
) {
    val isFinished = !timer.running && (timer.completed || timer.secondsLeft <= 0)
    val arcDenominatorSec = if (
        timer.extendedMinutes > 0 &&
        timer.secondsLeft > 0 &&
        timer.secondsLeft <= timer.extendedMinutes * 60
    ) {
        (timer.extendedMinutes * 60).coerceAtLeast(60)
    } else {
        ((timer.durationMinutes + timer.extendedMinutes) * 60).coerceAtLeast(60)
    }
    val fraction = when {
        isFinished -> 0f
        timer.running || timer.paused -> (timer.secondsLeft.toFloat() / arcDenominatorSec.toFloat()).coerceIn(0f, 1f)
        else -> (timer.durationMinutes.coerceIn(5, 60).toFloat() / 60f).coerceIn(0.02f, 1f)
    }
    // Always allow dialing when paused/idle or finished (00:00) so user can set extra/custom time anytime
    val canDial = !timer.running
    val isExtendedRunning = timer.running && timer.extendedMinutes > 0
    val arcColor = when {
        isFinished -> SeenColors.Success
        isExtendedRunning -> Color(0xFFD97706)
        else -> SeenColors.Primary
    }

    Surface(
        color = SeenColors.SurfaceSoft,
        border = BorderStroke(1.dp, SeenColors.Hairline),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            timer.running && timer.extendedMinutes > 0 ->
                                "EXTENDED MODE ON · +${timer.extendedMinutes}M"
                            timer.running -> "FOCUS RUNNING"
                            isFinished -> "SESSION COMPLETE"
                            timer.paused && timer.extendedMinutes > 0 ->
                                "EXTENDED MODE PAUSED · +${timer.extendedMinutes}M"
                            timer.paused -> "PAUSED"
                            else -> "1-HOUR FOCUS DIAL"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        color = when {
                            timer.running && timer.extendedMinutes > 0 -> Color(0xFFB45309)
                            timer.running -> SeenColors.PrimaryActive
                            isFinished -> SeenColors.SuccessText
                            else -> SeenColors.Muted
                        },
                    )
                    Text(
                        text = timer.taskTitle,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SeenColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Surface(
                    color = when {
                        timer.running && timer.extendedMinutes > 0 -> Color(0xFFFFEDD5)
                        timer.running -> Color(0xFFFFEFE7)
                        else -> SeenColors.SurfaceCard
                    },
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = if (timer.extendedMinutes > 0) {
                            "EXT ${timer.durationMinutes}m +${timer.extendedMinutes}m"
                        } else {
                            "${timer.durationMinutes}m"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (timer.extendedMinutes > 0) Color(0xFF9A3412) else SeenColors.Ink,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Box(
                modifier = Modifier.size(216.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .size(216.dp)
                        .then(
                            if (canDial) {
                                Modifier.pointerInput(canDial) {
                                    detectDragGestures { change, _ ->
                                        change.consume()
                                        val cx = size.width / 2f
                                        val cy = size.height / 2f
                                        val dx = change.position.x - cx
                                        val dy = change.position.y - cy
                                        var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90.0
                                        if (deg < 0) deg += 360.0
                                        val mins = ((deg / 360.0) * 60.0).roundToInt().coerceIn(5, 60)
                                        onDialMinutesChange(mins)
                                    }
                                }
                            } else Modifier
                        )
                ) {
                    val strokePx = 14.dp.toPx()
                    val inset = strokePx / 2f + 10.dp.toPx()
                    val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                    val topLeft = Offset(inset, inset)

                    drawArc(
                        color = Color(0xFFE7DFD3),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )

                    val sweep = if (isFinished) 360f else (fraction * 360f).coerceIn(4f, 360f)
                    drawArc(
                        color = arcColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )

                    if (canDial) {
                        val knobAngle = if (isFinished) -90.0 else (-90.0 + sweep)
                        val angleRad = knobAngle * PI / 180.0
                        val radius = arcSize.width / 2f
                        val cx = size.width / 2f + radius * cos(angleRad).toFloat()
                        val cy = size.height / 2f + radius * sin(angleRad).toFloat()
                        drawCircle(
                            color = SeenColors.Ink,
                            radius = 10.dp.toPx(),
                            center = Offset(cx, cy),
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 4.5.dp.toPx(),
                            center = Offset(cx, cy),
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatSecondsMmSs(timer.secondsLeft),
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = SeenColors.Ink,
                    )
                    Text(
                        text = when {
                            isFinished -> "Drag ring or extend below"
                            canDial -> "Drag ring to adjust (5–60m)"
                            timer.extendedMinutes > 0 -> "Extended mode ON (+${timer.extendedMinutes}m)"
                            else -> "Stay locked in"
                        },
                        fontSize = 11.sp,
                        color = if (timer.extendedMinutes > 0 && timer.running) Color(0xFFB45309) else SeenColors.Muted,
                    )
                }
            }

            if (isFinished) {
                Surface(
                    color = SeenColors.SuccessBg,
                    border = BorderStroke(1.dp, Color(0xFFBCE5C8)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = SeenColors.SuccessText,
                                modifier = Modifier.size(18.dp),
                            )
                            Column {
                                Text(
                                    text = "Session Completed & Step Ticked!",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SeenColors.SuccessText,
                                )
                                Text(
                                    text = if (timer.hasExtended) {
                                        "You've already extended once — stay consistent!"
                                    } else {
                                        "Need a bit more time? Extend once:"
                                    },
                                    fontSize = 11.sp,
                                    color = SeenColors.Body,
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            EXTEND_OPTIONS.forEach { mins ->
                                OutlinedButton(
                                    onClick = { onExtendMinutes(mins) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (timer.hasExtended) SeenColors.Hairline else Color(0xFF93D1A4),
                                    ),
                                ) {
                                    Text(
                                        text = "+${mins}m",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (timer.hasExtended) SeenColors.Muted else SeenColors.SuccessText,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (timer.running) {
                    Button(
                        onClick = onPause,
                        colors = ButtonDefaults.buttonColors(containerColor = SeenColors.SurfaceDark),
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(" Pause", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { onExtendMinutes(10) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("10m")
                    }
                    OutlinedButton(
                        onClick = onCompleteAndLog,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SeenColors.SuccessText, modifier = Modifier.size(16.dp))
                        Text(" Finish")
                    }
                } else if (isFinished) {
                    Button(
                        onClick = onReset,
                        colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(" Reset 1h")
                    }
                } else {
                    Button(
                        onClick = onStartOrResume,
                        colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(if (timer.paused) " Resume" else " Start ${timer.durationMinutes}m")
                    }
                    if (timer.paused) {
                        OutlinedButton(onClick = onReset) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Reset")
                        }
                        OutlinedButton(onClick = onCompleteAndLog) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SeenColors.SuccessText, modifier = Modifier.size(16.dp))
                            Text(" Finish")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FocusMotivationDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                tint = SeenColors.PrimaryActive,
                modifier = Modifier.size(30.dp),
            )
        },
        title = { Text("Focus on Your Next Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Hey, one hour is enough for today. If you keep going, other tasks will get crowded out.\nEvery day, just a little — but in consistency.",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = SeenColors.Body,
                )
                Surface(
                    color = SeenColors.SurfaceCard,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "\"Small daily improvements over time lead to stunning results.\"",
                            fontSize = 12.sp,
                            fontStyle = FontStyle.Italic,
                            color = SeenColors.Ink,
                        )
                        Text(
                            text = "— Robin Sharma",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SeenColors.Muted,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
            ) {
                Text("Got it")
            }
        },
    )
}
