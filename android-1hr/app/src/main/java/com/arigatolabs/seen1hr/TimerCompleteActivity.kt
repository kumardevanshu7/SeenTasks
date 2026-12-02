package com.arigatolabs.seen1hr

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arigatolabs.seen1hr.data.AuthPairingManager
import com.arigatolabs.seen1hr.data.TimerPersistence
import com.arigatolabs.seen1hr.ui.Seen1HrTheme
import com.arigatolabs.seen1hr.ui.SeenColors

class TimerCompleteActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )

        val authManager = AuthPairingManager(applicationContext)
        val timer = TimerPersistence.decode(authManager.loadTimerStateJson())
        val taskTitle = intent?.getStringExtra(TimerAlarmScheduler.EXTRA_TASK_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: timer.taskTitle
        val totalMin = intent?.getIntExtra(TimerAlarmScheduler.EXTRA_TOTAL_MIN, 60)
            ?: (timer.durationMinutes + timer.extendedMinutes)
        val hasExtended = intent?.getBooleanExtra(TimerAlarmScheduler.EXTRA_HAS_EXTENDED, timer.hasExtended)
            ?: timer.hasExtended

        setContent {
            Seen1HrTheme {
                LockScreenFinishCard(
                    taskTitle = taskTitle,
                    totalMin = totalMin,
                    hasExtended = hasExtended,
                    onExtend = { addMins ->
                        CompletionToneManager.stopAll()
                        TimerAlarmScheduler.cancelCompletionNotification(applicationContext)
                        stopService(Intent(applicationContext, TimerOverlayService::class.java))

                        val cur = TimerPersistence.decode(authManager.loadTimerStateJson())
                        val nextSecs = cur.secondsLeft.coerceAtLeast(0) + addMins * 60
                        val nextEnd = System.currentTimeMillis() + nextSecs * 1000L
                        val nextExt = cur.extendedMinutes + addMins
                        val nextState = cur.copy(
                            active = true,
                            running = true,
                            paused = false,
                            completed = false,
                            extendedMinutes = nextExt,
                            hasExtended = true,
                            secondsLeft = nextSecs,
                            endTimeMs = nextEnd,
                        )
                        authManager.saveTimerStateJson(TimerPersistence.encode(nextState))
                        TimerNotificationService.syncRunningNotification(
                            context = applicationContext,
                            running = true,
                            taskTitle = nextState.taskTitle,
                            endTimeMs = nextEnd,
                            extendedMinutes = nextExt,
                        )
                        TimerAlarmScheduler.scheduleExactCompletion(
                            context = applicationContext,
                            endTimeMs = nextEnd,
                            taskTitle = nextState.taskTitle,
                            totalMinutes = nextState.durationMinutes + nextExt,
                            hasExtended = true,
                        )
                        finish()
                    },
                    onOpenApp = {
                        CompletionToneManager.stopAll()
                        TimerAlarmScheduler.cancelCompletionNotification(applicationContext)
                        stopService(Intent(applicationContext, TimerOverlayService::class.java))
                        startActivity(
                            Intent(applicationContext, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                        )
                        finish()
                    },
                    onDismiss = {
                        CompletionToneManager.stopAll()
                        TimerAlarmScheduler.cancelCompletionNotification(applicationContext)
                        stopService(Intent(applicationContext, TimerOverlayService::class.java))
                        finish()
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            CompletionToneManager.stopAll()
        }
        super.onDestroy()
    }
}

@Composable
private fun LockScreenFinishCard(
    taskTitle: String,
    totalMin: Int,
    hasExtended: Boolean,
    onExtend: (Int) -> Unit,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SeenColors.Canvas)
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Top Branded Header with Arigato Logo
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.arigato_logo),
                contentDescription = "Arigato Labs Logo",
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp)),
            )
            Text(
                text = "Seen 1hr · Arigato Labs",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = SeenColors.Muted,
            )
        }

        // Calm Center Completion Hero
        Surface(
            color = SeenColors.SurfaceSoft,
            border = BorderStroke(0.8.dp, SeenColors.Hairline),
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(SeenColors.SuccessBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = SeenColors.SuccessText,
                        modifier = Modifier.size(34.dp),
                    )
                }

                Text(
                    text = "00:00",
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace,
                    color = SeenColors.Ink,
                )

                Text(
                    text = taskTitle,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Serif,
                    color = SeenColors.Ink,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = "${totalMin}m focus session complete",
                    fontSize = 13.sp,
                    color = SeenColors.SuccessText,
                    fontWeight = FontWeight.Medium,
                )

                if (!hasExtended) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(10, 20).forEach { mins ->
                            Surface(
                                color = Color.White,
                                border = BorderStroke(0.8.dp, SeenColors.Hairline),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.clickable { onExtend(mins) },
                            ) {
                                Text(
                                    text = "+${mins}m ext",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = SeenColors.PrimaryActive,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Clean Bottom Controls
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 32.dp, vertical = 14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Done & Dismiss", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = onOpenApp) {
                Text("Open Seen 1hr", fontSize = 13.sp, color = SeenColors.Muted)
            }
        }
    }
}
