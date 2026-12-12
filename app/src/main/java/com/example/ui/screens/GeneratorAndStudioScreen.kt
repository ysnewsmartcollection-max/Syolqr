package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.export.CodeTechnology
import com.example.core.export.SyqrRendererAndExporter
import com.example.core.qr.QrCategory
import com.example.core.qr.QrCodeType
import com.example.core.syqr.SyqrSpec
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StarmoonGold
import com.example.ui.theme.SyqrBlack
import com.example.ui.theme.SyqrBorder
import com.example.ui.theme.SyqrMuted
import com.example.ui.theme.SyqrSuccess
import com.example.ui.theme.SyqrSurface
import com.example.ui.theme.SyqrSurfaceVariant
import com.example.ui.theme.SyqrWarning
import com.example.ui.theme.SyqrWhite
import com.example.ui.viewmodel.SyqrViewModel

@Composable
fun GeneratorAndStudioScreen(
    viewModel: SyqrViewModel,
    initialType: QrCodeType = QrCodeType.TEXT
) {
    val context = LocalContext.current
    val preview by viewModel.currentPreview.collectAsStateWithLifecycle()
    val studioConfig by viewModel.studioConfig.collectAsStateWithLifecycle()

    var selectedCategory by remember { mutableStateOf<QrCategory?>(null) }
    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var customTitle by remember { mutableStateOf("") }
    var selectedTech by remember { mutableStateOf(studioConfig.technology) }
    var selectedEcc by remember { mutableStateOf(SyqrSpec.EccLevel.MEDIUM) }
    var encryptEnabled by remember { mutableStateOf(false) }
    var encryptPass by remember { mutableStateOf("") }
    var signEnabled by remember { mutableStateOf(false) }
    var signingSecret by remember { mutableStateOf("") }
    var showDesignStudio by remember { mutableStateOf(false) }
    var exportStatus by remember { mutableStateOf<String?>(null) }

    val fieldValues = remember(selectedType) { mutableStateMapOf<String, String>() }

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
            Column {
                Text("Universal Generator", style = MaterialTheme.typography.headlineMedium, color = SyqrWhite)
                Text("25 Code Types • Static QR & Starmoon SYQR", style = MaterialTheme.typography.bodySmall, color = SyqrMuted)
            }
            OutlinedButton(
                onClick = { showDesignStudio = !showDesignStudio },
                modifier = Modifier.testTag("toggle_design_studio_button")
            ) {
                Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (showDesignStudio) "Builder" else "Studio")
            }
        }

        if (!showDesignStudio) {
            // Technology Switcher: Standard QR vs SYQR Starmoon
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TechnologyOptionChip(
                    selected = selectedTech == CodeTechnology.SYQR_STARMOON,
                    label = "SYQR Starmoon",
                    sub = "Experimental RS-ECC",
                    accent = NeonCyan,
                    modifier = Modifier.weight(1f).testTag("tech_syqr_chip"),
                    onClick = { selectedTech = CodeTechnology.SYQR_STARMOON }
                )
                TechnologyOptionChip(
                    selected = selectedTech == CodeTechnology.STANDARD_QR,
                    label = "Standard QR",
                    sub = "ISO/ZXing Compatible",
                    accent = ElectricViolet,
                    modifier = Modifier.weight(1f).testTag("tech_standard_qr_chip"),
                    onClick = { selectedTech = CodeTechnology.STANDARD_QR }
                )
            }

            // Category Filter Chips
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All (25)") }
                )
                QrCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.label) }
                    )
                }
            }

            // 25 Code Type Selector Chips
            val visibleTypes = QrCodeType.entries.filter { selectedCategory == null || it.category == selectedCategory }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                visibleTypes.forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(type.title) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonCyan.copy(alpha = 0.2f),
                            selectedLabelColor = NeonCyan
                        ),
                        modifier = Modifier.testTag("qr_type_${type.name.lowercase()}")
                    )
                }
            }

            // Dynamic Form Card for Selected Type
            Card(
                colors = CardDefaults.cardColors(containerColor = SyqrSurface),
                border = BorderStroke(1.dp, SyqrBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(selectedType.title, style = MaterialTheme.typography.titleMedium, color = NeonCyan)

                    OutlinedTextField(
                        value = customTitle,
                        onValueChange = { customTitle = it },
                        label = { Text("Label / Title (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    selectedType.fields.forEach { spec ->
                        OutlinedTextField(
                            value = fieldValues[spec.key].orEmpty(),
                            onValueChange = { fieldValues[spec.key] = it },
                            label = { Text(if (spec.required) "${spec.label} *" else spec.label) },
                            placeholder = { Text(spec.hint) },
                            singleLine = !spec.multiline,
                            minLines = if (spec.multiline) 3 else 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_${spec.key}")
                        )
                    }

                    // ECC Level
                    Text("Error Correction Level", style = MaterialTheme.typography.labelLarge, color = SyqrWhite)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SyqrSpec.EccLevel.entries.forEach { ecc ->
                            FilterChip(
                                selected = selectedEcc == ecc,
                                onClick = { selectedEcc = ecc },
                                label = { Text(ecc.label) }
                            )
                        }
                    }

                    // Optional Smart Security Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = StarmoonGold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("AES-256-GCM Encrypt Payload", style = MaterialTheme.typography.bodyMedium, color = SyqrWhite)
                        }
                        Switch(checked = encryptEnabled, onCheckedChange = { encryptEnabled = it })
                    }
                    if (encryptEnabled) {
                        OutlinedTextField(
                            value = encryptPass,
                            onValueChange = { encryptPass = it },
                            label = { Text("Encryption Passphrase (min 4 chars)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Verified, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("HMAC-SHA256 Digital Signature", style = MaterialTheme.typography.bodyMedium, color = SyqrWhite)
                        }
                        Switch(checked = signEnabled, onCheckedChange = { signEnabled = it })
                    }
                    if (signEnabled) {
                        OutlinedTextField(
                            value = signingSecret,
                            onValueChange = { signingSecret = it },
                            label = { Text("Issuer Signing Secret (min 4 chars)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Button(
                        onClick = {
                            viewModel.generateUniversalCode(
                                title = customTitle,
                                qrType = selectedType,
                                fieldValues = fieldValues.toMap(),
                                technology = selectedTech,
                                eccLevel = selectedEcc,
                                encryptPassphrase = if (encryptEnabled) encryptPass else "",
                                signWithIssuer = signEnabled,
                                signingSecret = signingSecret,
                                saveToLibrary = true
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("generate_code_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = SyqrBlack)
                    ) {
                        Icon(Icons.Default.QrCode2, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Generate ${if (selectedTech == CodeTechnology.SYQR_STARMOON) "SYQR Code" else "Standard QR"}", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            // QR DESIGN STUDIO PANEL
            DesignStudioControls(
                studioConfig = studioConfig,
                eccHigh = (preview?.eccLevel ?: selectedEcc) in listOf(SyqrSpec.EccLevel.QUARTILE, SyqrSpec.EccLevel.HIGH),
                onConfigChange = { viewModel.updateStudioConfig(it) }
            )
        }

        // Live Preview & PNG / SVG / PDF Export Card
        preview?.let { code ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("generated_preview_card"),
                colors = CardDefaults.cardColors(containerColor = SyqrSurface),
                border = BorderStroke(1.5.dp, NeonCyan.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "${code.title} • ${if (code.technology == CodeTechnology.SYQR_STARMOON) "SYQR ${code.syqrMatrix?.version?.name.orEmpty()}" else "Standard QR"}",
                        style = MaterialTheme.typography.titleMedium,
                        color = NeonCyan
                    )

                    Image(
                        bitmap = code.bitmap.asImageBitmap(),
                        contentDescription = "Generated ${code.title} code preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(240.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, SyqrBorder, RoundedCornerShape(16.dp))
                    )

                    Text(
                        text = code.rawPayload.take(140),
                        style = MaterialTheme.typography.labelSmall,
                        color = SyqrMuted
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val file = SyqrRendererAndExporter.exportPngFile(context, code.bitmap, code.title)
                                SyqrRendererAndExporter.shareFile(context, file, "image/png", "Share PNG")
                                exportStatus = "Exported PNG (${file.length() / 1024} KB)"
                            },
                            modifier = Modifier.weight(1f).testTag("export_png_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PNG")
                        }
                        OutlinedButton(
                            onClick = {
                                val svg = SyqrRendererAndExporter.generateSvgString(
                                    code.svgModules,
                                    studioConfig,
                                    isSyqr = code.technology == CodeTechnology.SYQR_STARMOON
                                )
                                val file = SyqrRendererAndExporter.exportSvgFile(context, svg, code.title)
                                SyqrRendererAndExporter.shareFile(context, file, "image/svg+xml", "Share SVG")
                                exportStatus = "Exported SVG (${file.length() / 1024} KB)"
                            },
                            modifier = Modifier.weight(1f).testTag("export_svg_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("SVG")
                        }
                        Button(
                            onClick = {
                                val file = SyqrRendererAndExporter.exportPdfFile(
                                    context = context,
                                    bitmap = code.bitmap,
                                    title = code.title,
                                    subtitle = "${code.qrType.title} • ${code.eccLevel.label}",
                                    payloadPreview = code.rawPayload,
                                    baseName = code.title
                                )
                                SyqrRendererAndExporter.shareFile(context, file, "application/pdf", "Share PDF")
                                exportStatus = "Exported PDF (${file.length() / 1024} KB)"
                            },
                            modifier = Modifier.weight(1f).testTag("export_pdf_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = SyqrWhite)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF")
                        }
                    }

                    if (exportStatus != null) {
                        Text(exportStatus ?: "", style = MaterialTheme.typography.labelSmall, color = SyqrSuccess)
                    }
                }
            }
        }
    }
}

@Composable
private fun TechnologyOptionChip(
    selected: Boolean,
    label: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else SyqrSurfaceVariant,
        border = BorderStroke(1.5.dp, if (selected) accent else SyqrBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = if (selected) accent else SyqrWhite)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = SyqrMuted)
        }
    }
}

@Composable
private fun DesignStudioControls(
    studioConfig: com.example.core.export.StudioRenderConfig,
    eccHigh: Boolean,
    onConfigChange: (com.example.core.export.StudioRenderConfig) -> Unit
) {
    val compat = SyqrRendererAndExporter.evaluateCompatibility(
        fgColor = studioConfig.fgColor,
        bgColor = studioConfig.bgColor,
        embedCenterBadgeOnQr = studioConfig.embedCenterBadgeOnQr,
        qrEccHigh = eccHigh
    )
    val palettes = listOf(
        Triple("Cyber Cyan", 0xFF00F0FF.toInt(), 0xFF04060F.toInt()),
        Triple("Electric Violet", 0xFFA78BFA.toInt(), 0xFF0A0618.toInt()),
        Triple("Classic Print", 0xFF0A0F1F.toInt(), 0xFFFFFFFF.toInt()),
        Triple("Solar Gold", 0xFFF5C542.toInt(), 0xFF050814.toInt())
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = SyqrSurface),
        border = BorderStroke(1.dp, SyqrBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("QR Design Studio", style = MaterialTheme.typography.titleMedium, color = StarmoonGold)

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = (if (compat.isScannable) SyqrSuccess else SyqrWarning).copy(alpha = 0.15f)
            ) {
                Text(
                    text = "Compatibility: ${compat.statusLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (compat.isScannable) SyqrSuccess else SyqrWarning,
                    modifier = Modifier.padding(10.dp)
                )
            }

            Text("Color Palette", style = MaterialTheme.typography.labelLarge, color = SyqrWhite)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                palettes.forEach { (name, fg, bg) ->
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onConfigChange(studioConfig.copy(fgColor = fg, bgColor = bg)) },
                        shape = RoundedCornerShape(12.dp),
                        color = SyqrSurfaceVariant,
                        border = BorderStroke(1.dp, if (studioConfig.fgColor == fg && studioConfig.bgColor == bg) NeonCyan else SyqrBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(Color(fg)))
                            Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(Color(bg)).border(1.dp, SyqrBorder, CircleShape))
                            Text(name, style = MaterialTheme.typography.labelMedium, color = SyqrWhite)
                        }
                    }
                }
            }

            Text("Quiet-Zone Margin: ${studioConfig.marginModules} modules", style = MaterialTheme.typography.labelMedium, color = SyqrWhite)
            Slider(
                value = studioConfig.marginModules.toFloat(),
                onValueChange = { onConfigChange(studioConfig.copy(marginModules = it.toInt())) },
                valueRange = 2f..8f,
                steps = 5
            )

            Text("Export Resolution: ${studioConfig.resolutionPx}px", style = MaterialTheme.typography.labelMedium, color = SyqrWhite)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(512, 1024, 2048).forEach { res ->
                    FilterChip(
                        selected = studioConfig.resolutionPx == res,
                        onClick = { onConfigChange(studioConfig.copy(resolutionPx = res)) },
                        label = { Text("${res}px") }
                    )
                }
            }

            if (studioConfig.technology == CodeTechnology.STANDARD_QR) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Safe Center Starmoon Emblem", style = MaterialTheme.typography.bodyMedium, color = SyqrWhite)
                    Switch(
                        checked = studioConfig.embedCenterBadgeOnQr,
                        onCheckedChange = { onConfigChange(studioConfig.copy(embedCenterBadgeOnQr = it)) }
                    )
                }
            }
        }
    }
}
