package com.arigatolabs.seen1hr.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

enum class AlarmMascotMood {
    Sleeping,
    Growing,
    Celebrate,
}

@Composable
fun AlarmCompanionMascot(
    mood: AlarmMascotMood,
    modifier: Modifier = Modifier,
    size: Dp = 132.dp,
) {
    val transition = rememberInfiniteTransition(label = "alarm_mascot")
    val breath by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mood) {
                    AlarmMascotMood.Celebrate -> 900
                    AlarmMascotMood.Growing -> 1600
                    AlarmMascotMood.Sleeping -> 2600
                },
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breath",
    )
    val wingPhase by transition.animateFloat(
        initialValue = -6f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (mood == AlarmMascotMood.Celebrate) 420 else 1200,
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "wing",
    )
    val blinkCycle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "blink",
    )
    val confettiDrift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "confetti",
    )

    val isBlinking = blinkCycle > 0.94f

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h * 0.56f
            val bodyRadius = w * 0.25f

            val bobOffset = when (mood) {
                AlarmMascotMood.Celebrate -> -breath * w * 0.045f
                AlarmMascotMood.Growing -> -breath * w * 0.025f
                AlarmMascotMood.Sleeping -> breath * w * 0.012f
            }

            // Soft circular aura halo behind mascot (like Pic 1 & Pic 2)
            drawCircle(
                color = when (mood) {
                    AlarmMascotMood.Celebrate -> Color(0xFFF0EDE6)
                    AlarmMascotMood.Growing -> Color(0xFFFFEFE6).copy(alpha = 0.55f + 0.35f * breath)
                    AlarmMascotMood.Sleeping -> SeenColors.SurfaceSoft.copy(alpha = 0.7f)
                },
                radius = bodyRadius * (1.42f + 0.08f * breath),
                center = Offset(cx, cy - bodyRadius * 0.08f),
            )

            // Floating celebratory confetti arcs (Pic 2 vibe)
            if (mood == AlarmMascotMood.Celebrate) {
                val confettiColors = listOf(
                    Color(0xFFCC785C),
                    Color(0xFFE8A55A),
                    Color(0xFF3B82F6),
                    Color(0xFF8B5CF6),
                    Color(0xFF10B981),
                )
                val anchors = listOf(
                    Triple(0.14f, 0.18f, 18f),
                    Triple(0.84f, 0.16f, -32f),
                    Triple(0.08f, 0.52f, 65f),
                    Triple(0.90f, 0.48f, -55f),
                    Triple(0.20f, 0.84f, -20f),
                    Triple(0.82f, 0.82f, 40f),
                    Triple(0.50f, 0.08f, 10f),
                )
                anchors.forEachIndexed { idx, (ax, ay, baseDeg) ->
                    val phase = (confettiDrift + idx * 0.17f) % 1f
                    val floatY = sin(phase * 2f * PI).toFloat() * (w * 0.035f)
                    val px = w * ax
                    val py = h * ay + floatY
                    val arcSize = w * 0.085f
                    rotate(degrees = baseDeg + phase * 36f, pivot = Offset(px, py)) {
                        drawArc(
                            color = confettiColors[idx % confettiColors.size],
                            startAngle = 15f,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset(px - arcSize / 2f, py - arcSize / 2f),
                            size = Size(arcSize, arcSize),
                            style = Stroke(width = w * 0.028f, cap = StrokeCap.Round),
                        )
                    }
                }
            }

            val birdY = cy + bobOffset
            val legTop = birdY + bodyRadius * 0.82f
            val legBottom = cy + bodyRadius * 1.18f

            // Two crisp little bird legs + feet
            val strokeThin = w * 0.022f
            drawLine(
                color = SeenColors.Ink,
                start = Offset(cx - bodyRadius * 0.24f, legTop),
                end = Offset(cx - bodyRadius * 0.26f, legBottom),
                strokeWidth = strokeThin,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = SeenColors.Ink,
                start = Offset(cx + bodyRadius * 0.16f, legTop),
                end = Offset(cx + bodyRadius * 0.16f, legBottom),
                strokeWidth = strokeThin,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = SeenColors.Ink,
                start = Offset(cx - bodyRadius * 0.26f, legBottom),
                end = Offset(cx - bodyRadius * 0.08f, legBottom),
                strokeWidth = strokeThin,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = SeenColors.Ink,
                start = Offset(cx + bodyRadius * 0.16f, legBottom),
                end = Offset(cx + bodyRadius * 0.34f, legBottom),
                strokeWidth = strokeThin,
                cap = StrokeCap.Round,
            )

            // Tail tuft on left side
            val tailPath = Path().apply {
                moveTo(cx - bodyRadius * 0.85f, birdY - bodyRadius * 0.05f)
                lineTo(cx - bodyRadius * 1.24f, birdY - bodyRadius * 0.32f)
                lineTo(cx - bodyRadius * 1.10f, birdY + bodyRadius * 0.12f)
                close()
            }
            drawPath(tailPath, color = SeenColors.Ink)

            // Colorful Super Chick crest feathers when celebrating / active accent
            if (mood == AlarmMascotMood.Celebrate) {
                val crest = listOf(
                    Triple(-0.18f, -1.25f, Color(0xFFE11D48)),
                    Triple(0.02f, -1.38f, Color(0xFFE8A55A)),
                    Triple(0.22f, -1.28f, Color(0xFF3B82F6)),
                )
                crest.forEach { (dx, dy, col) ->
                    drawCircle(
                        color = col,
                        radius = bodyRadius * 0.20f,
                        center = Offset(cx + bodyRadius * dx, birdY + bodyRadius * dy),
                    )
                }
            } else {
                // Single minimal warm coral head tuft
                val tuftPath = Path().apply {
                    moveTo(cx - bodyRadius * 0.05f, birdY - bodyRadius * 0.92f)
                    lineTo(cx - bodyRadius * 0.22f, birdY - bodyRadius * 1.22f)
                    lineTo(cx + bodyRadius * 0.15f, birdY - bodyRadius * 0.94f)
                    close()
                }
                drawPath(tuftPath, color = SeenColors.Ink)
            }

            // Plump round charcoal chick body
            drawCircle(
                color = SeenColors.Ink,
                radius = bodyRadius,
                center = Offset(cx, birdY),
            )

            // Cute warm coral beak on right side
            val beakColor = Color(0xFFCC785C)
            val beakPath = Path().apply {
                moveTo(cx + bodyRadius * 0.88f, birdY - bodyRadius * 0.26f)
                lineTo(cx + bodyRadius * 1.28f, birdY - bodyRadius * 0.12f)
                lineTo(cx + bodyRadius * 0.88f, birdY + bodyRadius * 0.04f)
                close()
            }
            drawPath(beakPath, color = beakColor)

            // Gently flapping tiny charcoal-highlight wing
            rotate(
                degrees = if (mood == AlarmMascotMood.Sleeping) 0f else wingPhase,
                pivot = Offset(cx - bodyRadius * 0.1f, birdY + bodyRadius * 0.12f),
            ) {
                drawOval(
                    color = Color(0xFF2B2A28),
                    topLeft = Offset(cx - bodyRadius * 0.56f, birdY - bodyRadius * 0.04f),
                    size = Size(bodyRadius * 0.68f, bodyRadius * 0.44f),
                )
            }

            // Expressive white eye + dark pupil (or calm closed lid when sleeping/blinking)
            val eyeCenter = Offset(cx + bodyRadius * 0.36f, birdY - bodyRadius * 0.26f)
            if (mood == AlarmMascotMood.Sleeping || isBlinking) {
                drawArc(
                    color = Color.White,
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(eyeCenter.x - bodyRadius * 0.18f, eyeCenter.y - bodyRadius * 0.12f),
                    size = Size(bodyRadius * 0.36f, bodyRadius * 0.24f),
                    style = Stroke(width = w * 0.022f, cap = StrokeCap.Round),
                )
            } else {
                drawCircle(
                    color = Color.White,
                    radius = bodyRadius * 0.22f,
                    center = eyeCenter,
                )
                drawCircle(
                    color = SeenColors.Ink,
                    radius = bodyRadius * 0.10f,
                    center = Offset(eyeCenter.x + bodyRadius * 0.05f, eyeCenter.y),
                )
            }

            // Top-right dark check badge in Celebrate mode (matches Pic 2)
            if (mood == AlarmMascotMood.Celebrate) {
                val badgeCenter = Offset(cx + bodyRadius * 1.02f, birdY - bodyRadius * 1.02f)
                val badgeR = bodyRadius * 0.32f
                drawCircle(color = SeenColors.Ink, radius = badgeR, center = badgeCenter)
                val checkPath = Path().apply {
                    moveTo(badgeCenter.x - badgeR * 0.42f, badgeCenter.y + badgeR * 0.02f)
                    lineTo(badgeCenter.x - badgeR * 0.10f, badgeCenter.y + badgeR * 0.34f)
                    lineTo(badgeCenter.x + badgeR * 0.44f, badgeCenter.y - badgeR * 0.28f)
                }
                drawPath(
                    path = checkPath,
                    color = Color.White,
                    style = Stroke(width = w * 0.022f, cap = StrokeCap.Round),
                )
            }
        }
    }
}
