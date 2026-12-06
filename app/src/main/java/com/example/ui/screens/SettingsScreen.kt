package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AppThemePreset
import com.example.model.RootStatus
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.CustomAccentSwatches
import com.example.ui.theme.LightRedPrimary
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.TermError
import com.example.ui.theme.TermSuccess
import com.example.ui.theme.TermWarning
import com.example.ui.theme.apexFlowingBorder
import com.example.ui.theme.rememberFlowingGradientBrush
import com.example.ui.viewmodel.ApexViewModel

@Composable
fun SettingsScreen(
    viewModel: ApexViewModel,
    onRequestAllFilesAccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.styleSettings.collectAsState()
    val rootStatus by viewModel.rootStatus.collectAsState()
    val hasAllFiles by viewModel.hasAllFilesAccess.collectAsState()
    val gradientBrush = rememberFlowingGradientBrush()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        // Header
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Settings & Style Studio", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Themes, Flowing Gradients, Root Superuser & Workspace",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(2.5.dp).background(gradientBrush))
            }
        }

        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Style & Color Theme Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .apexFlowingBorder(1.25.dp, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.ColorLens, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Theme & Visual Style", style = MaterialTheme.typography.titleMedium)
                    }

                    AppThemePreset.entries.forEach { preset ->
                        val isSelected = settings.themePreset == preset
                        val shape = RoundedCornerShape(12.dp)
                        Surface(
                            shape = shape,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .then(if (isSelected) Modifier.apexFlowingBorder(1.5.dp, shape) else Modifier)
                                .clickable { viewModel.setThemePreset(preset) }
                                .testTag("theme_preset_${preset.name}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                ThemePreviewDots(preset, settings.customPrimaryHex, settings.customSecondaryHex)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(preset.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (isSelected) {
                                    Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }

                    // Custom Color Studio controls
                    if (settings.themePreset == AppThemePreset.CUSTOM) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(12.dp)
                        ) {
                            Text("Custom Primary Accent", style = MaterialTheme.typography.labelLarge)
                            ColorSwatchRow(
                                selectedHex = settings.customPrimaryHex,
                                onPick = { picked ->
                                    viewModel.setCustomColors(picked, settings.customSecondaryHex, settings.customDarkBase)
                                }
                            )
                            Text("Custom Secondary Accent", style = MaterialTheme.typography.labelLarge)
                            ColorSwatchRow(
                                selectedHex = settings.customSecondaryHex,
                                onPick = { picked ->
                                    viewModel.setCustomColors(settings.customPrimaryHex, picked, settings.customDarkBase)
                                }
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Dark Background Base", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = settings.customDarkBase,
                                    onCheckedChange = { dark ->
                                        viewModel.setCustomColors(settings.customPrimaryHex, settings.customSecondaryHex, dark)
                                    }
                                )
                            }
                        }
                    }

                    // Animated Flowing Gradient Switch
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Flowing Animated Gradient", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Smoothly shifts multi-color neon & accent gradients across borders and headers",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.flowingGradientEnabled,
                            onCheckedChange = { viewModel.setFlowingGradient(it) },
                            modifier = Modifier.testTag("toggle_flowing_gradient")
                        )
                    }

                    // Live Flowing Gradient Preview Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(gradientBrush)
                    )
                }
            }

            // 2. Root / Superuser Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(8.dp))
                            Text("Root & Superuser (su)", style = MaterialTheme.typography.titleMedium)
                        }
                        IconButton(onClick = { viewModel.refreshRootDetection() }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Re-check Root")
                        }
                    }

                    val (statusLabel, statusColor) = when (rootStatus) {
                        RootStatus.CHECKING -> "Checking su binary..." to MaterialTheme.colorScheme.onSurfaceVariant
                        RootStatus.NOT_DETECTED -> "Not Detected (Standard non-root device)" to TermWarning
                        RootStatus.AVAILABLE_NOT_GRANTED -> "Root Binary Detected — Tap to Grant Superuser" to MaterialTheme.colorScheme.primary
                        RootStatus.GRANTED -> "Superuser Access GRANTED (uid=0)" to TermSuccess
                    }

                    Text(
                        text = "Status: $statusLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "When root is available on your device, enabling Superuser allows browsing /data, /system, running root shell commands (#), and modifying file permissions (chmod).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Enable Root Mode", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.rootEnabled && rootStatus == RootStatus.GRANTED,
                            onCheckedChange = { viewModel.toggleRootMode(it) },
                            modifier = Modifier.testTag("toggle_root_mode")
                        )
                    }

                    Button(
                        onClick = { viewModel.requestSuperuserAccess() },
                        modifier = Modifier.fillMaxWidth().testTag("request_root_button")
                    ) {
                        Text("Request / Verify Superuser Permission")
                    }
                }
            }

            // 3. Storage Access Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.FolderSpecial, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("All Files Storage Access", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = if (hasAllFiles) "Granted — Full access to device storage enabled."
                        else "Not granted yet — Tap below to allow All Files Access in Android Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasAllFiles) TermSuccess else TermWarning
                    )
                    OutlinedButton(
                        onClick = onRequestAllFilesAccess,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (hasAllFiles) "Manage Storage Permission" else "Grant All Files Access")
                    }
                }
            }

            // 4. Explorer & Editor Preferences
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Explorer & Editor Preferences", style = MaterialTheme.typography.titleMedium)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Show Hidden Files (.dotfiles)", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.showHiddenFiles,
                            onCheckedChange = { viewModel.setShowHidden(it) },
                            modifier = Modifier.testTag("toggle_hidden_files")
                        )
                    }

                    Column {
                        Text("Terminal Font Size: ${settings.terminalFontSizeSp} sp", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = settings.terminalFontSizeSp.toFloat(),
                            onValueChange = { viewModel.setTerminalFontSize(it.toInt()) },
                            valueRange = 10f..20f,
                            steps = 9
                        )
                    }

                    Column {
                        Text("Code Editor Font Size: ${settings.editorFontSizeSp} sp", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = settings.editorFontSizeSp.toFloat(),
                            onValueChange = { viewModel.setEditorFontSize(it.toInt()) },
                            valueRange = 10f..20f,
                            steps = 9
                        )
                    }
                }
            }

            // 5. Author & Credits Card (ApexMods)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .apexFlowingBorder(1.5.dp, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("About ApexFiles", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Author: ApexMods",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("author_apexmods_label")
                    )
                    Text(
                        text = "Version 1.0 • English Edition\nAll-in-one File Manager, Folder Tree, Built-in Python 3 Engine, Interactive Shell & Root Terminal, Android NDK & APK Builder, Hex Editor, APK Editor, Cryptographic RSA Signer, and APKS/XAPK Merger.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewDots(preset: AppThemePreset, customPrimary: Long, customSecondary: Long) {
    val (bg, c1, c2) = when (preset) {
        AppThemePreset.NEON -> Triple(Color(0xFF06080E), NeonCyan, NeonMagenta)
        AppThemePreset.RED_BLACK -> Triple(Color(0xFF050507), CrimsonRed, Color(0xFFFF5E3A))
        AppThemePreset.WHITE_RED -> Triple(Color(0xFFFFFFFF), LightRedPrimary, Color(0xFF141115))
        AppThemePreset.CUSTOM -> Triple(Color(0xFF10131C), Color(customPrimary), Color(customSecondary))
    }
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, c1, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(c1))
            Box(Modifier.size(10.dp).clip(CircleShape).background(c2))
        }
    }
}

@Composable
private fun ColorSwatchRow(
    selectedHex: Long,
    onPick: (Long) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        CustomAccentSwatches.forEach { swatch ->
            val selected = swatch.colorLong == selectedHex
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(swatch.color)
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) Color.White else Color.Black.copy(alpha = 0.25f),
                        shape = CircleShape
                    )
                    .clickable { onPick(swatch.colorLong) },
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = swatch.name,
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
