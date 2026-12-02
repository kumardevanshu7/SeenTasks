package com.arigatolabs.seen1hr.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.arigatolabs.seen1hr.CompletionToneManager
import com.arigatolabs.seen1hr.data.TimerUiState
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val EXTEND_OPTIONS = listOf(10, 20, 30, 40, 50)
private val EXTEND_AMBER = Color(0xFFD97706)
private val EXTEND_AMBER_DARK = Color(0xFF9A3412)
private val EXTEND_AMBER_PILL = Color(0xFFFFEDD5)
private val EXTEND_AMBER_TRACK = Color(0xFFFDE68A)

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
    onDialLockedAttempt: () -> Unit = {},
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onExtendMinutes: (Int) -> Unit,
    onCompleteAndLog: () -> Unit,
) {
    val isFinished = !timer.running && (timer.completed || timer.secondsLeft <= 0)
    val isExtendedState = timer.extendedMinutes > 0
    val isStagedExtension = !timer.running &&
        !isFinished &&
        isExtendedState &&
        !timer.hasExtended &&
        timer.sessionId != null

    // Latch phase denominator smoothly so mid-session +10m never jumps halfway through
    var extendedPhaseDenomSec by remember(timer.taskId, timer.sessionId, timer.extendedMinutes) {
        mutableIntStateOf(
            if (isExtendedState) {
                maxOf(timer.extendedMinutes * 60, timer.secondsLeft).coerceAtLeast(60)
            } else {
                timer.durationSeconds.coerceAtLeast(60)
            }
        )
    }
    if (isExtendedState && timer.secondsLeft > extendedPhaseDenomSec) {
        extendedPhaseDenomSec = timer.secondsLeft
    }

    val targetFraction = when {
        isFinished -> 0f
        isStagedExtension -> (timer.extendedMinutes.coerceIn(1, 60).toFloat() / 60f).coerceIn(0.02f, 1f)
        timer.running || timer.paused -> {
            val denom = if (isExtendedState) {
                extendedPhaseDenomSec.coerceAtLeast(60)
            } else {
                timer.durationSeconds.coerceAtLeast(60)
            }
            (timer.secondsLeft.toFloat() / denom.toFloat()).coerceIn(0f, 1f)
        }
        else -> (timer.durationMinutes.coerceIn(1, 60).toFloat() / 60f).coerceIn(0.02f, 1f)
    }

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "dialFraction",
    )

    val infiniteTransition = rememberInfiniteTransition(label = "dialPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseScale",
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )

    val canDial = !timer.running
    val isDialExtensionLocked = isFinished && timer.hasExtended
    val arcColor = when {
        isFinished -> SeenColors.Success
        isExtendedState -> EXTEND_AMBER
        else -> SeenColors.Primary
    }
    val trackColor = if (isExtendedState && !isFinished) {
        EXTEND_AMBER_TRACK.copy(alpha = 0.55f)
    } else {
        Color(0xFFE7E0D5)
    }

    Surface(
        color = SeenColors.SurfaceSoft,
        border = BorderStroke(0.8.dp, SeenColors.Hairline),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Calm top row: task name + subtle duration / extended status tag
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = timer.taskTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SeenColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isExtendedState) {
                        Text(
                            text = "Base ${timer.durationMinutes}m + ${timer.extendedMinutes}m ext",
                            fontSize = 11.sp,
                            color = EXTEND_AMBER_DARK,
                        )
                    }
                }
                Surface(
                    color = if (isExtendedState) EXTEND_AMBER_PILL else SeenColors.Canvas,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        if (timer.running && isExtendedState) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(EXTEND_AMBER.copy(alpha = (0.4f + pulseAlpha).coerceIn(0.4f, 1f)))
                            )
                        }
                        Text(
                            text = if (isExtendedState) {
                                "Ext +${timer.extendedMinutes}m"
                            } else {
                                "${timer.durationMinutes}m"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isExtendedState) EXTEND_AMBER_DARK else SeenColors.Muted,
                        )
                    }
                }
            }

            // Minimal spacious dial ring with live countdown loader & pulse
            Box(
                modifier = Modifier.size(196.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .size(196.dp)
                        .then(
                            if (canDial) {
                                Modifier.pointerInput(canDial, isDialExtensionLocked) {
                                    detectDragGestures(
                                        onDragStart = {
                                            if (isDialExtensionLocked) {
                                                onDialLockedAttempt()
                                            }
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            if (isDialExtensionLocked) return@detectDragGestures
                                            val cx = size.width / 2f
                                            val cy = size.height / 2f
                                            val dx = change.position.x - cx
                                            val dy = change.position.y - cy
                                            var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90.0
                                            if (deg < 0) deg += 360.0
                                            val rawMins = ((deg / 360.0) * 60.0).roundToInt()
                                            val mins = (if (rawMins == 0) 60 else rawMins).coerceIn(1, 60)
                                            onDialMinutesChange(mins)
                                        },
                                    )
                                }
                            } else Modifier
                        )
                ) {
                    val strokePx = 10.dp.toPx()
                    val inset = strokePx / 2f + 12.dp.toPx()
                    val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                    val topLeft = Offset(inset, inset)

                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )

                    // Leave a crisp visible gap as soon as active timer has ticked down (< 100%)
                    val maxSweep = if (timer.running && animatedFraction < 0.999f) 354f else 360f
                    val sweep = if (isFinished) {
                        360f
                    } else {
                        (animatedFraction * 360f).coerceIn(3f, maxSweep)
                    }

                    drawArc(
                        color = arcColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )

                    val tipAngle = if (isFinished) -90.0 else (-90.0 + sweep)
                    val angleRad = tipAngle * PI / 180.0
                    val radius = arcSize.width / 2f
                    val tx = size.width / 2f + radius * cos(angleRad).toFloat()
                    val ty = size.height / 2f + radius * sin(angleRad).toFloat()

                    if (canDial) {
                        drawCircle(
                            color = SeenColors.Ink,
                            radius = 7.dp.toPx(),
                            center = Offset(tx, ty),
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 3.dp.toPx(),
                            center = Offset(tx, ty),
                        )
                    } else if (timer.running) {
                        // Subtle animated loader head so active & extended timers clearly feel alive
                        drawCircle(
                            color = arcColor.copy(alpha = pulseAlpha),
                            radius = 8.dp.toPx() * pulseScale,
                            center = Offset(tx, ty),
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 4.5.dp.toPx(),
                            center = Offset(tx, ty),
                        )
                        drawCircle(
                            color = arcColor,
                            radius = 2.5.dp.toPx(),
                            center = Offset(tx, ty),
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatSecondsMmSs(timer.secondsLeft),
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                        color = SeenColors.Ink,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when {
                            isFinished && timer.hasExtended -> "Extended session done"
                            isFinished -> "Done · drag ring or tap"
                            isStagedExtension -> "Extended · +${timer.extendedMinutes}m ready"
                            timer.running && isExtendedState -> "Extended mode ON"
                            timer.running -> "Focused"
                            timer.paused && isExtendedState -> "Extended paused · drag"
                            timer.paused -> "Paused · drag ring"
                            else -> "Drag ring (1–60m)"
                        },
                        fontSize = 11.sp,
                        fontWeight = if (isExtendedState && !isFinished) FontWeight.Medium else FontWeight.Normal,
                        color = if (isExtendedState && !isFinished) EXTEND_AMBER_DARK else SeenColors.Muted,
                    )
                }
            }

            // Quiet extend strip when timer hits 00:00
            if (isFinished) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (timer.hasExtended) {
                            "Extended once · wrap up and switch tasks"
                        } else {
                            "Completed! Drag dial or pick extra time"
                        },
                        fontSize = 12.sp,
                        color = SeenColors.Body,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        EXTEND_OPTIONS.forEach { mins ->
                            Surface(
                                color = SeenColors.Canvas,
                                border = BorderStroke(0.8.dp, SeenColors.Hairline),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.clickable { onExtendMinutes(mins) },
                            ) {
                                Text(
                                    text = "+${mins}m",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (timer.hasExtended) SeenColors.Muted else SeenColors.SuccessText,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Clean, spacious control bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (timer.running) {
                    Button(
                        onClick = onPause,
                        colors = ButtonDefaults.buttonColors(containerColor = SeenColors.SurfaceDark),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(17.dp))
                        Text(" Pause", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    if (!timer.hasExtended) {
                        TextButton(onClick = { onExtendMinutes(10) }) {
                            Text("+10m", fontSize = 13.sp, color = SeenColors.Muted)
                        }
                    }
                    TextButton(onClick = onCompleteAndLog) {
                        Text("Finish", fontSize = 13.sp, color = SeenColors.SuccessText, fontWeight = FontWeight.SemiBold)
                    }
                } else if (isFinished) {
                    if (CompletionToneManager.isLoopingRinging) {
                        Button(
                            onClick = { CompletionToneManager.stopAll() },
                            colors = ButtonDefaults.buttonColors(containerColor = SeenColors.SuccessText),
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text("Done · Stop Tune", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(onClick = onReset) {
                            Text("New 1h", fontSize = 13.sp, color = SeenColors.Muted)
                        }
                    } else {
                        Button(
                            onClick = onReset,
                            colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text("New 1h Session", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                } else if (isStagedExtension) {
                    Button(
                        onClick = onStartOrResume,
                        colors = ButtonDefaults.buttonColors(containerColor = EXTEND_AMBER),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = " Start +${timer.extendedMinutes}m Ext",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    TextButton(onClick = onReset) {
                        Text("Reset", fontSize = 13.sp, color = SeenColors.Muted)
                    }
                } else {
                    Button(
                        onClick = onStartOrResume,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isExtendedState) EXTEND_AMBER else SeenColors.Primary,
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = when {
                                timer.paused && isExtendedState -> " Resume Ext"
                                timer.paused -> " Resume"
                                else -> " Start ${timer.durationMinutes}m"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (timer.paused) {
                        TextButton(onClick = onReset) {
                            Text("Reset", fontSize = 13.sp, color = SeenColors.Muted)
                        }
                        TextButton(onClick = onCompleteAndLog) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = SeenColors.SuccessText,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(" Done", fontSize = 13.sp, color = SeenColors.SuccessText, fontWeight = FontWeight.SemiBold)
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
                modifier = Modifier.size(28.dp),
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
