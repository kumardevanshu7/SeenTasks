package com.arigatolabs.seen1hr.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.arigatolabs.seen1hr.data.GoogleAuthCallback
import com.arigatolabs.seen1hr.data.PairedSession
import com.arigatolabs.seen1hr.data.StandaloneProfile
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors

private enum class LandingMode {
    SyncDesktop,
    StandaloneApp,
    OfflineAlarms,
}

@Composable
fun QrScanScreen(
    isConnecting: Boolean,
    errorMessage: String?,
    appVersionLabel: String,
    hasUpdateAvailable: Boolean,
    savedSyncSession: PairedSession? = null,
    savedStandaloneProfile: StandaloneProfile? = null,
    googleAuthCallback: GoogleAuthCallback? = null,
    onConsumeGoogleAuth: () -> Unit = {},
    onCheckUpdate: () -> Unit,
    onScannedOrPasted: (String) -> Unit,
    onResumeSyncSession: () -> Unit = {},
    onStartStandaloneApp: (StandaloneProfile) -> Unit = {},
    onOpenAlarmsOnly: () -> Unit = {},
    onClearError: () -> Unit,
) {
    val context = LocalContext.current
    var selectedMode by remember { mutableStateOf(LandingMode.SyncDesktop) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var showScanner by remember { mutableStateOf(hasCameraPermission) }
    var manualCode by remember { mutableStateOf("") }
    var lastScannedToken by remember { mutableStateOf("") }

    var localName by remember {
        mutableStateOf(savedStandaloneProfile?.displayName ?: savedSyncSession?.displayName ?: "")
    }
    var localIdentifier by remember {
        mutableStateOf(savedStandaloneProfile?.identifier ?: savedSyncSession?.email ?: "")
    }
    var signedInWithGoogle by remember { mutableStateOf(false) }
    var showLocalConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(googleAuthCallback?.id) {
        val cb = googleAuthCallback ?: return@LaunchedEffect
        selectedMode = LandingMode.StandaloneApp
        if (cb.name.isNotBlank()) localName = cb.name
        if (cb.email.isNotBlank()) localIdentifier = cb.email
        signedInWithGoogle = true
        showLocalConfirmDialog = true
        onConsumeGoogleAuth()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) showScanner = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SeenColors.Canvas)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                color = SeenColors.SurfaceDark,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = SeenColors.Primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column {
                Text(
                    text = "ARIGATO LABS · SEENTASKS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                    color = SeenColors.Muted,
                )
                Text(
                    text = "Seen 1hr",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Serif,
                    color = SeenColors.Ink,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onCheckUpdate) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = if (hasUpdateAvailable) SeenColors.PrimaryActive else SeenColors.Ink,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (hasUpdateAvailable) " Update!" else " $appVersionLabel",
                    fontSize = 11.sp,
                    color = if (hasUpdateAvailable) SeenColors.PrimaryActive else SeenColors.Ink,
                )
            }
        }

        // Three-category landing choice (Sync · Local App · Offline Alarm)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ModeChoiceCard(
                title = "Sync",
                subtitle = "Desktop QR",
                icon = Icons.Rounded.Sync,
                selected = selectedMode == LandingMode.SyncDesktop,
                onClick = { selectedMode = LandingMode.SyncDesktop },
                modifier = Modifier.weight(1f),
            )
            ModeChoiceCard(
                title = "Use as App",
                subtitle = "Phone only",
                icon = Icons.Rounded.PhoneAndroid,
                selected = selectedMode == LandingMode.StandaloneApp,
                onClick = { selectedMode = LandingMode.StandaloneApp },
                modifier = Modifier.weight(1f),
            )
            ModeChoiceCard(
                title = "Alarms",
                subtitle = "No sync",
                icon = Icons.Rounded.Alarm,
                selected = selectedMode == LandingMode.OfflineAlarms,
                onClick = { selectedMode = LandingMode.OfflineAlarms },
                modifier = Modifier.weight(1f),
            )
        }

        if (!errorMessage.isNullOrBlank()) {
            Surface(
                color = SeenColors.ErrorBg,
                border = BorderStroke(1.dp, Color(0xFFF2BCBC)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = errorMessage,
                    color = SeenColors.Error,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        if (selectedMode == LandingMode.SyncDesktop) {
            if (savedSyncSession != null) {
                Surface(
                    color = Color(0xFFF4F8F4),
                    border = BorderStroke(0.8.dp, Color(0xFFBBD7C3)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Saved Desktop Account",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SeenColors.SuccessText,
                            )
                            Text(
                                text = savedSyncSession.email.ifBlank { "Paired Workspace" },
                                fontSize = 13.sp,
                                color = SeenColors.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Button(
                            onClick = onResumeSyncSession,
                            colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Text("Resume", fontSize = 12.sp)
                        }
                    }
                }
            }

            Surface(
                color = SeenColors.SurfaceSoft,
                border = BorderStroke(1.dp, SeenColors.Hairline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCodeScanner,
                                contentDescription = null,
                                tint = SeenColors.PrimaryActive,
                            )
                            Text(
                                text = "Scan Desktop QR",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp,
                                color = SeenColors.Ink,
                            )
                        }

                        if (hasCameraPermission) {
                            TextButton(onClick = { showScanner = !showScanner }) {
                                Text(if (showScanner) "Pause Cam" else "Open Cam")
                            }
                        }
                    }

                    if (isConnecting) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(color = SeenColors.Primary)
                                Text(
                                    text = "Verifying pairing hash & syncing Firebase…",
                                    color = SeenColors.Body,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    } else if (hasCameraPermission && showScanner) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center,
                        ) {
                            QrCameraPreview(
                                onCodeDetected = { raw ->
                                    if (raw != lastScannedToken) {
                                        lastScannedToken = raw
                                        onClearError()
                                        onScannedOrPasted(raw)
                                    }
                                }
                            )
                            Box(
                                modifier = Modifier
                                    .size(210.dp)
                                    .border(2.5.dp, SeenColors.Primary, RoundedCornerShape(18.dp))
                            )
                        }
                        Text(
                            text = "Point camera at QR code on desktop Sep 1 hr page",
                            fontSize = 12.sp,
                            color = SeenColors.Muted,
                            textAlign = TextAlign.Center,
                        )
                    } else {
                        Surface(
                            color = SeenColors.Canvas,
                            border = BorderStroke(1.dp, SeenColors.Hairline),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = null,
                                    tint = SeenColors.Primary,
                                    modifier = Modifier.size(34.dp),
                                )
                                Text(
                                    text = "Camera permission needed to scan QR directly",
                                    fontSize = 13.sp,
                                    color = SeenColors.Body,
                                    textAlign = TextAlign.Center,
                                )
                                Button(
                                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                    colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
                                ) {
                                    Text("Scan QR with Camera")
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                color = SeenColors.SurfaceSoft,
                border = BorderStroke(1.dp, SeenColors.Hairline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = null,
                            tint = SeenColors.Ink,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Or Paste Pairing Code",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = SeenColors.Ink,
                        )
                    }
                    Text(
                        text = "Tap 'Copy code' on Sep 1 hr and paste st1hr_pair_... below if you cannot scan the screen.",
                        fontSize = 12.sp,
                        color = SeenColors.Muted,
                    )
                    OutlinedTextField(
                        value = manualCode,
                        onValueChange = {
                            manualCode = it
                            onClearError()
                        },
                        placeholder = { Text("Paste st1hr_pair_... or QR JSON") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = { onScannedOrPasted(manualCode) },
                        enabled = !isConnecting && manualCode.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Connect SeenTasks Account")
                    }
                }
            }
        } else if (selectedMode == LandingMode.StandaloneApp) {
            // Mode 2: Standalone Local App Mode (100% offline, isolated on phone)
            Surface(
                color = SeenColors.SurfaceSoft,
                border = BorderStroke(1.dp, SeenColors.Hairline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = SeenColors.PrimaryActive,
                        )
                        Text(
                            text = "Standalone App Mode",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = SeenColors.Ink,
                        )
                    }

                    Text(
                        text = "Use Seen 1hr locally on this phone — no QR needed. Sign in with Google or fill in details manually (even offline).",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = SeenColors.Body,
                    )

                    OutlinedButton(
                        onClick = {
                            onClearError()
                            val authUrl = Uri.parse("$DEFAULT_MAIN_SITE_URL/mobile-auth?app=seen1hr")
                            val customTabBundle = Bundle().apply {
                                putBinder("android.support.customtabs.extra.SESSION", null)
                            }
                            val customTabIntent = Intent(Intent.ACTION_VIEW, authUrl).apply {
                                putExtras(customTabBundle)
                                putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFFFAF9F5.toInt())
                            }
                            runCatching { context.startActivity(customTabIntent) }
                                .onFailure {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, authUrl))
                                    }
                                }
                        },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, SeenColors.Hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (signedInWithGoogle) "G  Signed in · Switch Google account" else "G  Sign in with Google",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SeenColors.Ink,
                        )
                    }

                    Text(
                        text = "OR CONTINUE LOCALLY",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = SeenColors.Muted,
                    )

                    OutlinedTextField(
                        value = localName,
                        onValueChange = { localName = it },
                        label = { Text("Profile Name (optional)") },
                        placeholder = { Text("e.g. Personal Focus") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = localIdentifier,
                        onValueChange = { localIdentifier = it },
                        label = { Text("Email or ID Label (optional)") },
                        placeholder = { Text("e.g. you@gmail.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Button(
                        onClick = { showLocalConfirmDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Continue as Local App", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
            // Mode 3: Offline Alarms & Wake Reminders (zero internet or sync needed)
            Surface(
                color = Color.White,
                border = BorderStroke(1.dp, SeenColors.Hairline),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AlarmCompanionMascot(
                        mood = AlarmMascotMood.Growing,
                        size = 112.dp,
                    )
                    Text(
                        text = "Offline Alarm System",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = SeenColors.Ink,
                    )
                    Text(
                        text = "No internet or Desktop sync needed. Works offline on this phone — wakes locked screens, survives reboots, supports snooze, weekday repeats & quick timers.",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = SeenColors.Body,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onOpenAlarmsOnly,
                        colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Ink),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Alarm,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(" Open Alarms", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        ArigatoFooterCard(siteUrl = DEFAULT_MAIN_SITE_URL)
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showLocalConfirmDialog) {
        val cleanName = localName.trim().ifBlank { "Local Focus" }
        val cleanId = localIdentifier.trim().ifBlank { "Phone-only workspace" }
        val matchesSyncedEmail = savedSyncSession?.email?.isNotBlank() == true &&
            cleanId.equals(savedSyncSession.email, ignoreCase = true)

        AlertDialog(
            onDismissRequest = { showLocalConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.PhoneAndroid,
                    contentDescription = null,
                    tint = SeenColors.PrimaryActive,
                )
            },
            title = { Text("Data Stays on This Phone") },
            text = {
                Text(
                    text = buildString {
                        append("In Standalone App mode, your tasks, focus sessions & logs are stored strictly inside this phone app — they will NOT sync to Desktop SeenTasks.")
                        if (matchesSyncedEmail) {
                            append("\n\nNote: Even though you entered \"$cleanId\", Desktop sync is turned off in App Mode.")
                        }
                    },
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLocalConfirmDialog = false
                        onStartStandaloneApp(
                            StandaloneProfile(
                                displayName = cleanName,
                                identifier = cleanId,
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SeenColors.Primary),
                ) {
                    Text("Start App Mode")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLocalConfirmDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ModeChoiceCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = if (selected) Color(0xFFFFF8F2) else SeenColors.SurfaceSoft,
        border = BorderStroke(
            width = if (selected) 1.4.dp else 0.8.dp,
            color = if (selected) SeenColors.Primary else SeenColors.Hairline,
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) SeenColors.PrimaryActive else SeenColors.Muted,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = SeenColors.Ink,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = SeenColors.Muted,
            )
        }
    }
}

@Composable
private fun QrCameraPreview(onCodeDetected: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val reader = remember {
        MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                    DecodeHintType.TRY_HARDER to true,
                )
            )
        }
    }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            try {
                cameraProviderRef?.unbindAll()
            } catch (_: Exception) {
            }
            cameraExecutor.shutdown()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener(
                {
                    try {
                        val cameraProvider = providerFuture.get()
                        cameraProviderRef = cameraProvider
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setTargetResolution(Size(960, 960))
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { imageAnalysis ->
                                imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                    val text = decodeQrFromProxy(reader, imageProxy)
                                    imageProxy.close()
                                    if (!text.isNullOrBlank()) {
                                        ContextCompat.getMainExecutor(ctx).execute {
                                            onCodeDetected(text)
                                        }
                                    }
                                }
                            }
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis,
                        )
                    } catch (_: Exception) {
                    }
                },
                ContextCompat.getMainExecutor(ctx),
            )
            previewView
        },
    )
}

private fun decodeQrFromProxy(reader: MultiFormatReader, image: ImageProxy): String? {
    val plane = image.planes.firstOrNull() ?: return null
    val width = image.width
    val height = image.height
    if (width <= 0 || height <= 0) return null

    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    val buffer = plane.buffer
    val data = ByteArray(width * height)

    if (rowStride == width && pixelStride == 1 && buffer.remaining() >= data.size) {
        buffer.get(data)
    } else {
        val rowBuffer = ByteArray(rowStride)
        for (row in 0 until height) {
            val remaining = buffer.remaining()
            if (remaining <= 0) break
            val bytesToRead = minOf(rowStride, remaining)
            buffer.get(rowBuffer, 0, bytesToRead)
            val rowOffset = row * width
            if (pixelStride == 1) {
                val copyLen = minOf(width, bytesToRead)
                System.arraycopy(rowBuffer, 0, data, rowOffset, copyLen)
            } else {
                for (col in 0 until width) {
                    val srcIdx = col * pixelStride
                    if (srcIdx < bytesToRead) {
                        data[rowOffset + col] = rowBuffer[srcIdx]
                    }
                }
            }
        }
    }

    return try {
        val source = PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false)
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        reader.decodeWithState(bitmap).text
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
    }
}
