package com.arigatolabs.seen1hr.ui

import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.arigatolabs.seen1hr.CompletionToneManager
import com.arigatolabs.seen1hr.data.TimerSettingsState

@Composable
fun TimerSettingsDialog(
    state: TimerSettingsState,
    onUpdateState: (TimerSettingsState) -> Unit,
    onPickDeviceTone: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val canDrawOverlays = Settings.canDrawOverlays(context)
    val canFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() ?: true
    } else {
        true
    }

    Dialog(
        onDismissRequest = {
            CompletionToneManager.stopAll()
            onDismiss()
        },
    ) {
        Surface(
            color = SeenColors.Canvas,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(0.8.dp, SeenColors.Hairline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Settings",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Serif,
                            color = SeenColors.Ink,
                        )
                        Text(
                            text = "Completion screen & sound",
                            fontSize = 12.sp,
                            color = SeenColors.Muted,
                        )
                    }
                    IconButton(
                        onClick = {
                            CompletionToneManager.stopAll()
                            onDismiss()
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = SeenColors.Muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Finish Display Switches
                Surface(
                    color = Color.White,
                    border = BorderStroke(0.8.dp, SeenColors.Hairline),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        SettingSwitchRow(
                            title = "Lock Screen Finish",
                            subtitle = if (canFullScreen) {
                                "Show full card with logo at 00:00"
                            } else {
                                "Tap Allow to show on lock screen"
                            },
                            checked = state.lockScreenEnabled,
                            actionLabel = if (state.lockScreenEnabled && !canFullScreen && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) "Allow" else null,
                            onAction = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                                Uri.parse("package:${context.packageName}"),
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                            },
                            onCheckedChange = {
                                onUpdateState(state.copy(lockScreenEnabled = it))
                            },
                        )

                        HorizontalDivider(color = SeenColors.Hairline.copy(alpha = 0.7f), thickness = 0.7.dp, modifier = Modifier.padding(horizontal = 14.dp))

                        SettingSwitchRow(
                            title = "Floating Overlay",
                            subtitle = if (canDrawOverlays) {
                                "Pop card over apps when unlocked"
                            } else {
                                "Grant display over other apps once"
                            },
                            checked = state.overlayEnabled,
                            actionLabel = if (state.overlayEnabled && !canDrawOverlays) "Allow" else null,
                            onAction = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${context.packageName}"),
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            },
                            onCheckedChange = {
                                onUpdateState(state.copy(overlayEnabled = it))
                            },
                        )

                        HorizontalDivider(color = SeenColors.Hairline.copy(alpha = 0.7f), thickness = 0.7.dp, modifier = Modifier.padding(horizontal = 14.dp))

                        SettingSwitchRow(
                            title = "Vibrate on Finish",
                            subtitle = "Gentle pulse when timer hits 00:00",
                            checked = state.vibrateEnabled,
                            actionLabel = null,
                            onAction = {},
                            onCheckedChange = {
                                onUpdateState(state.copy(vibrateEnabled = it))
                            },
                        )
                    }
                }

                // Completion Tune Picker
                Text(
                    text = "Completion Tune",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SeenColors.Ink,
                )

                Surface(
                    color = Color.White,
                    border = BorderStroke(0.8.dp, SeenColors.Hairline),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        CompletionToneManager.curatedTunes.forEach { tune ->
                            val selected = state.selectedToneId == tune.id
                            TuneOptionRow(
                                title = tune.title,
                                subtitle = tune.subtitle,
                                selected = selected,
                                showPlay = true,
                                onSelect = {
                                    onUpdateState(state.copy(selectedToneId = tune.id))
                                    CompletionToneManager.previewTone(context, tune.id)
                                },
                                onPreview = {
                                    CompletionToneManager.previewTone(context, tune.id)
                                },
                            )
                            HorizontalDivider(
                                color = SeenColors.Hairline.copy(alpha = 0.7f),
                                thickness = 0.7.dp,
                                modifier = Modifier.padding(horizontal = 14.dp),
                            )
                        }

                        // Phone Custom Tone Row
                        val isCustom = state.selectedToneId == "device_custom"
                        TuneOptionRow(
                            title = state.customToneTitle ?: "Phone Tone…",
                            subtitle = if (state.customToneUri != null) "Custom ringtone" else "Choose from device",
                            selected = isCustom,
                            showPlay = state.customToneUri != null,
                            leadingIcon = Icons.Rounded.MusicNote,
                            onSelect = {
                                CompletionToneManager.stopAll()
                                onPickDeviceTone()
                            },
                            onPreview = {
                                CompletionToneManager.previewTone(context, "device_custom", state.customToneUri)
                            },
                        )

                        HorizontalDivider(
                            color = SeenColors.Hairline.copy(alpha = 0.7f),
                            thickness = 0.7.dp,
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )

                        // Silent Option
                        TuneOptionRow(
                            title = "Silent",
                            subtitle = "Visual alert only",
                            selected = state.selectedToneId == "silent",
                            showPlay = false,
                            onSelect = {
                                CompletionToneManager.stopAll()
                                onUpdateState(state.copy(selectedToneId = "silent"))
                            },
                            onPreview = {},
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = {
                            CompletionToneManager.stopAll()
                            onDismiss()
                        },
                    ) {
                        Text("Done", color = SeenColors.PrimaryActive, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    actionLabel: String?,
    onAction: () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = SeenColors.Ink,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = SeenColors.Muted,
                maxLines = 2,
            )
        }
        if (actionLabel != null) {
            Surface(
                color = Color(0xFFFFF3E0),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onAction),
            ) {
                Text(
                    text = actionLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFB45309),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SeenColors.Primary,
            ),
        )
    }
}

@Composable
private fun TuneOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    showPlay: Boolean,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onSelect: () -> Unit,
    onPreview: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .background(if (selected) Color(0xFFFFF8F2) else Color.Transparent)
            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(if (selected) SeenColors.Primary else SeenColors.SurfaceSoft),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = SeenColors.Muted,
                    modifier = Modifier.size(12.dp),
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = SeenColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = SeenColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (showPlay) {
            IconButton(
                onClick = onPreview,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Preview",
                    tint = SeenColors.PrimaryActive,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
