package com.arigatolabs.seen1hr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arigatolabs.seen1hr.BuildConfig
import com.arigatolabs.seen1hr.data.OtaReleaseInfo
import com.arigatolabs.seen1hr.data.OtaUiState
import java.io.File

@Composable
fun OtaUpdateDialog(
    state: OtaUiState,
    onDismiss: () -> Unit,
    onStartDownload: (OtaReleaseInfo) -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onInstallApk: (OtaReleaseInfo, File) -> Unit,
    onRestartApp: () -> Unit,
) {
    when (state) {
        OtaUiState.Hidden -> Unit

        OtaUiState.Checking -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = { CircularProgressIndicator(color = SeenColors.Primary, modifier = Modifier.size(28.dp)) },
                title = { Text("Checking GitHub Updates") },
                text = { Text("Checking for the latest Seen 1hr release over internet...") },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("Hide") }
                },
            )
        }

        is OtaUiState.UpToDate -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = SeenColors.SuccessText,
                        modifier = Modifier.size(30.dp),
                    )
                },
                title = { Text("You Are Up To Date") },
                text = {
                    Text("Seen 1hr v${state.currentVersion} (build ${BuildConfig.VERSION_CODE}) is the latest version on GitHub.")
                },
                confirmButton = {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
                    ) {
                        Text("OK")
                    }
                },
            )
        }

        is OtaUiState.UpdateAvailable -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = SeenColors.PrimaryActive,
                        modifier = Modifier.size(32.dp),
                    )
                },
                title = { Text("New Update v${state.info.versionName}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Installed: v${BuildConfig.VERSION_NAME} → Latest: v${state.info.versionName}",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = SeenColors.Ink,
                        )
                        if (state.info.notes.isNotBlank()) {
                            Text(
                                text = state.info.notes,
                                fontSize = 13.sp,
                                color = SeenColors.Body,
                            )
                        }
                        Text(
                            text = "Downloads directly from GitHub inside the app — your login & timer stay preserved.",
                            fontSize = 12.sp,
                            color = SeenColors.Muted,
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onStartDownload(state.info) },
                        colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                        Text(" Download & Install")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Later") }
                },
            )
        }

        is OtaUiState.Downloading -> {
            AlertDialog(
                onDismissRequest = {},
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = SeenColors.Primary,
                        modifier = Modifier.size(30.dp),
                    )
                },
                title = { Text("Downloading v${state.info.versionName}…") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LinearProgressIndicator(
                            progress = { (state.progressPct / 100f).coerceIn(0f, 1f) },
                            color = SeenColors.Primary,
                            trackColor = SeenColors.SurfaceStrong,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp)),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${state.progressPct}%",
                                fontWeight = FontWeight.Bold,
                                color = SeenColors.Ink,
                            )
                            Text(
                                text = if (state.totalMb > 0f) {
                                    "%.1f / %.1f MB".format(state.downloadedMb, state.totalMb)
                                } else {
                                    "%.1f MB".format(state.downloadedMb)
                                },
                                fontSize = 12.sp,
                                color = SeenColors.Muted,
                            )
                        }
                    }
                },
                confirmButton = {},
            )
        }

        is OtaUiState.NeedsInstallPermission -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = SeenColors.PrimaryActive,
                        modifier = Modifier.size(30.dp),
                    )
                },
                title = { Text("Allow In-App Install Once") },
                text = {
                    Text("Update APK downloaded! Android needs one-time permission to allow Seen 1hr to install updates. Enable 'Allow from this source' and return here.")
                },
                confirmButton = {
                    Button(
                        onClick = onOpenPermissionSettings,
                        colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
                    ) {
                        Text("Open Permission")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                },
            )
        }

        is OtaUiState.ReadyRestartOrInstall -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = SeenColors.SuccessText,
                        modifier = Modifier.size(30.dp),
                    )
                },
                title = { Text("Install & Restart Seen 1hr") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Confirm 'Update' in Android's installer popup for v${state.info.versionName}.",
                            fontSize = 13.sp,
                            color = SeenColors.Body,
                        )
                        Text(
                            text = "Once installation finishes, tap 'Restart App Now' (or Open) to launch the updated version.",
                            fontSize = 12.sp,
                            color = SeenColors.Muted,
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onRestartApp,
                        colors = ButtonDefaults.buttonColors(containerColor = SeenColors.SuccessText),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                        Text(" Restart App Now")
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { onInstallApk(state.info, state.apkFile) }) {
                            Text("Install Prompt")
                        }
                        TextButton(onClick = onDismiss) {
                            Text("Close")
                        }
                    }
                },
            )
        }

        is OtaUiState.JustUpdated -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = SeenColors.SuccessText,
                        modifier = Modifier.size(32.dp),
                    )
                },
                title = { Text("Updated & Restarted!") },
                text = {
                    Column {
                        Text("Seen 1hr is now running v${state.versionName} (build ${BuildConfig.VERSION_CODE}).")
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Your Firebase login and 1-Hr timer sync are ready.",
                            fontSize = 12.sp,
                            color = SeenColors.Muted,
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
                    ) {
                        Text("Continue")
                    }
                },
            )
        }

        is OtaUiState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Update Failed") },
                text = { Text(state.message) },
                confirmButton = {
                    if (state.retryInfo != null) {
                        Button(
                            onClick = { onStartDownload(state.retryInfo) },
                            colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
                        ) {
                            Text("Retry")
                        }
                    } else {
                        TextButton(onClick = onDismiss) { Text("OK") }
                    }
                },
                dismissButton = {
                    if (state.retryInfo != null) {
                        TextButton(onClick = onDismiss) { Text("Close") }
                    }
                },
            )
        }
    }
}
