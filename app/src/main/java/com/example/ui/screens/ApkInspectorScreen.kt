package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ApkSignerEngine
import com.example.core.ApkToolsEngine
import com.example.core.FileOperations
import com.example.model.ApkInspectionReport
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TermSuccess
import com.example.ui.theme.TermWarning
import com.example.ui.theme.apexFlowingBorder
import com.example.ui.theme.rememberFlowingGradientBrush
import com.example.ui.viewmodel.ApexViewModel
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ApkInspectorScreen(
    apkPath: String,
    viewModel: ApexViewModel,
    onClose: () -> Unit,
    onOpenCode: (String) -> Unit,
    onOpenHex: (String) -> Unit
) {
    BackHandler { onClose() }

    var report by remember { mutableStateOf<ApkInspectionReport?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var activeTab by remember { mutableIntStateOf(0) }
    var fileFilter by remember { mutableStateOf("") }
    var showInjectEntryDialog by remember { mutableStateOf(false) }
    var currentApkPath by remember(apkPath) { mutableStateOf(apkPath) }

    val scope = rememberCoroutineScope()
    val gradientBrush = rememberFlowingGradientBrush()
    val tabs = listOf("Overview", "Manifest XML", "DEX Inspector", "APK Files")

    fun reload(path: String) {
        scope.launch {
            isLoading = true
            errorMsg = null
            ApkToolsEngine.inspectApk(path)
                .onSuccess { report = it }
                .onFailure { errorMsg = it.message ?: "Failed to inspect APK" }
            isLoading = false
        }
    }

    LaunchedEffect(currentApkPath) {
        reload(currentApkPath)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("apk_editor_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Icon(Icons.Filled.Android, contentDescription = null, tint = TermSuccess)
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = File(currentApkPath).name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = report?.packageName ?: "APK Editor & Inspector",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    IconButton(
                        onClick = { showInjectEntryDialog = true },
                        modifier = Modifier.testTag("apk_inject_entry_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add or Replace APK Entry")
                    }

                    IconButton(
                        onClick = {
                            scope.launch {
                                val src = File(currentApkPath)
                                val out = File(src.parentFile, "${src.nameWithoutExtension}_signed.apk")
                                ApkSignerEngine.signApk(src.absolutePath, out.absolutePath, "ApexMods")
                                    .onSuccess {
                                        viewModel.emitMessage("Re-signed APK -> ${out.name}")
                                        currentApkPath = out.absolutePath
                                        viewModel.refreshDirectory()
                                    }
                                    .onFailure { viewModel.emitMessage("Sign failed: ${it.message}") }
                            }
                        },
                        modifier = Modifier.testTag("apk_resign_btn")
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = "Sign APK", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(gradientBrush))

                ScrollableTabRow(selectedTabIndex = activeTab, edgePadding = 8.dp) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = activeTab == idx,
                            onClick = { activeTab = idx },
                            text = { Text(title) }
                        )
                    }
                }
            }
        }

        if (isLoading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (errorMsg != null) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error)
            }
        } else {
            val rep = report!!
            when (activeTab) {
                0 -> {
                    // Overview Tab
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .apexFlowingBorder(1.25.dp, RoundedCornerShape(14.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Package Metadata", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                InfoLine("Package ID", rep.packageName)
                                InfoLine("Version", "${rep.versionName} (code ${rep.versionCode})")
                                InfoLine("SDK Range", "minSdk ${rep.minSdk}  ->  targetSdk ${rep.targetSdk}")
                                InfoLine("APK Size", FileOperations.formatSize(rep.fileSize))
                                InfoLine("Total Entries", "${rep.entries.size} files (${rep.dexSummaries.size} DEX)")
                                InfoLine("Native ABIs", rep.nativeAbis.ifEmpty { listOf("None / Architecture independent") }.joinToString())
                                InfoLine(
                                    "Signature",
                                    if (rep.isSigned) "SIGNED (${rep.signatureFiles.joinToString()})" else "UNSIGNED",
                                    valueColor = if (rep.isSigned) TermSuccess else TermWarning
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        val src = File(currentApkPath)
                                        val out = File(src.parentFile, "${src.nameWithoutExtension}_signed.apk")
                                        ApkSignerEngine.signApk(src.absolutePath, out.absolutePath, "ApexMods")
                                            .onSuccess {
                                                viewModel.emitMessage("Signed APK -> ${out.name}")
                                                currentApkPath = out.absolutePath
                                            }
                                            .onFailure { viewModel.emitMessage("Sign error: ${it.message}") }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Sign & ZipAlign")
                            }
                            OutlinedButton(
                                onClick = { onOpenHex(currentApkPath) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Open APK in Hex")
                            }
                        }

                        if (rep.permissions.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Declared Permissions (${rep.permissions.size})", style = MaterialTheme.typography.titleSmall)
                                    rep.permissions.forEach { perm ->
                                        Text(
                                            text = "• $perm",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    // Decoded Binary AndroidManifest.xml
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(Color(0xFF070A10))
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        Text(
                            text = rep.manifestXml,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = Color(0xFFE2E8F0)
                            ),
                            modifier = Modifier.testTag("apk_decoded_manifest")
                        )
                    }
                }
                2 -> {
                    // DEX Inspector
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        items(rep.dexSummaries) { dex ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "${dex.entryName}  (${dex.magic})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    InfoLine("DEX Size", FileOperations.formatSize(dex.fileSize.toLong()))
                                    InfoLine("Strings / Types", "${dex.stringCount} strings  •  ${dex.typeCount} types")
                                    InfoLine("Classes / Methods", "${dex.classCount} classes  •  ${dex.methodCount} methods")
                                    if (dex.sampleStrings.isNotEmpty()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text("String Pool Sample:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                                        dex.sampleStrings.take(18).forEach { s ->
                                            Text(
                                                text = s,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                3 -> {
                    // APK Archive Files Browser + Modify/Delete
                    val filtered = rep.entries.filter {
                        fileFilter.isBlank() || it.name.contains(fileFilter, ignoreCase = true)
                    }
                    Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        OutlinedTextField(
                            value = fileFilter,
                            onValueChange = { fileFilter = it },
                            placeholder = { Text("Filter entries (e.g. lib/, assets/, .dex, .xml)...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filtered.take(250), key = { it.name }) { entry ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.name,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = FileOperations.formatSize(entry.uncompressedSize),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (!entry.isDirectory) {
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        val tmpDir = File(viewModel.workspaceDir, ".apk_inspect_cache")
                                                        ApkToolsEngine.extractEntryToTemp(currentApkPath, entry.name, tmpDir)
                                                            .onSuccess { onOpenCode(it.absolutePath) }
                                                            .onFailure { viewModel.emitMessage("Extract error: ${it.message}") }
                                                    }
                                                },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Filled.Code, contentDescription = "View Text", modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        val tmpDir = File(viewModel.workspaceDir, ".apk_inspect_cache")
                                                        ApkToolsEngine.extractEntryToTemp(currentApkPath, entry.name, tmpDir)
                                                            .onSuccess { onOpenHex(it.absolutePath) }
                                                            .onFailure { viewModel.emitMessage("Extract error: ${it.message}") }
                                                    }
                                                },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Filled.Memory, contentDescription = "View Hex", modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        val src = File(currentApkPath)
                                                        val out = File(src.parentFile, "${src.nameWithoutExtension}_mod.apk")
                                                        ApkToolsEngine.replaceOrDeleteApkEntryAndSign(
                                                            apkPath = currentApkPath,
                                                            entryName = entry.name,
                                                            replacementBytes = null,
                                                            outputApkPath = out.absolutePath
                                                        ).onSuccess {
                                                            viewModel.emitMessage("Removed '${entry.name}' & re-signed -> ${out.name}")
                                                            currentApkPath = out.absolutePath
                                                        }.onFailure {
                                                            viewModel.emitMessage("Modify failed: ${it.message}")
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Remove Entry & Rebuild", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInjectEntryDialog) {
        var entryPath by remember { mutableStateOf("assets/apexmods_patch.txt") }
        var entryContent by remember { mutableStateOf("Patched with ApexFiles APK Editor by ApexMods\n") }

        AlertDialog(
            onDismissRequest = { showInjectEntryDialog = false },
            title = { Text("Add / Replace Entry & Re-Sign APK") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = entryPath,
                        onValueChange = { entryPath = it },
                        label = { Text("Entry path inside APK") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = entryContent,
                        onValueChange = { entryContent = it },
                        label = { Text("Content") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (entryPath.isNotBlank()) {
                        scope.launch {
                            val src = File(currentApkPath)
                            val out = File(src.parentFile, "${src.nameWithoutExtension}_edited.apk")
                            ApkToolsEngine.replaceOrDeleteApkEntryAndSign(
                                apkPath = currentApkPath,
                                entryName = entryPath.trim(),
                                replacementBytes = entryContent.toByteArray(Charsets.UTF_8),
                                outputApkPath = out.absolutePath
                            ).onSuccess {
                                viewModel.emitMessage("Saved & signed -> ${out.name}")
                                currentApkPath = out.absolutePath
                                viewModel.refreshDirectory()
                            }.onFailure {
                                viewModel.emitMessage("APK edit failed: ${it.message}")
                            }
                        }
                    }
                    showInjectEntryDialog = false
                }) { Text("Save & Sign") }
            },
            dismissButton = {
                TextButton(onClick = { showInjectEntryDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun InfoLine(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
