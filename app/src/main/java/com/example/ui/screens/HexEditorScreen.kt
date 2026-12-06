package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.FileOperations
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TermInfo
import com.example.ui.theme.TermSuccess
import com.example.ui.theme.TermWarning
import com.example.ui.theme.apexFlowingBorder
import com.example.ui.theme.rememberFlowingGradientBrush
import com.example.ui.viewmodel.ApexViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile

@Composable
fun HexEditorScreen(
    filePath: String,
    viewModel: ApexViewModel,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val file = remember(filePath) { File(filePath) }
    val maxEditableBytes = 512 * 1024 // Up to 512 KB loaded into live editor window

    var bytes by remember { mutableStateOf(ByteArray(0)) }
    var totalFileLength by remember { mutableStateOf(0L) }
    var isLoading by remember { mutableStateOf(true) }
    var isDirty by remember { mutableStateOf(false) }
    var selectedOffset by remember { mutableIntStateOf(0) }
    var hexEditInput by remember { mutableStateOf("00") }
    var asciiEditInput by remember { mutableStateOf("") }
    var showSearchDialog by remember { mutableStateOf(false) }
    var searchInput by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val gradientBrush = rememberFlowingGradientBrush()

    LaunchedEffect(filePath) {
        isLoading = true
        withContext(Dispatchers.IO) {
            runCatching {
                totalFileLength = file.length()
                val toRead = minOf(totalFileLength, maxEditableBytes.toLong()).toInt().coerceAtLeast(0)
                val buf = ByteArray(toRead)
                if (toRead > 0) {
                    RandomAccessFile(file, "r").use { raf -> raf.readFully(buf) }
                }
                buf
            }
        }.onSuccess { loaded ->
            bytes = loaded
            selectedOffset = 0
            if (loaded.isNotEmpty()) {
                val b = loaded[0].toInt() and 0xFF
                hexEditInput = "%02X".format(b)
                asciiEditInput = if (b in 32..126) b.toChar().toString() else ""
            }
        }.onFailure {
            viewModel.emitMessage("Failed to load binary: ${it.message}")
        }
        isLoading = false
    }

    val magicLabel = remember(bytes, revision) { detectFileMagic(bytes) }
    val bytesPerRow = 8
    val rowCount = remember(bytes.size, revision) {
        if (bytes.isEmpty()) 0 else (bytes.size + bytesPerRow - 1) / bytesPerRow
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07090F))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Header
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("hex_editor_back")) {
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
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = magicLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "HEX EDITOR  •  ${FileOperations.formatSize(totalFileLength)} (${bytes.size} bytes loaded)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = { showSearchDialog = true },
                        modifier = Modifier.testTag("hex_search_button")
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = "Search Hex or Jump Offset")
                    }

                    IconButton(
                        onClick = {
                            bytes = bytes + byteArrayOf(0x00)
                            selectedOffset = bytes.lastIndex
                            hexEditInput = "00"
                            asciiEditInput = ""
                            isDirty = true
                            revision++
                        },
                        modifier = Modifier.testTag("hex_append_byte")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Append Byte")
                    }

                    IconButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        if (totalFileLength <= maxEditableBytes) {
                                            file.writeBytes(bytes)
                                        } else {
                                            RandomAccessFile(file, "rw").use { raf ->
                                                raf.seek(0L)
                                                raf.write(bytes)
                                            }
                                        }
                                    }
                                }.onSuccess {
                                    isDirty = false
                                    totalFileLength = file.length()
                                    viewModel.emitMessage("Saved binary changes to ${file.name}")
                                }.onFailure {
                                    viewModel.emitMessage("Hex save failed: ${it.message}")
                                }
                            }
                        },
                        modifier = Modifier.testTag("hex_save_button")
                    ) {
                        Icon(
                            Icons.Filled.Save,
                            contentDescription = "Save Binary",
                            tint = if (isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(gradientBrush))
            }
        }

        // Column Labels Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF101522))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "OFFSET",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TermInfo),
                modifier = Modifier.width(66.dp)
            )
            Text(
                text = "00 01 02 03 04 05 06 07",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "ASCII",
                style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TermSuccess),
                modifier = Modifier.width(74.dp),
                textAlign = TextAlign.End
            )
        }

        // Hex Rows
        if (isLoading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (bytes.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Empty binary file. Tap + to append bytes.", color = Color(0xFF94A3B8))
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(vertical = 6.dp),
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("hex_rows_list")
            ) {
                items(count = rowCount, key = { it }) { rowIdx ->
                    val rowStart = rowIdx * bytesPerRow
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (rowIdx % 2 == 0) Color.Transparent else Color(0xFF0C101B))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "%08X".format(rowStart),
                            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = Color(0xFF64748B)),
                            modifier = Modifier.width(66.dp)
                        )

                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            for (col in 0 until bytesPerRow) {
                                val offset = rowStart + col
                                if (offset < bytes.size) {
                                    val unsigned = bytes[offset].toInt() and 0xFF
                                    val isSel = offset == selectedOffset
                                    val byteColor = when {
                                        isSel -> Color(0xFF06080E)
                                        unsigned == 0 -> Color(0xFF475569)
                                        unsigned in 32..126 -> Color(0xFFE2E8F0)
                                        else -> TermWarning
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent)
                                            .clickable {
                                                selectedOffset = offset
                                                hexEditInput = "%02X".format(unsigned)
                                                asciiEditInput = if (unsigned in 32..126) unsigned.toChar().toString() else ""
                                            }
                                            .padding(horizontal = 3.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "%02X".format(unsigned),
                                            style = TextStyle(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                                color = byteColor
                                            )
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "  ",
                                        style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp)
                                    )
                                }
                            }
                        }

                        // ASCII Preview
                        val asciiStr = buildString {
                            for (col in 0 until bytesPerRow) {
                                val offset = rowStart + col
                                if (offset < bytes.size) {
                                    val u = bytes[offset].toInt() and 0xFF
                                    append(if (u in 32..126) u.toChar() else '.')
                                }
                            }
                        }
                        Text(
                            text = asciiStr,
                            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp, color = TermSuccess),
                            modifier = Modifier.width(74.dp),
                            textAlign = TextAlign.End
                        )
                    }
                }
            }
        }

        // Byte Inspector & Live Patch Bar
        if (bytes.isNotEmpty() && selectedOffset in bytes.indices) {
            val curUnsigned = bytes[selectedOffset].toInt() and 0xFF
            val barShape = RoundedCornerShape(14.dp)
            Surface(
                color = Color(0xFF101522),
                shape = barShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp)
                    .apexFlowingBorder(width = 1.25.dp, shape = barShape)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Offset 0x%08X  |  Dec: %d  |  Bin: %s".format(
                                selectedOffset,
                                curUnsigned,
                                curUnsigned.toString(2).padStart(8, '0')
                            ),
                            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = hexEditInput,
                            onValueChange = { raw ->
                                val clean = raw.uppercase().filter { it in "0123456789ABCDEF" }.take(2)
                                hexEditInput = clean
                            },
                            label = { Text("Hex (00-FF)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("hex_byte_input")
                        )
                        OutlinedTextField(
                            value = asciiEditInput,
                            onValueChange = { raw ->
                                asciiEditInput = raw.take(1)
                                raw.firstOrNull()?.let { ch ->
                                    hexEditInput = "%02X".format(ch.code and 0xFF)
                                }
                            },
                            label = { Text("ASCII") },
                            singleLine = true,
                            modifier = Modifier.width(86.dp)
                        )
                        Button(
                            onClick = {
                                val parsed = hexEditInput.toIntOrNull(16)
                                if (parsed != null && selectedOffset in bytes.indices) {
                                    bytes[selectedOffset] = parsed.toByte()
                                    isDirty = true
                                    revision++
                                    if (selectedOffset + 1 < bytes.size) {
                                        selectedOffset++
                                        val nextU = bytes[selectedOffset].toInt() and 0xFF
                                        hexEditInput = "%02X".format(nextU)
                                        asciiEditInput = if (nextU in 32..126) nextU.toChar().toString() else ""
                                    }
                                }
                            },
                            modifier = Modifier.testTag("hex_apply_byte")
                        ) {
                            Text("Patch")
                        }
                    }
                }
            }
        }
    }

    if (showSearchDialog) {
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = { Text("Find Hex / Text or Jump Offset") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchInput,
                        onValueChange = { searchInput = it },
                        label = { Text("e.g. 7F 45 4C 46, 0x100, or ASCII") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val cleaned = searchInput.trim().removePrefix("0x").removePrefix("0X")
                        val targetOff = cleaned.toIntOrNull(16)
                        if (targetOff != null && targetOff in bytes.indices) {
                            selectedOffset = targetOff
                            val u = bytes[targetOff].toInt() and 0xFF
                            hexEditInput = "%02X".format(u)
                            scope.launch { listState.scrollToItem(targetOff / bytesPerRow) }
                            showSearchDialog = false
                        } else {
                            viewModel.emitMessage("Offset out of range")
                        }
                    }) { Text("Jump") }

                    Button(onClick = {
                        val found = searchBytes(bytes, searchInput.trim())
                        if (found >= 0) {
                            selectedOffset = found
                            val u = bytes[found].toInt() and 0xFF
                            hexEditInput = "%02X".format(u)
                            scope.launch { listState.scrollToItem(found / bytesPerRow) }
                            viewModel.emitMessage("Found match at 0x%08X".format(found))
                            showSearchDialog = false
                        } else {
                            viewModel.emitMessage("Pattern not found")
                        }
                    }) { Text("Find") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showSearchDialog = false }) { Text("Cancel") }
            }
        )
    }
}

