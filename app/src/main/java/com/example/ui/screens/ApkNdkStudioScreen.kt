package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.collectAsState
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
import com.example.core.BundleSplitInfo
import com.example.core.FileOperations
import com.example.model.MainTab
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TermError
import com.example.ui.theme.TermInfo
import com.example.ui.theme.TermSuccess
import com.example.ui.theme.apexFlowingBorder
import com.example.ui.theme.rememberFlowingGradientBrush
import com.example.ui.viewmodel.ApexViewModel
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ApkNdkStudioScreen(
    viewModel: ApexViewModel,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("NDK & APK Builder", "APK Signer", "APKS / XAPK", "Installed APKs")
    val gradientBrush = rememberFlowingGradientBrush()

    Column(modifier = modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Filled.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("APK & NDK Studio", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Native Builder, Signer, Editor & Split Merger • ApexMods",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(gradientBrush))
                ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
                    tabs.forEachIndexed { idx, label ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(label) },
                            modifier = Modifier.testTag("studio_tab_$idx")
                        )
                    }
                }
            }
        }

        when (selectedTab) {
            0 -> NdkApkBuilderPanel(viewModel = viewModel, modifier = Modifier.weight(1f))
            1 -> ApkSignerPanel(viewModel = viewModel, modifier = Modifier.weight(1f))
            2 -> ApksConverterPanel(viewModel = viewModel, modifier = Modifier.weight(1f))
            3 -> InstalledAppsPanel(viewModel = viewModel, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun NdkApkBuilderPanel(
    viewModel: ApexViewModel,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val projectsDir = remember { File(viewModel.workspaceDir, "Projects").apply { mkdirs() } }
    val buildsDir = remember { File(viewModel.workspaceDir, "Builds").apply { mkdirs() } }
    val ndkEnv = remember { ApkToolsEngine.inspectNdkEnvironment() }

    var projects by remember { mutableStateOf<List<File>>(emptyList()) }
    var selectedProject by remember { mutableStateOf<File?>(null) }
    var selectedAbi by remember { mutableStateOf(Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a") }
    var isBuilding by remember { mutableStateOf(false) }
    var buildLogs by remember { mutableStateOf<List<String>>(emptyList()) }
    var lastBuiltApkPath by remember { mutableStateOf<String?>(null) }
    var showNewProjectDialog by remember { mutableStateOf(false) }

    fun scanProjects() {
        val list = projectsDir.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }.orEmpty()
        projects = list
        if (selectedProject == null || selectedProject !in list) {
            selectedProject = list.firstOrNull()
        }
    }

    LaunchedEffect(Unit) { scanProjects() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // NDK Toolchain Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .apexFlowingBorder(1.25.dp, RoundedCornerShape(14.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Built-in Android NDK Environment", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "Device ABIs: ${ndkEnv.deviceAbis.joinToString()}  •  API ${ndkEnv.apiLevel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Native Clang: ${ndkEnv.nativeClangPath ?: "Built-in Apex ELF/JNI Packager Ready"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TermSuccess
                )
                Text(
                    text = "NDK Pipeline: C/C++ JNI Parser -> Binary AXML -> DEX -> ZipAlign -> RSA Signer",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Projects Section
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("NDK / APK Projects", style = MaterialTheme.typography.titleMedium)
            Button(
                onClick = { showNewProjectDialog = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("ndk_new_project_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("New Project")
            }
        }

        projects.forEach { proj ->
            val isSelected = selectedProject?.absolutePath == proj.absolutePath
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selectedProject = proj }
                    .then(if (isSelected) Modifier.apexFlowingBorder(1.25.dp, RoundedCornerShape(12.dp)) else Modifier)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(Icons.Filled.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(proj.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(proj.absolutePath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = {
                        viewModel.navigateTo(proj.absolutePath)
                        viewModel.selectTab(MainTab.FILES)
                    }) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = "Open Project in Explorer")
                    }
                }
            }
        }

        // ABI Selector
        Text("Target Native ABI", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("arm64-v8a", "armeabi-v7a", "x86_64").forEach { abi ->
                FilterChip(
                    selected = selectedAbi == abi,
                    onClick = { selectedAbi = abi },
                    label = { Text(abi) }
                )
            }
        }

        // Build Button
        Button(
            onClick = {
                val proj = selectedProject ?: return@Button
                scope.launch {
                    isBuilding = true
                    buildLogs = listOf("Starting NDK & APK build pipeline for ${proj.name}...")
                    ApkToolsEngine.buildNdkAndApk(
                        projectDirPath = proj.absolutePath,
                        outputDirPath = buildsDir.absolutePath,
                        targetAbi = selectedAbi,
                        signerName = "ApexMods"
                    ).onSuccess { res ->
                        buildLogs = res.buildLog
                        lastBuiltApkPath = res.outputApkPath
                        viewModel.emitMessage("Built signed APK: ${File(res.outputApkPath).name}")
                        viewModel.refreshDirectory()
                    }.onFailure { err ->
                        buildLogs = listOf("BUILD FAILED: ${err.message}")
                        viewModel.emitMessage("Build failed: ${err.message}")
                    }
                    isBuilding = false
                }
            },
            enabled = !isBuilding && selectedProject != null,
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ndk_build_apk_button")
        ) {
            if (isBuilding) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(10.dp))
                Text("Building & Signing APK...")
            } else {
                Icon(Icons.Filled.Build, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Build NDK & Package Signed APK")
            }
        }

        if (buildLogs.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF070A10),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("BUILD OUTPUT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    buildLogs.forEach { line ->
                        val c = when {
                            line.startsWith("BUILD SUCCESSFUL") -> TermSuccess
                            line.startsWith("BUILD FAILED") -> TermError
                            else -> Color(0xFFE2E8F0)
                        }
                        Text(
                            text = line,
                            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = c)
                        )
                    }
                    lastBuiltApkPath?.let { apkPath ->
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { viewModel.openApkInspector(apkPath) }) {
                                Text("Open in APK Editor")
                            }
                            OutlinedButton(onClick = { viewModel.openHexEditor(apkPath) }) {
                                Text("Hex View")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewProjectDialog) {
        var projName by remember { mutableStateOf("MyApexApp") }
        var pkgName by remember { mutableStateOf("com.apexmods.myapexapp") }
        var libName by remember { mutableStateOf("apexcore") }

        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            title = { Text("Create Android NDK & APK Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = projName, onValueChange = { projName = it }, label = { Text("Project Name") }, singleLine = true)
                    OutlinedTextField(value = pkgName, onValueChange = { pkgName = it }, label = { Text("Package Name") }, singleLine = true)
                    OutlinedTextField(value = libName, onValueChange = { libName = it }, label = { Text("Native C++ Module") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        ApkToolsEngine.createNdkProject(projectsDir, projName, pkgName, libName)
                            .onSuccess {
                                scanProjects()
                                selectedProject = it
                                viewModel.emitMessage("Created NDK project: ${it.name}")
                            }
                            .onFailure { viewModel.emitMessage(it.message ?: "Failed") }
                    }
                    showNewProjectDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewProjectDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ApkSignerPanel(
    viewModel: ApexViewModel,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val buildsDir = remember { File(viewModel.workspaceDir, "Builds").apply { mkdirs() } }
    var apkPath by remember { mutableStateOf("") }
    var signerCn by remember { mutableStateOf("ApexMods") }
    var keyAlias by remember { mutableStateOf("APEXMODS") }
    var statusText by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    val availableApks = remember(statusText) {
        buildsDir.listFiles()?.filter { it.extension.equals("apk", true) }?.sortedByDescending { it.lastModified() }.orEmpty()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().apexFlowingBorder(1.25.dp, RoundedCornerShape(14.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Cryptographic APK Signer & ZipAlign", style = MaterialTheme.typography.titleMedium)
                }

                OutlinedTextField(
                    value = apkPath,
                    onValueChange = { apkPath = it },
                    label = { Text("Input APK Path") },
                    placeholder = { Text("/path/to/app.apk") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("signer_apk_path_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = signerCn,
                        onValueChange = { signerCn = it },
                        label = { Text("Signer Name (CN)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = keyAlias,
                        onValueChange = { keyAlias = it },
                        label = { Text("Key Alias") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            if (apkPath.isBlank()) return@Button
                            scope.launch {
                                isBusy = true
                                val src = File(apkPath.trim())
                                val out = File(src.parentFile ?: buildsDir, "${src.nameWithoutExtension}_signed.apk")
                                ApkSignerEngine.signApk(src.absolutePath, out.absolutePath, signerCn, keyAlias)
                                    .onSuccess { res ->
                                        statusText = "SIGNED & ZIPALIGNED SUCCESSFULLY\nOutput: ${res.outputPath}\nEntries signed: ${res.signedEntryCount}\nSigner: ${res.signerName}\nCert SHA-256:\n${res.certSha256}"
                                        viewModel.emitMessage("Signed APK -> ${out.name}")
                                    }
                                    .onFailure { statusText = "SIGN ERROR: ${it.message}" }
                                isBusy = false
                            }
                        },
                        enabled = !isBusy && apkPath.isNotBlank(),
                        modifier = Modifier.weight(1f).testTag("sign_apk_execute_button")
                    ) {
                        Text(if (isBusy) "Signing..." else "Sign & ZipAlign")
                    }

                    OutlinedButton(
                        onClick = {
                            if (apkPath.isBlank()) return@OutlinedButton
                            scope.launch {
                                statusText = ApkSignerEngine.verifySignature(apkPath.trim())
                            }
                        },
                        enabled = !isBusy && apkPath.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Verify Signature")
                    }
                }
            }
        }

        statusText?.let { msg ->
            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF070A10), modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = msg,
                    style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = TermSuccess),
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (availableApks.isNotEmpty()) {
            Text("Quick Select from ApexWorkspace/Builds", style = MaterialTheme.typography.titleSmall)
            availableApks.forEach { f ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth().clickable { apkPath = f.absolutePath }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Icon(Icons.Filled.Android, contentDescription = null, tint = TermSuccess)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(f.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(FileOperations.formatSize(f.length()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { viewModel.openApkInspector(f.absolutePath) }) {
                            Text("Edit")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApksConverterPanel(
    viewModel: ApexViewModel,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val buildsDir = remember { File(viewModel.workspaceDir, "Builds").apply { mkdirs() } }
    var bundlePath by remember { mutableStateOf("") }
    var splitInfo by remember { mutableStateOf<BundleSplitInfo?>(null) }
    var selectedSplits by remember { mutableStateOf<Set<String>>(emptySet()) }
    var convertLogs by remember { mutableStateOf<List<String>>(emptyList()) }
    var convertedApkPath by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().apexFlowingBorder(1.25.dp, RoundedCornerShape(14.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.MergeType, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("APKS / XAPK to Single APK Converter", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "Merges split APKs (base + ABI + DPI + language splits), renumbers multi-DEX, ZipAligns, and signs with ApexMods RSA key.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = bundlePath,
                    onValueChange = { bundlePath = it },
                    label = { Text("Input .apks or .xapk Path") },
                    placeholder = { Text("/storage/emulated/0/Download/app.xapk") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("converter_bundle_path_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (bundlePath.isBlank()) return@OutlinedButton
                            scope.launch {
                                ApkToolsEngine.inspectSplitBundle(bundlePath.trim())
                                    .onSuccess { info ->
                                        splitInfo = info
                                        selectedSplits = info.splits.toSet()
                                        convertLogs = listOf("Loaded ${info.format} archive (${info.splits.size} splits, ${info.obbEntries.size} OBBs)")
                                    }
                                    .onFailure { convertLogs = listOf("Inspect error: ${it.message}") }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Inspect Splits") }

                    Button(
                        onClick = {
                            if (bundlePath.isBlank()) return@Button
                            scope.launch {
                                isBusy = true
                                val src = File(bundlePath.trim())
                                val out = File(src.parentFile ?: buildsDir, "${src.nameWithoutExtension}_merged.apk")
                                ApkToolsEngine.convertBundleToApk(
                                    bundlePath = src.absolutePath,
                                    outputApkPath = out.absolutePath,
                                    selectedSplits = selectedSplits.toList().ifEmpty { null },
                                    signerName = "ApexMods"
                                ).onSuccess { (_, logs) ->
                                    convertLogs = logs
                                    convertedApkPath = out.absolutePath
                                    viewModel.emitMessage("Converted to ${out.name}")
                                    viewModel.refreshDirectory()
                                }.onFailure { err ->
                                    convertLogs = listOf("Conversion failed: ${err.message}")
                                }
                                isBusy = false
                            }
                        },
                        enabled = !isBusy && bundlePath.isNotBlank(),
                        modifier = Modifier.weight(1f).testTag("convert_apks_button")
                    ) {
                        Text(if (isBusy) "Merging..." else "Convert to APK")
                    }
                }
            }
        }

        splitInfo?.let { info ->
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Splits in ${info.format} (${info.splits.size})", style = MaterialTheme.typography.titleSmall)
                    info.splits.forEach { splitName ->
                        val checked = splitName in selectedSplits
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable {
                                selectedSplits = if (checked) selectedSplits - splitName else selectedSplits + splitName
                            }
                        ) {
                            Checkbox(checked = checked, onCheckedChange = {
                                selectedSplits = if (it) selectedSplits + splitName else selectedSplits - splitName
                            })
                            Text(splitName, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        if (convertLogs.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF070A10), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    convertLogs.forEach { line ->
                        Text(line, style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = TermInfo))
                    }
                    convertedApkPath?.let { path ->
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = { viewModel.openApkInspector(path) }) {
                            Text("Inspect Converted APK")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledAppsPanel(
    viewModel: ApexViewModel,
    modifier: Modifier = Modifier
) {
    val apps by viewModel.installedApps.collectAsState()
    var filter by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (apps.isEmpty()) viewModel.loadInstalledApps()
    }

    val filtered = apps.filter {
        filter.isBlank() || it.label.contains(filter, true) || it.packageName.contains(filter, true)
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                placeholder = { Text("Filter installed apps...") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { viewModel.loadInstalledApps() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh Apps")
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(filtered, key = { it.packageName }) { app ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Android,
                            contentDescription = null,
                            tint = if (app.isSystem) MaterialTheme.colorScheme.onSurfaceVariant else TermSuccess
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "v${app.versionName}  •  ${FileOperations.formatSize(app.apkSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { viewModel.openApkInspector(app.sourceApkPath) }) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = "Inspect APK", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { viewModel.exportInstalledApk(app) }) {
                            Icon(Icons.Filled.Download, contentDescription = "Export APK to Builds")
                        }
                    }
                }
            }
        }
    }
}
