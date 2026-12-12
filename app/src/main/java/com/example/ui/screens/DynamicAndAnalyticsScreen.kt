package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DynamicQrRecord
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
import com.example.ui.theme.SyqrWhite
import com.example.ui.viewmodel.SyqrViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun DynamicManagerScreen(
    viewModel: SyqrViewModel,
    onOpenInStudio: () -> Unit,
    initialShowShared: Boolean = false
) {
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val ownedState by viewModel.dynamicQrsState.collectAsStateWithLifecycle()
    val sharedState by viewModel.sharedQrsState.collectAsStateWithLifecycle()
    val analyticsEvents by viewModel.selectedAnalytics.collectAsStateWithLifecycle()

    var showSharedTab by remember(initialShowShared) { mutableStateOf(initialShowShared) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingQr by remember { mutableStateOf<DynamicQrRecord?>(null) }
    var analyticsQr by remember { mutableStateOf<DynamicQrRecord?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Dynamic QR Cloud", style = MaterialTheme.typography.headlineMedium, color = SyqrWhite)
                Text("Update destinations, campaigns, expiry & passwords remotely.", style = MaterialTheme.typography.bodySmall, color = SyqrMuted)
            }
            Button(
                onClick = { showCreateDialog = true },
                enabled = isOnline,
                modifier = Modifier.testTag("create_dynamic_qr_button"),
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = SyqrBlack)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("New", fontWeight = FontWeight.Bold)
            }
        }

        if (!isOnline) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StarmoonGold.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, StarmoonGold.copy(alpha = 0.5f))
            ) {
                Text(
                    text = "Offline Mode: Dynamic QR remote edits require an active internet connection. Cached read-only state shown when available.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StarmoonGold,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !showSharedTab,
                onClick = { showSharedTab = false },
                label = { Text("My Dynamic QRs") }
            )
            FilterChip(
                selected = showSharedTab,
                onClick = { showSharedTab = true },
                label = { Text("Shared With Me") }
            )
        }

        val activeState = if (showSharedTab) sharedState else ownedState
        when (activeState) {
            UiState.Loading -> {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = NeonCyan)
                }
            }
            is UiState.Error -> {
                Text(activeState.message, color = SyqrDanger, style = MaterialTheme.typography.bodyMedium)
            }
            is UiState.Success -> {
                val list = activeState.data
                if (list.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SyqrSurfaceVariant),
                        border = BorderStroke(1.dp, SyqrBorder)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (showSharedTab) "No Dynamic QRs shared with you yet." else "No Dynamic QRs created yet.",
                                style = MaterialTheme.typography.titleSmall,
                                color = SyqrWhite
                            )
                        }
                    }
                } else {
                    list.forEach { qr ->
                        DynamicQrCard(
                            qr = qr,
                            isOwner = !showSharedTab,
                            onEdit = { editingQr = qr },
                            onDelete = { viewModel.deleteDynamicQr(qr) },
                            onPreviewCode = {
                                viewModel.generateDynamicCodePreview(qr)
                                onOpenInStudio()
                            },
                            onViewAnalytics = {
                                analyticsQr = qr
                                viewModel.loadAnalyticsForQr(qr.id)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        DynamicQrEditorDialog(
            existing = null,
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, cat, fmt, dest, biz, phone, email, camp, _, expDays, pass, sharedCsv ->
                viewModel.createDynamicQr(
                    title = title,
                    category = cat,
                    codeFormat = fmt,
                    destinationUrl = dest,
                    businessName = biz,
                    contactPhone = phone,
                    contactEmail = email,
                    campaignName = camp,
                    expiresDays = expDays,
                    passwordPlain = pass,
                    sharedEmailsCsv = sharedCsv
                )
                showCreateDialog = false
            }
        )
    }

    editingQr?.let { target ->
        DynamicQrEditorDialog(
            existing = target,
            onDismiss = { editingQr = null },
            onConfirm = { title, _, _, dest, biz, phone, email, camp, active, expDays, pass, sharedCsv ->
                viewModel.updateDynamicQr(
                    qr = target,
                    newTitle = title,
                    newDest = dest,
                    newBusiness = biz,
                    newPhone = phone,
                    newEmail = email,
                    newCampaign = camp,
                    active = active,
                    expiresDays = expDays,
                    newPasswordPlain = pass.ifBlank { null },
                    sharedCsv = sharedCsv
                )
                editingQr = null
            }
        )
    }

    analyticsQr?.let { target ->
        AlertDialog(
            onDismissRequest = { analyticsQr = null },
            title = { Text("Analytics: ${target.title}", color = NeonCyan) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Short Code: SYQR:DYN:${target.shortCode}", style = MaterialTheme.typography.labelMedium, color = StarmoonGold)
                    Text("Total Scans: ${target.scanCount}", style = MaterialTheme.typography.titleMedium, color = SyqrWhite)
                    if (analyticsEvents.isEmpty()) {
                        Text("No consented scan telemetry events recorded yet.", style = MaterialTheme.typography.bodySmall, color = SyqrMuted)
                    } else {
                        analyticsEvents.take(10).forEach { evt ->
                            Surface(shape = RoundedCornerShape(8.dp), color = SyqrSurfaceVariant) {
                                Text(
                                    text = "${evt.deviceModel} • ${evt.osVersion} • ${evt.regionLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SyqrWhite,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { analyticsQr = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun DynamicQrCard(
    qr: DynamicQrRecord,
    isOwner: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPreviewCode: () -> Unit,
    onViewAnalytics: () -> Unit
) {
    val expired = qr.expiresAtEpochMs > 0L && qr.expiresAtEpochMs < System.currentTimeMillis()
    Card(
        colors = CardDefaults.cardColors(containerColor = SyqrSurface),
        border = BorderStroke(1.dp, if (qr.active && !expired) SyqrBorder else SyqrDanger.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(qr.title, style = MaterialTheme.typography.titleMedium, color = SyqrWhite)
                    Text("SYQR:DYN:${qr.shortCode}", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = (if (qr.active && !expired) SyqrSuccess else SyqrDanger).copy(alpha = 0.16f)
                ) {
                    Text(
                        text = when {
                            expired -> "EXPIRED"
                            qr.active -> "ACTIVE"
                            else -> "PAUSED"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (qr.active && !expired) SyqrSuccess else SyqrDanger,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(qr.destinationUrl, style = MaterialTheme.typography.bodySmall, color = SyqrMuted)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Scans: ${qr.scanCount}", style = MaterialTheme.typography.labelMedium, color = StarmoonGold)
                if (qr.campaignName.isNotEmpty()) {
                    Text("Campaign: ${qr.campaignName}", style = MaterialTheme.typography.labelSmall, color = ElectricViolet)
                }
                if (qr.passwordProtected) {
                    Icon(Icons.Default.Lock, contentDescription = "Password Protected", tint = StarmoonGold, modifier = Modifier.size(14.dp))
                }
                if (qr.sharedWithEmails.isNotEmpty()) {
                    Icon(Icons.Default.Share, contentDescription = "Shared", tint = NeonCyan, modifier = Modifier.size(14.dp))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(onClick = onPreviewCode, modifier = Modifier.weight(1f)) {
                    Text("Preview")
                }
                if (isOwner) {
                    OutlinedButton(onClick = onViewAnalytics, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Analytics, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stats")
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Dynamic QR", tint = NeonCyan)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Dynamic QR", tint = SyqrDanger)
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicQrEditorDialog(
    existing: DynamicQrRecord?,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        cat: String,
        fmt: String,
        dest: String,
        biz: String,
        phone: String,
        email: String,
        camp: String,
        active: Boolean,
        expDays: Int,
        pass: String,
        sharedCsv: String
    ) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var destination by remember { mutableStateOf(existing?.destinationUrl.orEmpty()) }
    var format by remember { mutableStateOf(existing?.codeFormat ?: "SYQR_STARMOON") }
    var business by remember { mutableStateOf(existing?.businessName.orEmpty()) }
    var phone by remember { mutableStateOf(existing?.contactPhone.orEmpty()) }
    var email by remember { mutableStateOf(existing?.contactEmail.orEmpty()) }
    var campaign by remember { mutableStateOf(existing?.campaignName.orEmpty()) }
    var active by remember { mutableStateOf(existing?.active ?: true) }
    var expDays by remember { mutableIntStateOf(if (existing == null) 30 else -1) }
    var password by remember { mutableStateOf("") }
    var sharedCsv by remember { mutableStateOf(existing?.sharedWithEmails?.joinToString(", ").orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Create Dynamic QR" else "Edit Dynamic QR", color = NeonCyan) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *") }, singleLine = true)
                OutlinedTextField(value = destination, onValueChange = { destination = it }, label = { Text("Destination URL / Payload *") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = format == "SYQR_STARMOON",
                        onClick = { format = "SYQR_STARMOON" },
                        label = { Text("SYQR") }
                    )
                    FilterChip(
                        selected = format == "STANDARD_QR",
                        onClick = { format = "STANDARD_QR" },
                        label = { Text("Standard QR") }
                    )
                }
                OutlinedTextField(value = business, onValueChange = { business = it }, label = { Text("Business Name") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Contact Phone") }, singleLine = true)
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Contact Email") }, singleLine = true)
                OutlinedTextField(value = campaign, onValueChange = { campaign = it }, label = { Text("Campaign Name") }, singleLine = true)
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password Lock (blank = keep/none)") }, singleLine = true)
                OutlinedTextField(value = sharedCsv, onValueChange = { sharedCsv = it }, label = { Text("Share with Emails (comma-separated)") }, singleLine = true)
                if (existing != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Active Status", color = SyqrWhite)
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Never Expire", 7 to "7d", 30 to "30d", 90 to "90d").forEach { (d, lbl) ->
                        FilterChip(selected = expDays == d, onClick = { expDays = d }, label = { Text(lbl) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(title, "WEBSITE", format, destination, business, phone, email, campaign, active, expDays, password, sharedCsv)
                }
            ) {
                Text(if (existing == null) "Create" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
