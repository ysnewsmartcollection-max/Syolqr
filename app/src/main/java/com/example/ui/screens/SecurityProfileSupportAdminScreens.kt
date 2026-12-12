package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.signOut
import com.example.core.syqr.SyqrSpec
import com.example.data.model.AdminSystemConfig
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

@Composable
fun SecuritySettingsScreen(viewModel: SyqrViewModel) {
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Smart Security Center", style = MaterialTheme.typography.headlineMedium, color = SyqrWhite)
        Text("Real cryptographic protection, URL threat analysis, and audit trail.", style = MaterialTheme.typography.bodySmall, color = SyqrMuted)

        Card(colors = CardDefaults.cardColors(containerColor = SyqrSurface), border = BorderStroke(1.dp, SyqrBorder)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Active Protections", style = MaterialTheme.typography.titleMedium, color = NeonCyan)
                Text("• Transport: HTTPS / TLS enforced by Firebase & Android Network Security", style = MaterialTheme.typography.bodySmall, color = SyqrWhite)
                Text("• Payload Confidentiality: AES-256-GCM + PBKDF2-HMAC-SHA256 (10,000 iter)", style = MaterialTheme.typography.bodySmall, color = SyqrWhite)
                Text("• Authenticity: HMAC-SHA256 Issuer Signature + CRC-16/CCITT Integrity", style = MaterialTheme.typography.bodySmall, color = SyqrWhite)
                Text("• Anti-Phishing: Punycode, raw IPv4, embedded credentials & risky scheme inspection", style = MaterialTheme.typography.bodySmall, color = SyqrWhite)
                Text("• Password Brute-Force Guard: 5 attempts / 60s sliding-window rate limiter", style = MaterialTheme.typography.bodySmall, color = SyqrWhite)
            }
        }

        profile?.let { prof ->
            Card(colors = CardDefaults.cardColors(containerColor = SyqrSurface), border = BorderStroke(1.dp, SyqrBorder)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Consented Scan Telemetry", style = MaterialTheme.typography.titleSmall, color = SyqrWhite)
                        Text("Allow sharing device model & approximate region when scanning Dynamic QRs.", style = MaterialTheme.typography.bodySmall, color = SyqrMuted)
                    }
                    Switch(
                        checked = prof.analyticsConsent,
                        onCheckedChange = { viewModel.updateProfile(prof.displayName, it) }
                    )
                }
            }
        }

        Text("Security Audit Logs (${auditLogs.size})", style = MaterialTheme.typography.titleMedium, color = StarmoonGold)
        if (auditLogs.isEmpty()) {
            Text("No audit events logged yet.", style = MaterialTheme.typography.bodySmall, color = SyqrMuted)
        } else {
            auditLogs.forEach { log ->
                Card(colors = CardDefaults.cardColors(containerColor = SyqrSurfaceVariant), border = BorderStroke(1.dp, SyqrBorder)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("${log.action} • ${log.severity}", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                        Text(log.details, style = MaterialTheme.typography.bodySmall, color = SyqrWhite)
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(
    viewModel: SyqrViewModel,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()

    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
    var consent by remember(profile?.analyticsConsent) { mutableStateOf(profile?.analyticsConsent ?: true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Account & Architecture", style = MaterialTheme.typography.headlineMedium, color = SyqrWhite)

        Card(colors = CardDefaults.cardColors(containerColor = SyqrSurface), border = BorderStroke(1.dp, SyqrBorder)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Email: ${profile?.email ?: "Loading..."}", style = MaterialTheme.typography.bodyMedium, color = NeonCyan)
                Text("Plan: ${profile?.plan?.uppercase() ?: "FREE"} • Role: ${profile?.role?.uppercase() ?: "USER"}", style = MaterialTheme.typography.labelMedium, color = StarmoonGold)
                Text("Sync Status: ${if (isOnline) "Connected to Cloud Firestore" else "Offline Local Room Cache"}", style = MaterialTheme.typography.bodySmall, color = if (isOnline) SyqrSuccess else SyqrMuted)

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Analytics Consent", style = MaterialTheme.typography.bodyMedium, color = SyqrWhite)
                    Switch(checked = consent, onCheckedChange = { consent = it })
                }

                Button(
                    onClick = { viewModel.updateProfile(displayName, consent) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = SyqrBlack)
                ) {
                    Text("Save Profile", fontWeight = FontWeight.Bold)
                }
            }
        }

        OutlinedButton(
            onClick = {
                signOut(credentialManager, scope, onSignOutComplete = onSignedOut)
            },
            modifier = Modifier.fillMaxWidth().testTag("sign_out_button"),
            border = BorderStroke(1.dp, SyqrDanger)
        ) {
            Text("Sign Out", color = SyqrDanger)
        }
    }
}

@Composable
fun HelpAndSupportScreen(viewModel: SyqrViewModel) {
    val tickets by viewModel.supportTickets.collectAsStateWithLifecycle()
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Help, Support & SYQR Spec", style = MaterialTheme.typography.headlineMedium, color = SyqrWhite)

        Card(colors = CardDefaults.cardColors(containerColor = SyqrSurface), border = BorderStroke(1.dp, SyqrBorder)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("SYQR Experimental Format Spec (v${SyqrSpec.FORMAT_VERSION})", style = MaterialTheme.typography.titleMedium, color = NeonCyan)
                Text("• Anchors: 4 Starmoon C-Crescents (TL=Right, TR=Left, BR=Up, BL=Left) + Central 7x7 4-Point Star", style = MaterialTheme.typography.bodySmall, color = SyqrWhite)
                Text("• Versions: V1 (29x29) through V6 (69x69) with 3x redundant 12-bit Format Ring", style = MaterialTheme.typography.bodySmall, color = SyqrWhite)
                Text("• Framing: Magic 'SY' (0x5359) + Flags + ContentType + Length + Payload + CRC-16/CCITT", style = MaterialTheme.typography.bodySmall, color = SyqrWhite)
                Text("• ECC: Interleaved Reed-Solomon over GF(2^8) (poly 0x11D), L/M/Q/H parity blocks", style = MaterialTheme.typography.bodySmall, color = SyqrWhite)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = SyqrSurface), border = BorderStroke(1.dp, SyqrBorder)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Submit Support Request", style = MaterialTheme.typography.titleMedium, color = StarmoonGold)
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Describe your issue or request") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        viewModel.submitSupportTicket(subject, message)
                        subject = ""
                        message = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = SyqrWhite)
                ) {
                    Text("Send Ticket")
                }
            }
        }

        Text("My Support Tickets (${tickets.size})", style = MaterialTheme.typography.titleMedium, color = SyqrWhite)
        tickets.forEach { ticket ->
            Card(colors = CardDefaults.cardColors(containerColor = SyqrSurfaceVariant), border = BorderStroke(1.dp, SyqrBorder)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${ticket.subject} [${ticket.status}]", style = MaterialTheme.typography.titleSmall, color = NeonCyan)
                    Text(ticket.message, style = MaterialTheme.typography.bodySmall, color = SyqrWhite)
                    if (ticket.adminReply.isNotBlank()) {
                        Text("Admin Reply: ${ticket.adminReply}", style = MaterialTheme.typography.bodySmall, color = StarmoonGold)
                    }
                }
            }
        }
    }
}