private fun detectFileMagic(bytes: ByteArray): String {
    if (bytes.size < 4) return "RAW"
    val b0 = bytes[0].toInt() and 0xFF
    val b1 = bytes[1].toInt() and 0xFF
    val b2 = bytes[2].toInt() and 0xFF
    val b3 = bytes[3].toInt() and 0xFF
    return when {
        b0 == 0x50 && b1 == 0x4B && b2 == 0x03 && b3 == 0x04 -> "ZIP / APK"
        b0 == 0x7F && b1 == 0x45 && b2 == 0x4C && b3 == 0x46 -> "ELF NDK LIB"
        b0 == 0x64 && b1 == 0x65 && b2 == 0x78 && b3 == 0x0A -> "ANDROID DEX"
        b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47 -> "PNG IMAGE"
        b0 == 0x03 && b1 == 0x00 && b2 == 0x08 && b3 == 0x00 -> "BINARY AXML"
        else -> "BINARY"
    }
}

private fun searchBytes(haystack: ByteArray, query: String): Int {
    if (query.isEmpty() || haystack.isEmpty()) return -1
    val hexTokens = query.split(" ").filter { it.isNotBlank() }
    val pattern: ByteArray = if (hexTokens.all { it.length == 2 && it.toIntOrNull(16) != null }) {
        hexTokens.map { it.toInt(16).toByte() }.toByteArray()
    } else {
        query.toByteArray(Charsets.UTF_8)
    }
    if (pattern.isEmpty() || pattern.size > haystack.size) return -1
    outer@ for (i in 0..(haystack.size - pattern.size)) {
        for (j in pattern.indices) {
            if (haystack[i + j] != pattern[j]) continue@outer
        }
        return i
    }
    return -1
}
