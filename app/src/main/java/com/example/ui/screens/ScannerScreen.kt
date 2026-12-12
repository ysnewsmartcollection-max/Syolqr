package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.security.ThreatLevel
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StarmoonGold
import com.example.ui.theme.SyqrBlack
import com.example.ui.theme.SyqrBorder
import com.example.ui.theme.SyqrDanger
import com.example.ui.theme.SyqrMuted
import com.example.ui.theme.SyqrSuccess
import com.example.ui.theme.SyqrSurface
import com.example.ui.theme.SyqrSurfaceVariant
import com.example.ui.theme.SyqrWarning
import com.example.ui.theme.SyqrWhite
import com.example.ui.viewmodel.ScanOutcome
import com.example.ui.viewmodel.SyqrViewModel
import java.util.concurrent.Executors

@Composable
fun ScannerScreen(
    viewModel: SyqrViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestScan by viewModel.latestScan.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var useFrontCamera by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var activeCamera by remember { mutableStateOf<Camera?>(null) }
    var manualInput by remember { mutableStateOf("") }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bmp = BitmapFactory.decodeStream(stream)
                    if (bmp != null) {
                        viewModel.decodeBitmapImage(bmp)
                    } else {
                        feedbackMessage = "Unable to decode selected image."
                    }
                }
            } catch (e: Exception) {
                feedbackMessage = e.localizedMessage ?: "Failed to read image"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "SYQR Dual-Engine Scanner",
            style = MaterialTheme.typography.headlineMedium,
            color = SyqrWhite
        )
        Text(
            text = "Detects Standard QR (single & multi-code) and Starmoon SYQR with automatic orientation & ECC repair.",
            style = MaterialTheme.typography.bodySmall,
            color = SyqrMuted
        )

        // Camera Viewport Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(SyqrSurface)
                .border(1.5.dp, NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
        ) {
            if (hasCameraPermission) {
                val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
                DisposableEffect(Unit) {
                    onDispose { analysisExecutor.shutdown() }
                }

                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                    },
                    update = { previewView ->
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                        cameraProviderFuture.addListener({
                            try {
                                val provider = cameraProviderFuture.get()
                                val preview = Preview.Builder().build().apply {
                                    surfaceProvider = previewView.surfaceProvider
                                }
                                val selector = if (useFrontCamera) {
                                    CameraSelector.DEFAULT_FRONT_CAMERA
                                } else {
                                    CameraSelector.DEFAULT_BACK_CAMERA
                                }
                                var lastAnalyzeMs = 0L
                                val analysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                    .apply {
                                        setAnalyzer(analysisExecutor) { imageProxy ->
                                            val now = System.currentTimeMillis()
                                            if (now - lastAnalyzeMs >= 320L) {
                                                lastAnalyzeMs = now
                                                val yPlane = imageProxy.planes[0]
                                                val buffer = yPlane.buffer
                                                val bytes = ByteArray(buffer.remaining())
                                                buffer.get(bytes)
                                                viewModel.onLiveFrameDecoded(bytes, imageProxy.width, imageProxy.height)
                                            }
                                            imageProxy.close()
                                        }
                                    }
                                provider.unbindAll()
                                val cam = provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                                activeCamera = cam
                                cam.cameraControl.enableTorch(torchEnabled && !useFrontCamera)
                                cam.cameraControl.setZoomRatio(zoomRatio)
                            } catch (_: Exception) {
                            }
                        }, ContextCompat.getMainExecutor(context))
                    }
                )

                // Scanner Reticle Overlay
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(190.dp)
                        .border(2.dp, NeonCyan.copy(alpha = 0.85f), RoundedCornerShape(18.dp))
                )

                // Top Overlay Controls
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!useFrontCamera) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SyqrBlack.copy(alpha = 0.72f)
                        ) {
                            IconButton(
                                onClick = {
                                    torchEnabled = !torchEnabled
                                    activeCamera?.cameraControl?.enableTorch(torchEnabled)
                                },
                                modifier = Modifier.testTag("scanner_torch_button")
                            ) {
                                Icon(
                                    imageVector = if (torchEnabled) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                                    contentDescription = "Toggle flashlight",
                                    tint = if (torchEnabled) StarmoonGold else SyqrWhite
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SyqrBlack.copy(alpha = 0.72f)
                    ) {
                        IconButton(
                            onClick = {
                                useFrontCamera = !useFrontCamera
                                torchEnabled = false
                            },
                            modifier = Modifier.testTag("scanner_camera_switch_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Cameraswitch,
                                contentDescription = "Switch front or rear camera",
                                tint = NeonCyan
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCodeScanner,
                        contentDescription = "Camera permission needed",
                        tint = NeonCyan,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Camera Access Required for Live Scanning",
                        style = MaterialTheme.typography.titleMedium,
                        color = SyqrWhite
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Grant camera permission or scan directly from your photo gallery.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SyqrMuted
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier.testTag("grant_camera_permission_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = SyqrBlack)
                    ) {
                        Text("Enable Camera Scanner", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (hasCameraPermission) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Zoom ${"%.1f".format(zoomRatio)}x", style = MaterialTheme.typography.labelMedium, color = SyqrMuted)
                Spacer(modifier = Modifier.width(12.dp))
                Slider(
                    value = zoomRatio,
                    onValueChange = {
                        zoomRatio = it
                        activeCamera?.cameraControl?.setZoomRatio(it)
                    },
                    valueRange = 1f..4f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan)
                )
            }
        }

        // Gallery Image Picker & Manual Decoder
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("scan_from_gallery_button"),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = SyqrWhite)
            ) {
                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Scan Gallery Image")
            }
        }

        // Manual / Dynamic Short-Code Resolver Box
        Card(
            colors = CardDefaults.cardColors(containerColor = SyqrSurfaceVariant),
            border = BorderStroke(1.dp, SyqrBorder)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Direct Payload / Dynamic Short-Code Inspector", style = MaterialTheme.typography.titleSmall, color = SyqrWhite)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = manualInput,
                        onValueChange = { manualInput = it },
                        label = { Text("Paste SYQR:DYN:<code> or payload") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (manualInput.isNotBlank()) {
                                viewModel.decodeManualPayloadText(manualInput)
                            }
                        },
                        modifier = Modifier.height(52.dp).testTag("decode_manual_button")
                    ) {
                        Text("Inspect")
                    }
                }
            }
        }

        if (feedbackMessage != null) {
            Text(
                text = feedbackMessage ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = StarmoonGold
            )
        }

        // Scan Result Sheet Card
        latestScan?.let { scan ->
            ScanOutcomeCard(
                scan = scan,
                context = context,
                onDismiss = { viewModel.clearLatestScan() },
                onVerifyDynamicPass = { code, pass ->
                    val res = viewModel.verifyDynamicPassword(code, pass)
                    feedbackMessage = res.exceptionOrNull()?.message ?: "Unlocked!"
                },
                onDecryptSyqr = { pass ->
                    val res = viewModel.decryptScannedSyqr(pass)
                    feedbackMessage = res.exceptionOrNull()?.message ?: "Decrypted!"
                },
                onVerifySignature = { secret ->
                    val valid = viewModel.verifyScannedSignature(secret)
                    feedbackMessage = if (valid) "Signature verified!" else "Signature mismatch!"
                }
            )
        }
    }
}

