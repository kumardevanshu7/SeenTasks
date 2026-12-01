package com.arigatolabs.seen1hr.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

@Composable
fun rememberSeenShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "seen_shimmer")
    val translateX by transition.animateFloat(
        initialValue = -350f,
        targetValue = 950f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer_x",
    )
    return Brush.linearGradient(
        colors = listOf(
            Color(0xFFE9E2D6),
            Color(0xFFF7F3EB),
            Color(0xFFE9E2D6),
        ),
        start = Offset(translateX, 0f),
        end = Offset(translateX + 340f, 180f),
    )
}

@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
    brush: Brush = rememberSeenShimmerBrush(),
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush),
    )
}

@Composable
fun ProgressSkeletonCard(brush: Brush = rememberSeenShimmerBrush()) {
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
                SkeletonBox(
                    modifier = Modifier
                        .width(148.dp)
                        .height(14.dp),
                    brush = brush,
                )
                SkeletonBox(
                    modifier = Modifier
                        .width(58.dp)
                        .height(14.dp),
                    brush = brush,
                )
            }
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp),
                shape = RoundedCornerShape(999.dp),
                brush = brush,
            )
        }
    }
}

@Composable
fun TimerSkeletonCard(brush: Brush = rememberSeenShimmerBrush()) {
    Surface(
        color = SeenColors.SurfaceSoft,
        border = BorderStroke(1.dp, SeenColors.Hairline),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkeletonBox(
                        modifier = Modifier
                            .width(96.dp)
                            .height(10.dp),
                        brush = brush,
                    )
                    SkeletonBox(
                        modifier = Modifier
                            .width(156.dp)
                            .height(16.dp),
                        brush = brush,
                    )
                }
                SkeletonBox(
                    modifier = Modifier
                        .width(46.dp)
                        .height(24.dp),
                    shape = RoundedCornerShape(999.dp),
                    brush = brush,
                )
            }

            Box(
                modifier = Modifier.size(196.dp),
                contentAlignment = Alignment.Center,
            ) {
                SkeletonBox(
                    modifier = Modifier.size(186.dp),
                    shape = CircleShape,
                    brush = brush,
                )
                Box(
                    modifier = Modifier
                        .size(152.dp)
                        .clip(CircleShape)
                        .background(SeenColors.SurfaceSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SkeletonBox(
                            modifier = Modifier
                                .width(102.dp)
                                .height(30.dp),
                            brush = brush,
                        )
                        SkeletonBox(
                            modifier = Modifier
                                .width(84.dp)
                                .height(10.dp),
                            brush = brush,
                        )
                    }
                }
            }

            SkeletonBox(
                modifier = Modifier
                    .width(136.dp)
                    .height(38.dp),
                shape = RoundedCornerShape(999.dp),
                brush = brush,
            )
        }
    }
}

@Composable
fun AddTaskSkeletonCard(brush: Brush = rememberSeenShimmerBrush()) {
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkeletonBox(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(8.dp),
                    brush = brush,
                )
                SkeletonBox(
                    modifier = Modifier
                        .width(78.dp)
                        .height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    brush = brush,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonBox(
                    modifier = Modifier
                        .width(110.dp)
                        .height(26.dp),
                    shape = RoundedCornerShape(999.dp),
                    brush = brush,
                )
                SkeletonBox(
                    modifier = Modifier
                        .width(92.dp)
                        .height(26.dp),
                    shape = RoundedCornerShape(999.dp),
                    brush = brush,
                )
            }
        }
    }
}

@Composable
fun TaskRowSkeletonCard(brush: Brush = rememberSeenShimmerBrush()) {
    Surface(
        color = SeenColors.SurfaceSoft,
        border = BorderStroke(1.dp, SeenColors.Hairline),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SkeletonBox(
                modifier = Modifier.size(26.dp),
                shape = CircleShape,
                brush = brush,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SkeletonBox(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(14.dp),
                    brush = brush,
                )
                SkeletonBox(
                    modifier = Modifier
                        .width(64.dp)
                        .height(10.dp),
                    brush = brush,
                )
            }
            SkeletonBox(
                modifier = Modifier
                    .width(78.dp)
                    .height(30.dp),
                shape = RoundedCornerShape(999.dp),
                brush = brush,
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
    }
}

@Composable
fun SessionRowSkeletonCard(brush: Brush = rememberSeenShimmerBrush()) {
    Surface(
        color = SeenColors.SurfaceSoft,
        border = BorderStroke(1.dp, SeenColors.Hairline),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                SkeletonBox(
                    modifier = Modifier
                        .width(132.dp)
                        .height(13.dp),
                    brush = brush,
                )
                SkeletonBox(
                    modifier = Modifier
                        .width(72.dp)
                        .height(10.dp),
                    brush = brush,
                )
            }
            SkeletonBox(
                modifier = Modifier
                    .width(56.dp)
                    .height(22.dp),
                shape = RoundedCornerShape(999.dp),
                brush = brush,
            )
        }
    }
}