@Composable
fun AdminPanelScreen(viewModel: SyqrViewModel) {
    if (!viewModel.isAdmin) {
        Column(modifier = Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text("Access Denied: Admin Role Required", style = MaterialTheme.typography.titleLarge, color = SyqrDanger)
        }
        return
    }

    val adminUsers by viewModel.adminUsers.collectAsStateWithLifecycle()
    val adminQrs by viewModel.adminAllQrs.collectAsStateWithLifecycle()
    val config by viewModel.adminConfig.collectAsStateWithLifecycle()
    val tickets by viewModel.supportTickets.collectAsStateWithLifecycle()

    var maxFree by remember(config.maxDynamicQrsFree) { mutableStateOf(config.maxDynamicQrsFree.toString()) }
    var allowSyqr by remember(config.allowExperimentalSyqr) { mutableStateOf(config.allowExperimentalSyqr) }
    var maint by remember(config.maintenanceMode) { mutableStateOf(config.maintenanceMode) }
    var announcement by remember(config.announcement) { mutableStateOf(config.announcement) }
    var minVer by remember(config.minAppVersion) { mutableStateOf(config.minAppVersion) }

    LaunchedEffect(Unit) {
        viewModel.loadAdminDashboardData()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Admin Control Panel", style = MaterialTheme.typography.headlineMedium, color = SyqrDanger)
        Text("RBAC enforced by Firestore security rules.", style = MaterialTheme.typography.bodySmall, color = SyqrMuted)

        Card(colors = CardDefaults.cardColors(containerColor = SyqrSurface), border = BorderStroke(1.dp, SyqrBorder)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("System Limits & Health", style = MaterialTheme.typography.titleMedium, color = NeonCyan)
                OutlinedTextField(value = maxFree, onValueChange = { maxFree = it }, label = { Text("Free Plan Dynamic QR Limit") }, singleLine = true)
                OutlinedTextField(value = minVer, onValueChange = { minVer = it }, label = { Text("Minimum App Version") }, singleLine = true)
                OutlinedTextField(value = announcement, onValueChange = { announcement = it }, label = { Text("Global Announcement") }, singleLine = true)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Experimental SYQR Format Enabled", color = SyqrWhite)
                    Switch(checked = allowSyqr, onCheckedChange = { allowSyqr = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Maintenance Mode", color = SyqrWhite)
                    Switch(checked = maint, onCheckedChange = { maint = it })
                }
                Button(
                    onClick = {
                        viewModel.adminSaveSystemConfig(
                            AdminSystemConfig(
                                maxDynamicQrsFree = maxFree.toLongOrNull() ?: 25L,
                                allowExperimentalSyqr = allowSyqr,
                                minAppVersion = minVer,
                                maintenanceMode = maint,
                                announcement = announcement
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Publish System Update & Config")
                }
            }
        }

        Text("Users & Subscription Plans (${adminUsers.size})", style = MaterialTheme.typography.titleMedium, color = StarmoonGold)
        adminUsers.forEach { usr ->
            Card(colors = CardDefaults.cardColors(containerColor = SyqrSurfaceVariant), border = BorderStroke(1.dp, SyqrBorder)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${usr.displayName} (${usr.email})", style = MaterialTheme.typography.titleSmall, color = SyqrWhite)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("free", "pro", "enterprise").forEach { plan ->
                            FilterChip(
                                selected = usr.plan == plan,
                                onClick = { viewModel.adminUpdateUserPlan(usr.userId, plan) },
                                label = { Text(plan.uppercase()) }
                            )
                        }
                    }
                }
            }
        }

        Text("All Dynamic QRs (${adminQrs.size})", style = MaterialTheme.typography.titleMedium, color = NeonCyan)
        adminQrs.take(15).forEach { qr ->
            Surface(shape = RoundedCornerShape(10.dp), color = SyqrSurfaceVariant) {
                Text("${qr.title} (${qr.shortCode}) • Scans: ${qr.scanCount}", style = MaterialTheme.typography.bodySmall, color = SyqrWhite, modifier = Modifier.padding(10.dp))
            }
        }

        Text("Support Queue (${tickets.size})", style = MaterialTheme.typography.titleMedium, color = ElectricViolet)
        tickets.forEach { tkt ->
            var replyText by remember(tkt.id) { mutableStateOf(tkt.adminReply) }
            Card(colors = CardDefaults.cardColors(containerColor = SyqrSurface), border = BorderStroke(1.dp, SyqrBorder)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${tkt.subject} (${tkt.userEmail})", style = MaterialTheme.typography.titleSmall, color = SyqrWhite)
                    Text(tkt.message, style = MaterialTheme.typography.bodySmall, color = SyqrMuted)
                    OutlinedTextField(value = replyText, onValueChange = { replyText = it }, label = { Text("Admin Reply") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.adminReplyTicket(tkt.id, "RESOLVED", replyText) }) {
                            Text("Resolve & Reply")
                        }
                    }
                }
            }
        }
    }
}
