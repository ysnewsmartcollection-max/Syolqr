package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.StarmoonSymbol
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
import com.example.ui.viewmodel.SyqrViewModel
import com.example.ui.viewmodel.UiState

object SyqrRoutes {
    const val DASHBOARD = "dashboard"
    const val GENERATOR = "generator"
    const val SCANNER = "scanner"
    const val DYNAMIC = "dynamic"
    const val LIBRARY = "library"
    const val FAVORITES = "favorites"
    const val HISTORY = "history"
    const val SHARED = "shared"
    const val SECURITY = "security"
    const val PROFILE = "profile"
    const val SUPPORT = "support"
    const val ADMIN = "admin"
}

@Composable
fun DashboardScreen(
    viewModel: SyqrViewModel,
    onNavigate: (String) -> Unit
) {
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val savedCodes by viewModel.savedCodes.collectAsStateWithLifecycle()
    val scanHistory by viewModel.scanHistory.collectAsStateWithLifecycle()
    val dynamicState by viewModel.dynamicQrsState.collectAsStateWithLifecycle()
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val adminConfig by viewModel.adminConfig.collectAsStateWithLifecycle()

    val dynamicCount = (dynamicState as? UiState.Success)?.data?.size ?: 0
    val totalScans = (dynamicState as? UiState.Success)?.data?.sumOf { it.scanCount } ?: 0L

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Hero Banner with Live Online/Offline Status
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(SyqrSurface)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_starmoon_hero),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(0.35f)
            )
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StarmoonSymbol(size = 44.dp)
                        Column {
                            Text("SYQR", style = MaterialTheme.typography.headlineMedium, color = SyqrWhite)
                            Text("ONE CODE – ALL POSSIBILITIES", style = MaterialTheme.typography.labelSmall, color = StarmoonGold)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = (if (isOnline) SyqrSuccess else SyqrWarning).copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, if (isOnline) SyqrSuccess else SyqrWarning)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = if (isOnline) SyqrSuccess else SyqrWarning,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isOnline) "ONLINE" else "OFFLINE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isOnline) SyqrSuccess else SyqrWarning
                            )
                        }
                    }
                }

                if (adminConfig.announcement.isNotBlank()) {
                    Text(adminConfig.announcement, style = MaterialTheme.typography.bodySmall, color = NeonCyan)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onNavigate(SyqrRoutes.GENERATOR) },
                        modifier = Modifier.weight(1f).testTag("dash_create_qr"),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = SyqrBlack)
                    ) {
                        Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create QR", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { onNavigate(SyqrRoutes.SCANNER) },
                        modifier = Modifier.weight(1f).testTag("dash_scan_qr"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = SyqrWhite)
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scan QR", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // KPI Telemetry Strip
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("Saved Codes", savedCodes.size.toString(), NeonCyan, Modifier.weight(1f))
            MetricTile("Dynamic QRs", dynamicCount.toString(), ElectricViolet, Modifier.weight(1f))
            MetricTile("Cloud Scans", totalScans.toString(), StarmoonGold, Modifier.weight(1f))
            MetricTile("History", scanHistory.size.toString(), SyqrSuccess, Modifier.weight(1f))
        }

        // All-in-One Dashboard Modules Grid
        Text("Command Center", style = MaterialTheme.typography.titleLarge, color = SyqrWhite)

        val tiles = buildList {
            add(DashTile("Create QR / SYQR", "25 universal types + Studio", Icons.Default.QrCode2, NeonCyan, SyqrRoutes.GENERATOR))
            add(DashTile("Scan Code", "Camera, Gallery & Multi-QR", Icons.Default.QrCodeScanner, ElectricViolet, SyqrRoutes.SCANNER))
            add(DashTile("My SYQR Codes", "Offline & cloud saved vault", Icons.Default.Star, StarmoonGold, SyqrRoutes.LIBRARY))
            add(DashTile("Dynamic Manager", "Live links, expiry & lock", Icons.Default.CloudSync, NeonCyan, SyqrRoutes.DYNAMIC))
            add(DashTile("Analytics", "Campaign & device telemetry", Icons.Default.Analytics, SyqrSuccess, SyqrRoutes.DYNAMIC))
            add(DashTile("Scan History", "Decoded codes & verification", Icons.Default.History, ElectricViolet, SyqrRoutes.HISTORY))
            add(DashTile("Favorites", "Pinned codes & scans", Icons.Default.Favorite, StarmoonGold, SyqrRoutes.FAVORITES))
            add(DashTile("Shared QR Codes", "Collaborator access list", Icons.Default.Share, NeonCyan, SyqrRoutes.SHARED))
            add(DashTile("Security Settings", "AES-GCM, HMAC & Audit Logs", Icons.Default.Security, SyqrSuccess, SyqrRoutes.SECURITY))
            add(DashTile("Profile", "${profile?.displayName ?: "Account"} • ${profile?.plan?.uppercase() ?: "FREE"}", Icons.Default.Person, ElectricViolet, SyqrRoutes.PROFILE))
            add(DashTile("Help & Support", "SYQR Spec & Support Desk", Icons.AutoMirrored.Filled.Help, StarmoonGold, SyqrRoutes.SUPPORT))
            if (viewModel.isAdmin) {
                add(DashTile("Admin Panel", "RBAC, limits & system health", Icons.Default.AdminPanelSettings, SyqrDanger, SyqrRoutes.ADMIN))
            }
        }

        tiles.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { tile ->
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onNavigate(tile.route) }
                            .testTag("tile_${tile.route}"),
                        colors = CardDefaults.cardColors(containerColor = SyqrSurfaceVariant),
                        border = BorderStroke(1.dp, SyqrBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(tile.icon, contentDescription = tile.title, tint = tile.color, modifier = Modifier.size(24.dp))
                            Text(tile.title, style = MaterialTheme.typography.titleSmall, color = SyqrWhite)
                            Text(tile.subtitle, style = MaterialTheme.typography.labelSmall, color = SyqrMuted)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private data class DashTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color,
    val route: String
)

