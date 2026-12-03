package com.arigatolabs.seen1hr

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.core.content.ContextCompat
import com.arigatolabs.seen1hr.data.AlarmKind
import com.arigatolabs.seen1hr.data.AlarmStore
import com.arigatolabs.seen1hr.data.AlarmTimeCalculator
import com.arigatolabs.seen1hr.data.SeenAlarm
import com.arigatolabs.seen1hr.ui.AlarmCompanionMascot
import com.arigatolabs.seen1hr.ui.AlarmMascotMood
import com.arigatolabs.seen1hr.ui.Seen1HrTheme
import com.arigatolabs.seen1hr.ui.SeenColors

class AlarmRingActivity : ComponentActivity() {
    companion object {
        const val ACTION_CLOSE_RING_UI = "com.arigatolabs.seen1hr.ACTION_CLOSE_ALARM_RING_UI"
    }

    private val closeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_CLOSE_RING_UI) {
                finish()
            }
        }
    }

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

        ContextCompat.registerReceiver(
            this,
            closeReceiver,
            IntentFilter(ACTION_CLOSE_RING_UI),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        renderFromIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        renderFromIntent(intent)
    }

    private fun renderFromIntent(currentIntent: Intent?) {
        val alarmId = currentIntent?.getStringExtra(StandaloneAlarmScheduler.EXTRA_ALARM_ID)
        val isSnooze = currentIntent?.getBooleanExtra(StandaloneAlarmScheduler.EXTRA_IS_SNOOZE, false) == true
        val isTest = currentIntent?.getBooleanExtra(StandaloneAlarmScheduler.EXTRA_IS_TEST, false) == true

        val alarm = alarmId?.let { AlarmStore(applicationContext).getAlarmById(it) }
            ?: SeenAlarm(id = alarmId ?: "preview", label = "Wake Up Alarm", tag = "Wake Up")

        setContent {
            Seen1HrTheme {
                BackHandler {
                    if (isTest) {
                        StandaloneAlarmScheduler.stopRingingUiAndService(applicationContext)
                        finish()
                    }
                }
                AlarmRingScreen(
                    alarm = alarm,
                    isSnooze = isSnooze,
                    isTest = isTest,
                    onSnooze = {
                        if (isTest) {
                            StandaloneAlarmScheduler.stopRingingUiAndService(applicationContext)
                        } else {
                            StandaloneAlarmScheduler.snoozeActiveAlarm(applicationContext, alarm.id)
                        }
                        finish()
                    },
                    onDismiss = {
                        if (isTest) {
                            StandaloneAlarmScheduler.stopRingingUiAndService(applicationContext)
                        } else {
                            StandaloneAlarmScheduler.dismissActiveAlarm(applicationContext, alarm.id)
                        }
                        finish()
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(closeReceiver) }
        super.onDestroy()
    }
}

@Composable
private fun AlarmRingScreen(
    alarm: SeenAlarm,
    isSnooze: Boolean,
    isTest: Boolean,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val (hm, ampm) = AlarmTimeCalculator.formatTime12h(alarm.hour24, alarm.minute)
    val heroTime = if (alarm.kind == AlarmKind.CLOCK) {
        "$hm $ampm"
    } else {
        "${alarm.quickMinutes}:00"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SeenColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Brand Logo + Tag Pill
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.arigato_logo),
                contentDescription = "Seen 1hr Logo",
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(14.dp)),
            )
            Surface(
                color = SeenColors.SurfaceCard,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(0.8.dp, SeenColors.Hairline),
            ) {
                Text(
                    text = when {
                        isTest -> "TEST PREVIEW · ${alarm.tag.uppercase()}"
                        isSnooze -> "SNOOZED · ${alarm.tag.uppercase()}"
                        else -> "OFFLINE ALARM · ${alarm.tag.uppercase()}"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = SeenColors.PrimaryActive,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }

        // Celebratory Animated Companion Mascot + Crisp Time Display (Pic 2 style)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AlarmCompanionMascot(
                mood = AlarmMascotMood.Celebrate,
                size = 180.dp,
            )
            Text(
                text = heroTime,
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = SeenColors.Ink,
            )
            Text(
                text = alarm.label,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = SeenColors.Ink,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Time to rise and focus ✨",
                fontSize = 14.sp,
                color = SeenColors.Muted,
                textAlign = TextAlign.Center,
            )
        }

        // Bottom Pic 2 Style Dual Action Pill Bar (Snooze + Wide Dark Check Dismiss)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (alarm.snoozeEnabled && !isTest) {
                Surface(
                    onClick = onSnooze,
                    color = SeenColors.SurfaceCard,
                    border = BorderStroke(1.dp, SeenColors.Hairline),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.height(58.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Snooze,
                            contentDescription = "Snooze",
                            tint = SeenColors.Ink,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "${alarm.snoozeMinutes}m",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SeenColors.Ink,
                        )
                    }
                }
            }

            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Ink),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(58.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = if (isTest) "Stop Preview" else "Dismiss",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }
    }
}
