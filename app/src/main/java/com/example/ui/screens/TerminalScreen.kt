package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MainTab
import com.example.model.RootStatus
import com.example.model.TerminalLineKind
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TermError
import com.example.ui.theme.TermInfo
import com.example.ui.theme.TermSuccess
import com.example.ui.theme.apexFlowingBorder
import com.example.ui.theme.rememberFlowingGradientBrush
import com.example.ui.viewmodel.ApexViewModel

@Composable
fun TerminalScreen(
    viewModel: ApexViewModel,
    modifier: Modifier = Modifier
) {
    val lines by viewModel.terminalLines.collectAsState()
    val termDir by viewModel.terminalDir.collectAsState()
    val history by viewModel.terminalHistory.collectAsState()
    val isBusy by viewModel.isTerminalBusy.collectAsState()
    val settings by viewModel.styleSettings.collectAsState()
    val rootStatus by viewModel.rootStatus.collectAsState()

    val isRoot = settings.rootEnabled && rootStatus == RootStatus.GRANTED
    var commandInput by remember { mutableStateOf("") }
    var historyCursor by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()
    val gradientBrush = rememberFlowingGradientBrush()

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) {
            listState.animateScrollToItem(lines.lastIndex)
        }
    }

    val quickCommands = listOf(
        "ls -la",
        "python --version",
        "python -c \"print(2**32)\"",
        "ndk-info",
        "ndk-build",
        "apk-build",
        "uname -a",
        "help",
        "clear"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .background(Color(0xFF06080D))
    ) {
        // Terminal Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Terminal,
                        contentDescription = "Terminal",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Apex Terminal",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isRoot) TermError.copy(alpha = 0.2f)
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    if (isRoot) {
                                        Icon(
                                            Icons.Filled.Security,
                                            contentDescription = null,
                                            tint = TermError,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Spacer(Modifier.width(3.dp))
                                    }
                                    Text(
                                        text = if (isRoot) "ROOT #" else "SHELL $",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isRoot) TermError else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        Text(
                            text = termDir,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = {
                            viewModel.navigateTo(termDir)
                            viewModel.selectTab(MainTab.FILES)
                        },
                        modifier = Modifier.testTag("terminal_sync_explorer")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = "Open Current Folder in Explorer",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    IconButton(
                        onClick = { viewModel.clearTerminal() },
                        modifier = Modifier.testTag("terminal_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ClearAll,
                            contentDescription = "Clear Terminal"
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

        // Quick Dev Command Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0D111A))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickCommands.forEach { cmd ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF172033),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { viewModel.runTerminalCommand(cmd) }
                        .testTag("term_chip_${cmd.take(10)}")
                ) {
                    Text(
                        text = cmd,
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Console Output Stream
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag("terminal_output_list"),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(lines, key = { it.id }) { line ->
                val color = when (line.kind) {
                    TerminalLineKind.COMMAND -> MaterialTheme.colorScheme.primary
                    TerminalLineKind.STDOUT -> Color(0xFFE6EDF6)
                    TerminalLineKind.STDERR -> TermError
                    TerminalLineKind.SYSTEM -> TermInfo
                    TerminalLineKind.SUCCESS -> TermSuccess
                    TerminalLineKind.ACCENT -> MaterialTheme.colorScheme.secondary
                }
                Text(
                    text = line.text,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = settings.terminalFontSizeSp.sp,
                        lineHeight = (settings.terminalFontSizeSp + 5).sp,
                        fontWeight = if (line.kind == TerminalLineKind.COMMAND || line.kind == TerminalLineKind.ACCENT)
                            FontWeight.Bold else FontWeight.Normal,
                        color = color
                    )
                )
            }
        }

        // Command Input Bar
        val inputShape = RoundedCornerShape(12.dp)
        Surface(
            color = Color(0xFF0E131F),
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .apexFlowingBorder(width = 1.25.dp, shape = inputShape)
                .clip(inputShape)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (isRoot) "#" else "$",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isRoot) TermError else MaterialTheme.colorScheme.primary
                    )
                )
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 14.sp,
                        color = Color(0xFFF3F8FF)
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (commandInput.isNotBlank()) {
                            viewModel.runTerminalCommand(commandInput)
                            commandInput = ""
                            historyCursor = -1
                        }
                    }),
                    decorationBox = { inner ->
                        if (commandInput.isEmpty()) {
                            Text(
                                text = "Enter shell, python, ndk-build, apk-build...",
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 13.sp,
                                    color = Color(0xFF6B7B93)
                                )
                            )
                        }
                        inner()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("terminal_command_input")
                )

                // History Up / Down
                IconButton(
                    onClick = {
                        if (history.isNotEmpty()) {
                            historyCursor = if (historyCursor <= 0) history.lastIndex else historyCursor - 1
                            commandInput = history[historyCursor]
                        }
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowUp,
                        contentDescription = "Previous Command",
                        tint = Color(0xFF94A3B8)
                    )
                }
                IconButton(
                    onClick = {
                        if (history.isNotEmpty() && historyCursor >= 0) {
                            historyCursor = (historyCursor + 1).coerceAtMost(history.lastIndex)
                            commandInput = history[historyCursor]
                        }
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Next Command",
                        tint = Color(0xFF94A3B8)
                    )
                }

                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    IconButton(
                        onClick = {
                            if (commandInput.isNotBlank()) {
                                viewModel.runTerminalCommand(commandInput)
                                commandInput = ""
                                historyCursor = -1
                            }
                        },
                        modifier = Modifier.size(40.dp).testTag("terminal_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Execute Command",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