@Composable
private fun MetricTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = SyqrSurfaceVariant,
        border = BorderStroke(1.dp, SyqrBorder)
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = SyqrMuted)
        }
    }
}

@Composable
fun LibraryAndFavoritesScreen(
    viewModel: SyqrViewModel,
    favoritesOnly: Boolean,
    onOpenInStudio: () -> Unit
) {
    val savedCodes by viewModel.savedCodes.collectAsStateWithLifecycle()
    val scanHistory by viewModel.scanHistory.collectAsStateWithLifecycle()
    var filterFormat by remember { mutableStateOf("ALL") }

    val displayedCodes = savedCodes
        .filter { !favoritesOnly || it.favorite }
        .filter { filterFormat == "ALL" || it.codeFormat == filterFormat }

    val displayedFavScans = if (favoritesOnly) scanHistory.filter { it.favorite } else emptyList()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = if (favoritesOnly) "Favorites" else "My SYQR & QR Vault",
                style = MaterialTheme.typography.headlineMedium,
                color = SyqrWhite
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filterFormat == "ALL", onClick = { filterFormat = "ALL" }, label = { Text("All") })
                FilterChip(selected = filterFormat == "SYQR_STARMOON", onClick = { filterFormat = "SYQR_STARMOON" }, label = { Text("SYQR") })
                FilterChip(selected = filterFormat == "STANDARD_QR", onClick = { filterFormat = "STANDARD_QR" }, label = { Text("Standard QR") })
            }
        }

        if (displayedCodes.isEmpty() && displayedFavScans.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = SyqrSurfaceVariant), border = BorderStroke(1.dp, SyqrBorder)) {
                    Text(
                        text = if (favoritesOnly) "Tap the heart icon on any saved or scanned code to pin it here." else "No saved codes yet. Create a code in the Generator to save it offline & sync to cloud.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SyqrMuted,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        }

        items(displayedCodes, key = { it.id }) { code ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        viewModel.openSavedCodeInStudio(code)
                        onOpenInStudio()
                    },
                colors = CardDefaults.cardColors(containerColor = SyqrSurface),
                border = BorderStroke(1.dp, SyqrBorder)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(code.title, style = MaterialTheme.typography.titleMedium, color = SyqrWhite)
                        Text(
                            text = "${code.qrType} • ${if (code.codeFormat == "STANDARD_QR") "Standard QR" else "SYQR Starmoon"} • ${if (code.syncedToCloud) "Synced" else "Local"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan
                        )
                        Text(code.payload.take(80), style = MaterialTheme.typography.bodySmall, color = SyqrMuted)
                    }
                    IconButton(onClick = { viewModel.toggleSavedFavorite(code) }) {
                        Icon(
                            imageVector = if (code.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Toggle favorite",
                            tint = if (code.favorite) StarmoonGold else SyqrMuted
                        )
                    }
                    IconButton(onClick = { viewModel.deleteSavedCode(code) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete code", tint = SyqrDanger)
                    }
                }
            }
        }

        if (displayedFavScans.isNotEmpty()) {
            item {
                Text("Favorite Scans", style = MaterialTheme.typography.titleMedium, color = StarmoonGold)
            }
            items(displayedFavScans, key = { it.id }) { scan ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = SyqrSurface),
                    border = BorderStroke(1.dp, SyqrBorder)
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(scan.codeFormat, style = MaterialTheme.typography.titleSmall, color = NeonCyan)
                            Text(scan.rawPayload.take(90), style = MaterialTheme.typography.bodySmall, color = SyqrWhite)
                        }
                        IconButton(onClick = { viewModel.toggleScanFavorite(scan) }) {
                            Icon(Icons.Default.Favorite, contentDescription = "Unfavorite", tint = StarmoonGold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScanHistoryScreen(
    viewModel: SyqrViewModel
) {
    val history by viewModel.scanHistory.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Scan History", style = MaterialTheme.typography.headlineMedium, color = SyqrWhite)
            Text("Stored locally for offline access and synced when online.", style = MaterialTheme.typography.bodySmall, color = SyqrMuted)
        }

        if (history.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = SyqrSurfaceVariant), border = BorderStroke(1.dp, SyqrBorder)) {
                    Text("No scans recorded yet.", style = MaterialTheme.typography.bodyMedium, color = SyqrMuted, modifier = Modifier.padding(20.dp))
                }
            }
        }

        items(history, key = { it.id }) { item ->
            Card(colors = CardDefaults.cardColors(containerColor = SyqrSurface), border = BorderStroke(1.dp, SyqrBorder)) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${item.codeFormat} • ${item.qrType}", style = MaterialTheme.typography.titleSmall, color = NeonCyan)
                        Text(item.rawPayload.take(120), style = MaterialTheme.typography.bodySmall, color = SyqrWhite)
                        Text("Security: ${item.securitySummary}", style = MaterialTheme.typography.labelSmall, color = StarmoonGold)
                    }
                    IconButton(onClick = { viewModel.toggleScanFavorite(item) }) {
                        Icon(
                            imageVector = if (item.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite scan",
                            tint = if (item.favorite) StarmoonGold else SyqrMuted
                        )
                    }
                }
            }
        }
    }
}