@Composable
private fun ScanOutcomeCard(
    scan: ScanOutcome,
    context: Context,
    onDismiss: () -> Unit,
    onVerifyDynamicPass: (String, String) -> Unit,
    onDecryptSyqr: (String) -> Unit,
    onVerifySignature: (String) -> Unit
) {
    var unlockInput by remember { mutableStateOf("") }
    var decryptInput by remember { mutableStateOf("") }
    var sigSecretInput by remember { mutableStateOf("") }

    val threatColor = when (scan.securityReport.threatLevel) {
        ThreatLevel.VERIFIED_SAFE -> SyqrSuccess
        ThreatLevel.CAUTION -> SyqrWarning
        ThreatLevel.DANGEROUS -> SyqrDanger
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scan_result_card"),
        colors = CardDefaults.cardColors(containerColor = SyqrSurface),
        border = BorderStroke(1.5.dp, if (scan.damagedMessage != null) SyqrDanger else NeonCyan)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(scan.technologyLabel, style = MaterialTheme.typography.titleMedium, color = NeonCyan)
                    if (scan.isSyqr && scan.damagedMessage == null) {
                        Text(
                            text = "Rot: ${scan.rotationDeg}° • ${scan.syqrEcc ?: "ECC"} • Repaired: ${scan.correctedBytes}B",
                            style = MaterialTheme.typography.labelSmall,
                            color = StarmoonGold
                        )
                    }
                    if (scan.multiCodesCount > 1) {
                        Text(
                            text = "${scan.multiCodesCount} codes detected in frame!",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricViolet
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close scan result", tint = SyqrMuted)
                }
            }

            if (scan.damagedMessage != null) {
                Text(
                    text = "Damaged or Unreadable Code: ${scan.damagedMessage}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SyqrDanger
                )
                return@Column
            }

            // Security Audit Banner
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = threatColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, threatColor.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = if (scan.securityReport.threatLevel == ThreatLevel.VERIFIED_SAFE) Icons.Default.VerifiedUser else Icons.Default.Warning,
                            contentDescription = null,
                            tint = threatColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(scan.securityReport.summary, style = MaterialTheme.typography.titleSmall, color = threatColor)
                    }
                    scan.securityReport.findings.forEach { finding ->
                        Text("• $finding", style = MaterialTheme.typography.bodySmall, color = SyqrWhite)
                    }
                }
            }

            // Dynamic Password Gate
            val dyn = scan.dynamicResolution
            if (dyn != null && dyn.passwordProtected) {
                Text("Password Required for '${dyn.title}'", style = MaterialTheme.typography.titleSmall, color = StarmoonGold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = unlockInput,
                        onValueChange = { unlockInput = it },
                        label = { Text("Enter Access Password") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { onVerifyDynamicPass(dyn.shortCode, unlockInput) }) {
                        Icon(Icons.Default.Key, contentDescription = null)
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SyqrSurfaceVariant
                ) {
                    Text(
                        text = scan.rawPayload,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SyqrWhite,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Encrypted SYQR Decryption Prompt
            if (scan.rawPayload.startsWith("SYQR-ENC1:")) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = decryptInput,
                        onValueChange = { decryptInput = it },
                        label = { Text("SYQR Passphrase") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { onDecryptSyqr(decryptInput) }) {
                        Text("Decrypt")
                    }
                }
            }

            // Signed SYQR Verification Prompt
            if (scan.rawPayload.contains("\"syqr_sig\"")) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = sigSecretInput,
                        onValueChange = { sigSecretInput = it },
                        label = { Text("Issuer Verification Key") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { onVerifySignature(sigSecretInput) }) {
                        Text("Verify")
                    }
                }
            }

            if (scan.extraCodes.isNotEmpty()) {
                Text("Additional Codes in Frame:", style = MaterialTheme.typography.labelMedium, color = ElectricViolet)
                scan.extraCodes.forEach { extra ->
                    Text("• $extra", style = MaterialTheme.typography.bodySmall, color = SyqrMuted)
                }
            }

            // Contextual Smart Actions
            val payload = scan.rawPayload
            val lower = payload.lowercase()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("SYQR Payload", payload))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy")
                }

                if ((lower.startsWith("https://") || lower.startsWith("http://")) &&
                    scan.securityReport.threatLevel != ThreatLevel.DANGEROUS
                ) {
                    Button(
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(payload)))
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = SyqrBlack)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Link")
                    }
                } else if (lower.startsWith("begin:vcard")) {
                    Button(
                        onClick = {
                            val name = Regex("FN:(.*)").find(payload)?.groupValues?.get(1)?.trim().orEmpty()
                            val phone = Regex("TEL[^:]*:(.*)").find(payload)?.groupValues?.get(1)?.trim().orEmpty()
                            val email = Regex("EMAIL[^:]*:(.*)").find(payload)?.groupValues?.get(1)?.trim().orEmpty()
                            val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
                                type = ContactsContract.RawContacts.CONTENT_TYPE
                                putExtra(ContactsContract.Intents.Insert.NAME, name)
                                putExtra(ContactsContract.Intents.Insert.PHONE, phone)
                                putExtra(ContactsContract.Intents.Insert.EMAIL, email)
                            }
                            context.startActivity(intent)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Contact")
                    }
                } else if (lower.startsWith("wifi:")) {
                    Button(
                        onClick = {
                            val ssid = Regex("S:([^;]+)").find(payload)?.groupValues?.get(1).orEmpty()
                            val pass = Regex("P:([^;]*)").find(payload)?.groupValues?.get(1).orEmpty()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && ssid.isNotEmpty()) {
                                val wifiMgr = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
                                val builder = WifiNetworkSuggestion.Builder().setSsid(ssid)
                                if (pass.isNotEmpty()) builder.setWpa2Passphrase(pass)
                                wifiMgr?.addNetworkSuggestions(listOf(builder.build()))
                            }
                            context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Connect Wi-Fi")
                    }
                } else if (lower.startsWith("upi://pay")) {
                    Button(
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(payload))) }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = StarmoonGold, contentColor = SyqrBlack)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pay via UPI App")
                    }
                }
            }

            if (lower.startsWith("upi://pay")) {
                Text(
                    text = "Payment Safety Notice: SYQR hands off UPI URIs to your authorized banking app and never confirms settlement without payment-provider verification.",
                    style = MaterialTheme.typography.labelSmall,
                    color = StarmoonGold
                )
            }
        }
    }
}
