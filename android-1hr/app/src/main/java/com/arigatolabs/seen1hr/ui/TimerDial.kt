package com.arigatolabs.seen1hr.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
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

fun formatSecondsMmSs(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(mins, secs)
}

@Composable
fun TimerDialCard(
    timer: TimerUiState,
    onDialMinutesChange: (Int) -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onAdd10Min: () -> Unit,
    onCompleteAndLog: () -> Unit,
) {
    val totalPlannedSec = ((timer.durationMinutes + timer.extendedMinutes) * 60).coerceAtLeast(60)
    val fraction = if (timer.completed) {
        0f
    } else if (timer.running || timer.paused) {
        (timer.secondsLeft.toFloat() / totalPlannedSec.toFloat()).coerceIn(0f, 1f)
    } else {
        (timer.durationMinutes.coerceIn(1, 60).toFloat() / 60f).coerceIn(0.02f, 1f)
    }
    val canDial = !timer.running && !timer.completed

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
                        text = if (timer.running) "FOCUS RUNNING" else if (timer.paused) "PAUSED" else if (timer.completed) "SESSION COMPLETE" else "1-HOUR FOCUS DIAL",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        color = if (timer.running) SeenColors.PrimaryActive else SeenColors.Muted,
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
                    color = if (timer.running) Color(0xFFFFEFE7) else SeenColors.SurfaceCard,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = "${timer.durationMinutes}m${if (timer.extendedMinutes > 0) " +${timer.extendedMinutes}m" else ""}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SeenColors.Ink,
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

                    val sweep = (fraction * 360f).coerceIn(4f, 360f)
                    drawArc(
                        color = if (timer.completed) SeenColors.Success else SeenColors.Primary,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )

                    if (canDial) {
                        val angleRad = (-90.0 + sweep) * PI / 180.0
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
                        text = if (canDial) "Drag ring to adjust (5–60m)" else if (timer.running) "Stay locked in" else "Done · Log session",
                        fontSize = 11.sp,
                        color = SeenColors.Muted,
                    )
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
                        onClick = onAdd10Min,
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
                } else if (timer.completed) {
                    Button(
                        onClick = onCompleteAndLog,
                        colors = ButtonDefaults.buttonColors(containerColor = SeenColors.SuccessText),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(" Save & Mark Done")
                    }
                    OutlinedButton(onClick = onReset) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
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
