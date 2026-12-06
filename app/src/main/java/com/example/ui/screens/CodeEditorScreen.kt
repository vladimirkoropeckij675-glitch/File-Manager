package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ApexPythonEngine
import com.example.core.RootManager
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TermError
import com.example.ui.theme.TermSuccess
import com.example.ui.theme.rememberFlowingGradientBrush
import com.example.ui.viewmodel.ApexViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun CodeEditorScreen(
    filePath: String,
    viewModel: ApexViewModel,
    onClose: () -> Unit,
    onSwitchToHex: (String) -> Unit
) {
    BackHandler { onClose() }

    val settings by viewModel.styleSettings.collectAsState()
    val file = remember(filePath) { File(filePath) }
    val ext = remember(filePath) { file.extension.lowercase() }
    val isRunnable = ext in listOf("py", "sh")
    val langBadge = when (ext) {
        "py" -> "PYTHON 3"
        "c", "h" -> "C / NDK"
        "cpp", "hpp", "cc" -> "C++ / NDK"
        "java" -> "JAVA"
        "kt", "kts" -> "KOTLIN"
        "xml" -> "XML"
        "json" -> "JSON"
        "sh" -> "SHELL"
        "mk" -> "ANDROID.MK"
        else -> ext.uppercase().ifBlank { "TEXT" }
    }

    var content by remember { mutableStateOf("") }
    var originalContent by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var showFindReplace by remember { mutableStateOf(false) }
    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var runOutput by remember { mutableStateOf<String?>(null) }
    var runHasError by remember { mutableStateOf(false) }
    var isRunning by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val gradientBrush = rememberFlowingGradientBrush()
    val isDirty = content != originalContent

    LaunchedEffect(filePath) {
        isLoading = true
        loadError = null
        withContext(Dispatchers.IO) {
            runCatching {
                if (file.length() > 2 * 1024 * 1024) {
                    error("File is larger than 2 MB. Open it in Hex Editor for binary inspection.")
                }
                file.readText(Charsets.UTF_8)
            }
        }.onSuccess {
            content = it
            originalContent = it
        }.onFailure {
            loadError = it.message ?: "Unable to read file"
        }
        isLoading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Editor Header
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("code_editor_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = file.name + if (isDirty) " •" else "",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = langBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "${content.lines().size} lines  •  ${content.length} chars",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (isRunnable) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    isRunning = true
                                    // Auto-save before running
                                    withContext(Dispatchers.IO) { runCatching { file.writeText(content) } }
                                    originalContent = content
                                    if (ext == "py") {
                                        val res = ApexPythonEngine.executeCode(
                                            code = content,
                                            workingDir = file.parent ?: viewModel.workspaceDir.absolutePath,
                                            argv = listOf(file.name)
                                        )
                                        runHasError = res.exitCode != 0
                                        runOutput = buildString {
                                            if (res.output.isNotEmpty()) append(res.output)
                                            if (res.error.isNotEmpty()) {
                                                if (isNotEmpty()) append('\n')
                                                append(res.error)
                                            }
                                            if (isEmpty()) append("(Exited with code ${res.exitCode})")
                                        }
                                    } else {
                                        val res = RootManager.execShell(
                                            command = content,
                                            workingDir = file.parent ?: viewModel.workspaceDir.absolutePath,
                                            asRoot = settings.rootEnabled
                                        )
                                        runHasError = !res.isSuccess
                                        runOutput = (res.stdout + "\n" + res.stderr).trim().ifEmpty { "(Exit ${res.exitCode})" }
                                    }
                                    isRunning = false
                                }
                            },
                            modifier = Modifier.testTag("code_editor_run")
                        ) {
                            if (isRunning) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Run Script", tint = TermSuccess)
                            }
                        }
                    }

                    IconButton(
                        onClick = { showFindReplace = !showFindReplace },
                        modifier = Modifier.testTag("code_editor_find")
                    ) {
                        Icon(Icons.Filled.FindReplace, contentDescription = "Find and Replace")
                    }

                    IconButton(
                        onClick = { onSwitchToHex(filePath) },
                        modifier = Modifier.testTag("code_editor_hex_switch")
                    ) {
                        Icon(Icons.Filled.Memory, contentDescription = "Open in Hex Editor")
                    }

                    IconButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    runCatching { file.writeText(content, Charsets.UTF_8) }
                                }.onSuccess {
                                    originalContent = content
                                    viewModel.emitMessage("Saved ${file.name}")
                                }.onFailure {
                                    viewModel.emitMessage("Save failed: ${it.message}")
                                }
                            }
                        },
                        modifier = Modifier.testTag("code_editor_save")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = "Save File",
                            tint = if (isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(gradientBrush)
                )
            }
        }

        // Find & Replace Bar
        AnimatedVisibility(visible = showFindReplace) {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(8.dp)
                ) {
                    OutlinedTextField(
                        value = findText,
                        onValueChange = { findText = it },
                        label = { Text("Find") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = replaceText,
                        onValueChange = { replaceText = it },
                        label = { Text("Replace") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (findText.isNotEmpty()) {
                                content = content.replace(findText, replaceText)
                                viewModel.emitMessage("Replaced all occurrences of '$findText'")
                            }
                        }
                    ) {
                        Text("All")
                    }
                }
            }
        }

        // Main Editor Body
        if (isLoading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (loadError != null) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(loadError!!, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { onSwitchToHex(filePath) }) {
                        Text("Open in Hex Editor")
                    }
                }
            }
        } else {
            val vScroll = rememberScrollState()
            val hScroll = rememberScrollState()
            val lineCount = content.count { it == '\n' } + 1
            val fontSize = settings.editorFontSizeSp.sp
            val lineHeight = (settings.editorFontSizeSp + 7).sp

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(vScroll)
            ) {
                // Line Numbers Gutter
                Column(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    val gutterText = remember(lineCount) { (1..lineCount).joinToString("\n") }
                    Text(
                        text = gutterText,
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    )
                }

                // Editable Monospace Canvas
                BasicTextField(
                    value = content,
                    onValueChange = { content = it },
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .horizontalScroll(hScroll)
                        .padding(12.dp)
                        .testTag("code_editor_text_field")
                )
            }
        }

        // Inline Run Output Console (for Python & Shell)
        AnimatedVisibility(visible = runOutput != null) {
            Surface(
                color = Color(0xFF070A10),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF121826))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "EXECUTION OUTPUT (${if (ext == "py") "ApexPython" else "Shell"})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (runHasError) TermError else TermSuccess,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { runOutput = null }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Close Output", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(
                        text = runOutput.orEmpty(),
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = if (runHasError) TermError else Color(0xFFE5EFFB)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                            .testTag("code_editor_run_output")
                    )
                }
            }
        }
    }
}
