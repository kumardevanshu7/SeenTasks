package com.arigatolabs.seen1hr.ui

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors

@Composable
fun QrScanScreen(
    isConnecting: Boolean,
    errorMessage: String?,
    appVersionLabel: String,
    hasUpdateAvailable: Boolean,
    onCheckUpdate: () -> Unit,
    onScannedOrPasted: (String) -> Unit,
    onClearError: () -> Unit,
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var showScanner by remember { mutableStateOf(hasCameraPermission) }
    var manualCode by remember { mutableStateOf("") }
    var lastScannedToken by remember { mutableStateOf("") }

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

        Text(
            text = "Dedicated 1-Hour Work phone companion. Open SeenTasks on desktop → Sep 1 hr → Create new hash value, then scan the QR code below to log in & sync.",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = SeenColors.Body,
        )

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

        Spacer(modifier = Modifier.height(4.dp))
        ArigatoFooterCard(siteUrl = DEFAULT_MAIN_SITE_URL)
        Spacer(modifier = Modifier.height(16.dp))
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
