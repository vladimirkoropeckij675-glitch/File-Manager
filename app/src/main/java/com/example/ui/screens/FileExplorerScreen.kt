package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.core.FileHashes
import com.example.core.FileOperations
import com.example.core.RootManager
import com.example.model.ClipboardMode
import com.example.model.FileItem
import com.example.model.RootStatus
import com.example.model.SortField
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.TermInfo
import com.example.ui.theme.TermSuccess
import com.example.ui.theme.TermWarning
import com.example.ui.theme.apexFlowingBackground
import com.example.ui.theme.apexFlowingBorder
import com.example.ui.theme.rememberFlowingGradientBrush
import com.example.ui.viewmodel.ApexViewModel
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun FileExplorerScreen(
    viewModel: ApexViewModel,
    showDrawerButton: Boolean,
    onOpenDrawer: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentPath by viewModel.currentPath.collectAsState()
    val files by viewModel.files.collectAsState()
    val isLoading by viewModel.isLoadingFiles.collectAsState()
    val settings by viewModel.styleSettings.collectAsState()
    val selectedPaths by viewModel.selectedPaths.collectAsState()
    val clipboard by viewModel.clipboard.collectAsState()
    val hasAllFiles by viewModel.hasAllFilesAccess.collectAsState()
    val rootStatus by viewModel.rootStatus.collectAsState()
    val sortField by viewModel.sortField.collectAsState()
    val sortAsc by viewModel.sortAscending.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val isSearchActive by viewModel.isSearchActive.collectAsState()

    var addressEditMode by remember { mutableStateOf(false) }
    var addressInput by remember(currentPath) { mutableStateOf(currentPath) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showCreateMenu by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileItem?>(null) }
    var propertiesTarget by remember { mutableStateOf<FileItem?>(null) }
    var zipTargets by remember { mutableStateOf<List<String>?>(null) }
    var deleteTargets by remember { mutableStateOf<List<String>?>(null) }

    val gradientBrush = rememberFlowingGradientBrush()
    val coroutineScope = rememberCoroutineScope()

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Action Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        if (showDrawerButton) {
                            IconButton(
                                onClick = onOpenDrawer,
                                modifier = Modifier.testTag("open_tree_drawer_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AccountTree,
                                    contentDescription = "Open Folder Tree",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (isSearchActive) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { viewModel.setSearch(it, true) },
                                placeholder = { Text("Search files recursively...") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("explorer_search_input"),
                                trailingIcon = {
                                    IconButton(onClick = { viewModel.setSearch("", false) }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Close Search")
                                    }
                                }
                            )
                        } else {
                            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "ApexFiles",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "ApexMods",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${files.size} items",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            IconButton(
                                onClick = { viewModel.openTerminalInDirectory(currentPath) },
                                modifier = Modifier.testTag("explorer_open_terminal_here")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Terminal,
                                    contentDescription = "Open Terminal in Current Folder",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { viewModel.setSearch("", true) },
                                modifier = Modifier.testTag("explorer_search_button")
                            ) {
                                Icon(Icons.Filled.Search, contentDescription = "Search Files")
                            }
                            IconButton(
                                onClick = { viewModel.setGridView(!settings.isGridView) },
                                modifier = Modifier.testTag("explorer_view_mode_button")
                            ) {
                                Icon(
                                    imageVector = if (settings.isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                                    contentDescription = "Toggle List or Grid View"
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { showSortMenu = true },
                                    modifier = Modifier.testTag("explorer_sort_button")
                                ) {
                                    Icon(Icons.Filled.Sort, contentDescription = "Sort Files")
                                }
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    SortField.entries.forEach { field ->
                                        val active = field == sortField
                                        val suffix = if (active) (if (sortAsc) " ↑" else " ↓") else ""
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "${field.label}$suffix",
                                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            onClick = {
                                                showSortMenu = false
                                                viewModel.setSort(field)
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Refresh") },
                                        leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                                        onClick = {
                                            showSortMenu = false
                                            viewModel.refreshDirectory()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Animated Flowing Gradient Accent Strip
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(gradientBrush)
                    )

                    // Windows Explorer-style Address & Command Bar
                    AddressAndCommandBar(
                        currentPath = currentPath,
                        editMode = addressEditMode,
                        inputValue = addressInput,
                        onInputChange = { addressInput = it },
                        onEnterEditMode = {
                            addressInput = currentPath
                            addressEditMode = true
                        },
                        onExitEditMode = { addressEditMode = false },
                        onNavigateUp = { viewModel.navigateUp() },
                        onNavigatePath = { viewModel.navigateTo(it) },
                        onSubmitAddressOrCmd = {
                            addressEditMode = false
                            viewModel.submitAddressOrCommand(it)
                        }
                    )
                }
            }

            // All Files Permission Banner (Android 11+)
            AnimatedVisibility(visible = !hasAllFiles) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .apexFlowingBorder(width = 1.dp, shape = RoundedCornerShape(12.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "All Files Access Recommended",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Grant All Files permission to browse /storage/emulated/0 freely. ApexWorkspace works immediately.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onRequestAllFilesAccess,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("grant_all_files_button")
                        ) {
                            Text("Grant", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Multi-select Batch Action Bar
            AnimatedVisibility(visible = selectedPaths.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        IconButton(onClick = { viewModel.clearSelection() }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear Selection")
                        }
                        Text(
                            text = "${selectedPaths.size} selected",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.selectAll() }) {
                            Icon(Icons.Filled.SelectAll, contentDescription = "Select All")
                        }
                        IconButton(onClick = { viewModel.setClipboard(selectedPaths.toList(), ClipboardMode.COPY) }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Selected")
                        }
                        IconButton(onClick = { viewModel.setClipboard(selectedPaths.toList(), ClipboardMode.CUT) }) {
                            Icon(Icons.Filled.ContentCut, contentDescription = "Cut Selected")
                        }
                        IconButton(onClick = { zipTargets = selectedPaths.toList() }) {
                            Icon(Icons.Filled.FolderZip, contentDescription = "Zip Selected")
                        }
                        IconButton(onClick = { deleteTargets = selectedPaths.toList() }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete Selected", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            // Active Clipboard Bar
            AnimatedVisibility(visible = clipboard != null) {
                clipboard?.let { cb ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${if (cb.mode == ClipboardMode.COPY) "Copy" else "Move"} ${cb.paths.size} item(s) here",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.clearClipboard() }) {
                                Text("Cancel")
                            }
                            Button(
                                onClick = { viewModel.pasteClipboard() },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("paste_clipboard_button")
                            ) {
                                Text("Paste")
                            }
                        }
                    }
                }
            }

            // Main File Listing
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (files.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (isSearchActive) "No matching files found" else "Empty folder",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Tap + to create a file or folder, or use >_ to launch a terminal here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (settings.isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 148.dp),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 92.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize().testTag("file_grid")
                ) {
                    items(files, key = { it.path }) { item ->
                        FileGridCard(
                            item = item,
                            isSelected = item.path in selectedPaths,
                            onClick = {
                                if (selectedPaths.isNotEmpty()) viewModel.toggleSelection(item.path)
                                else handleFilePrimaryClick(item, viewModel)
                            },
                            onLongClick = { viewModel.toggleSelection(item.path) },
                            onAction = { action ->
                                handleFileAction(
                                    action = action,
                                    item = item,
                                    viewModel = viewModel,
                                    onRename = { renameTarget = item },
                                    onProps = { propertiesTarget = item },
                                    onZip = { zipTargets = listOf(item.path) },
                                    onDelete = { deleteTargets = listOf(item.path) }
                                )
                            }
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize().testTag("file_list")
                ) {
                    items(files, key = { it.path }) { item ->
                        FileListRow(
                            item = item,
                            isSelected = item.path in selectedPaths,
                            onClick = {
                                if (selectedPaths.isNotEmpty()) viewModel.toggleSelection(item.path)
                                else handleFilePrimaryClick(item, viewModel)
                            },
                            onLongClick = { viewModel.toggleSelection(item.path) },
                            onAction = { action ->
                                handleFileAction(
                                    action = action,
                                    item = item,
                                    viewModel = viewModel,
                                    onRename = { renameTarget = item },
                                    onProps = { propertiesTarget = item },
                                    onZip = { zipTargets = listOf(item.path) },
                                    onDelete = { deleteTargets = listOf(item.path) }
                                )
                            }
                        )
                    }
                }
            }
        }

        // Create FAB with menu
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            FloatingActionButton(
                onClick = { showCreateMenu = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("create_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Create File or Folder")
            }
            DropdownMenu(
                expanded = showCreateMenu,
                onDismissRequest = { showCreateMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text("New Folder") },
                    leadingIcon = { Icon(Icons.Filled.CreateNewFolder, null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = {
                        showCreateMenu = false
                        showNewFolderDialog = true
                    },
                    modifier = Modifier.testTag("menu_new_folder")
                )
                DropdownMenuItem(
                    text = { Text("New File / Script") },
                    leadingIcon = { Icon(Icons.Filled.NoteAdd, null, tint = MaterialTheme.colorScheme.secondary) },
                    onClick = {
                        showCreateMenu = false
                        showNewFileDialog = true
                    },
                    modifier = Modifier.testTag("menu_new_file")
                )
                DropdownMenuItem(
                    text = { Text("Open Terminal Here") },
                    leadingIcon = { Icon(Icons.Filled.Terminal, null, tint = MaterialTheme.colorScheme.tertiary) },
                    onClick = {
                        showCreateMenu = false
                        viewModel.openTerminalInDirectory(currentPath)
                    },
                    modifier = Modifier.testTag("menu_open_terminal")
                )
            }
        }
    }

    // ---- Dialogs ----
    if (showNewFolderDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Create New Folder") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_folder_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) viewModel.createFolder(name)
                        showNewFolderDialog = false
                    },
                    modifier = Modifier.testTag("confirm_new_folder_button")
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showNewFileDialog) {
        var name by remember { mutableStateOf("script.py") }
        val templates = listOf(
            "Python (.py)" to ("script.py" to "# ApexFiles Python Script\nprint('Hello from ApexMods!')\n"),
            "C++ (.cpp)" to ("native.cpp" to "#include <jni.h>\n\n// ApexMods Native C++\n"),
            "Shell (.sh)" to ("run.sh" to "#!/system/bin/sh\necho \"ApexFiles Shell\"\n"),
            "XML (.xml)" to ("config.xml" to "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<config />\n"),
            "Text (.txt)" to ("notes.txt" to "")
        )
        var selectedTemplate by remember { mutableStateOf(templates[0].second.second) }

        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("Create New File") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("File name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_file_name_input")
                    )
                    Text("Quick Template:", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        templates.forEach { (label, pair) ->
                            OutlinedButton(
                                onClick = {
                                    name = pair.first
                                    selectedTemplate = pair.second
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(label, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) viewModel.createFile(name, selectedTemplate)
                        showNewFileDialog = false
                    },
                    modifier = Modifier.testTag("confirm_new_file_button")
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target.path) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Item") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newName.isNotBlank() && newName != target.name) {
                        viewModel.renameItem(target.path, newName)
                    }
                    renameTarget = null
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    zipTargets?.let { targets ->
        var zipName by remember { mutableStateOf("apex_archive.zip") }
        AlertDialog(
            onDismissRequest = { zipTargets = null },
            title = { Text("Compress to ZIP") },
            text = {
                OutlinedTextField(
                    value = zipName,
                    onValueChange = { zipName = it },
                    label = { Text("Archive name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (zipName.isNotBlank()) viewModel.zipItems(targets, zipName)
                    zipTargets = null
                }) { Text("Create ZIP") }
            },
            dismissButton = {
                TextButton(onClick = { zipTargets = null }) { Text("Cancel") }
            }
        )
    }

    deleteTargets?.let { targets ->
        AlertDialog(
            onDismissRequest = { deleteTargets = null },
            title = { Text("Delete ${targets.size} item(s)?") },
            text = { Text("This action permanently removes the selected file(s) or folder(s) from storage.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteItems(targets)
                    deleteTargets = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargets = null }) { Text("Cancel") }
            }
        )
    }

    propertiesTarget?.let { item ->
        var hashes by remember(item.path) { mutableStateOf<FileHashes?>(null) }
        var chmodOctal by remember { mutableStateOf("755") }
        val isRootReady = settings.rootEnabled && rootStatus == RootStatus.GRANTED

        LaunchedEffect(item.path) {
            if (!item.isDirectory) {
                FileOperations.computeHashes(item.path).onSuccess { hashes = it }
            }
        }

        AlertDialog(
            onDismissRequest = { propertiesTarget = null },
            title = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Path: ${item.path}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Size: ${if (item.isDirectory) "${item.childCount} items" else FileOperations.formatSize(item.sizeBytes)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text("Permissions: ${item.permissions}", style = MaterialTheme.typography.bodySmall)
                    Text("Modified: ${FileOperations.formatDate(item.lastModified)}", style = MaterialTheme.typography.bodySmall)

                    if (!item.isDirectory) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        if (hashes == null) {
                            Text("Computing cryptographic checksums...", style = MaterialTheme.typography.labelSmall)
                        } else {
                            Text("MD5: ${hashes!!.md5}", style = MaterialTheme.typography.labelSmall)
                            Text("SHA-1: ${hashes!!.sha1}", style = MaterialTheme.typography.labelSmall)
                            Text("SHA-256: ${hashes!!.sha256}", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    if (isRootReady) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = chmodOctal,
                                onValueChange = { chmodOctal = it.take(4) },
                                label = { Text("Root chmod") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = {
                                coroutineScope.launch {
                                    val res = RootManager.chmod(item.path, chmodOctal, asRoot = true)
                                    viewModel.emitMessage(
                                        if (res.isSuccess) "chmod $chmodOctal applied" else "chmod failed: ${res.stderr}"
                                    )
                                    viewModel.refreshDirectory()
                                }
                            }) {
                                Text("Apply")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { propertiesTarget = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun AddressAndCommandBar(
    currentPath: String,
    editMode: Boolean,
    inputValue: String,
    onInputChange: (String) -> Unit,
    onEnterEditMode: () -> Unit,
    onExitEditMode: () -> Unit,
    onNavigateUp: () -> Unit,
    onNavigatePath: (String) -> Unit,
    onSubmitAddressOrCmd: (String) -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        IconButton(
            onClick = onNavigateUp,
            modifier = Modifier.size(40.dp).testTag("navigate_up_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Parent Directory",
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(Modifier.width(4.dp))

        Surface(
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .apexFlowingBorder(width = 1.dp, shape = shape, alpha = if (editMode) 1f else 0.45f)
        ) {
            if (editMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp)
                ) {
                    Text(
                        text = ">_",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        value = inputValue,
                        onValueChange = onInputChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { onSubmitAddressOrCmd(inputValue) }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("address_command_input")
                    )
                    IconButton(onClick = { onSubmitAddressOrCmd(inputValue) }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Run Command or Navigate",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onExitEditMode, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Cancel", modifier = Modifier.size(18.dp))
                    }
                }
            } else {
                val segments = currentPath.split("/").filter { it.isNotEmpty() }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { onEnterEditMode() }
                        .padding(horizontal = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = "/",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clickable { onNavigatePath("/") }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                        var acc = ""
                        segments.forEachIndexed { idx, seg ->
                            acc += "/$seg"
                            val targetPath = acc
                            Text(
                                text = seg,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (idx == segments.lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (idx == segments.lastIndex) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier
                                    .clickable { onNavigatePath(targetPath) }
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                            )
                            if (idx < segments.lastIndex) {
                                Text(
                                    text = "›",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onEnterEditMode,
                        modifier = Modifier.size(34.dp).testTag("edit_address_bar_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Type Path or Shell Command",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private enum class FileMenuAction {
    OPEN_CODE, OPEN_HEX, RUN_PYTHON, OPEN_APK, SIGN_APK, CONVERT_BUNDLE,
    EXTRACT, ZIP, RENAME, COPY, CUT, PROPERTIES, DELETE
}

private fun handleFilePrimaryClick(item: FileItem, viewModel: ApexViewModel) {
    if (item.isDirectory) {
        viewModel.navigateTo(item.path)
        return
    }
    when (item.extension) {
        "apk" -> viewModel.openApkInspector(item.path)
        "apks", "xapk" -> viewModel.quickConvertBundleToApk(item.path)
        "so", "bin", "dex", "o", "elf", "dat", "arsc", "db" -> viewModel.openHexEditor(item.path)
        else -> viewModel.openCodeEditor(item.path)
    }
}

private fun handleFileAction(
    action: FileMenuAction,
    item: FileItem,
    viewModel: ApexViewModel,
    onRename: () -> Unit,
    onProps: () -> Unit,
    onZip: () -> Unit,
    onDelete: () -> Unit
) {
    when (action) {
        FileMenuAction.OPEN_CODE -> viewModel.openCodeEditor(item.path)
        FileMenuAction.OPEN_HEX -> viewModel.openHexEditor(item.path)
        FileMenuAction.RUN_PYTHON -> viewModel.runPythonFileInTerminal(item.path)
        FileMenuAction.OPEN_APK -> viewModel.openApkInspector(item.path)
        FileMenuAction.SIGN_APK -> viewModel.quickSignApk(item.path)
        FileMenuAction.CONVERT_BUNDLE -> viewModel.quickConvertBundleToApk(item.path)
        FileMenuAction.EXTRACT -> viewModel.extractArchive(item.path)
        FileMenuAction.ZIP -> onZip()
        FileMenuAction.RENAME -> onRename()
        FileMenuAction.COPY -> viewModel.setClipboard(listOf(item.path), ClipboardMode.COPY)
        FileMenuAction.CUT -> viewModel.setClipboard(listOf(item.path), ClipboardMode.CUT)
        FileMenuAction.PROPERTIES -> onProps()
        FileMenuAction.DELETE -> onDelete()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileListRow(
    item: FileItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onAction: (FileMenuAction) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val badgeColor = fileBadgeColor(item)

    Surface(
        shape = shape,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        else MaterialTheme.colorScheme.surface,
        tonalElevation = if (isSelected) 3.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (isSelected) Modifier.apexFlowingBorder(1.25.dp, shape)
                else Modifier
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("file_row_${item.name}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isSelected) Icons.Filled.CheckBox else fileIcon(item),
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (item.isDirectory) "${item.childCount} items" else FileOperations.formatSize(item.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = item.permissions,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                    )
                    Text(
                        text = FileOperations.formatDate(item.lastModified),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            if (!item.isDirectory && item.extension == "py") {
                IconButton(
                    onClick = { onAction(FileMenuAction.RUN_PYTHON) },
                    modifier = Modifier.size(40.dp).testTag("run_py_${item.name}")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Run Python Script", tint = TermSuccess)
                }
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(40.dp).testTag("file_menu_${item.name}")
                ) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "File Actions")
                }
                FileActionDropdown(
                    item = item,
                    expanded = menuExpanded,
                    onDismiss = { menuExpanded = false },
                    onAction = {
                        menuExpanded = false
                        onAction(it)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGridCard(
    item: FileItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onAction: (FileMenuAction) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    val badgeColor = fileBadgeColor(item)

    Surface(
        shape = shape,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        else MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (isSelected) Modifier.apexFlowingBorder(1.25.dp, shape) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(badgeColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(fileIcon(item), contentDescription = null, tint = badgeColor, modifier = Modifier.size(20.dp))
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Actions", modifier = Modifier.size(18.dp))
                    }
                    FileActionDropdown(
                        item = item,
                        expanded = menuExpanded,
                        onDismiss = { menuExpanded = false },
                        onAction = {
                            menuExpanded = false
                            onAction(it)
                        }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (item.isDirectory) "${item.childCount} items" else FileOperations.formatSize(item.sizeBytes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FileActionDropdown(
    item: FileItem,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onAction: (FileMenuAction) -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (!item.isDirectory) {
            if (item.extension == "py") {
                DropdownMenuItem(
                    text = { Text("Run Python Script") },
                    leadingIcon = { Icon(Icons.Filled.PlayArrow, null, tint = TermSuccess) },
                    onClick = { onAction(FileMenuAction.RUN_PYTHON) }
                )
            }
            if (item.extension == "apk") {
                DropdownMenuItem(
                    text = { Text("Open in APK Editor") },
                    leadingIcon = { Icon(Icons.Filled.Android, null, tint = TermSuccess) },
                    onClick = { onAction(FileMenuAction.OPEN_APK) }
                )
                DropdownMenuItem(
                    text = { Text("Sign APK (ApexMods RSA)") },
                    leadingIcon = { Icon(Icons.Filled.VerifiedUser, null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = { onAction(FileMenuAction.SIGN_APK) }
                )
            }
            if (item.extension in listOf("apks", "xapk")) {
                DropdownMenuItem(
                    text = { Text("Convert to Single APK") },
                    leadingIcon = { Icon(Icons.Filled.Android, null, tint = TermWarning) },
                    onClick = { onAction(FileMenuAction.CONVERT_BUNDLE) }
                )
            }
            DropdownMenuItem(
                text = { Text("Open in Text / Code Editor") },
                leadingIcon = { Icon(Icons.Filled.Code, null) },
                onClick = { onAction(FileMenuAction.OPEN_CODE) }
            )
            DropdownMenuItem(
                text = { Text("Open in Hex Editor") },
                leadingIcon = { Icon(Icons.Filled.Memory, null) },
                onClick = { onAction(FileMenuAction.OPEN_HEX) }
            )
            if (item.extension in listOf("zip", "jar", "apk", "apks", "xapk")) {
                DropdownMenuItem(
                    text = { Text("Extract Archive") },
                    leadingIcon = { Icon(Icons.Filled.Archive, null) },
                    onClick = { onAction(FileMenuAction.EXTRACT) }
                )
            }
            HorizontalDivider()
        }
        DropdownMenuItem(
            text = { Text("Copy") },
            leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
            onClick = { onAction(FileMenuAction.COPY) }
        )
        DropdownMenuItem(
            text = { Text("Cut / Move") },
            leadingIcon = { Icon(Icons.Filled.ContentCut, null) },
            onClick = { onAction(FileMenuAction.CUT) }
        )
        DropdownMenuItem(
            text = { Text("Rename") },
            leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, null) },
            onClick = { onAction(FileMenuAction.RENAME) }
        )
        DropdownMenuItem(
            text = { Text("Compress to ZIP") },
            leadingIcon = { Icon(Icons.Filled.FolderZip, null) },
            onClick = { onAction(FileMenuAction.ZIP) }
        )
        DropdownMenuItem(
            text = { Text("Properties & Hashes") },
            leadingIcon = { Icon(Icons.Filled.Info, null) },
            onClick = { onAction(FileMenuAction.PROPERTIES) }
        )
        DropdownMenuItem(
            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
            leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
            onClick = { onAction(FileMenuAction.DELETE) }
        )
    }
}

@Composable
private fun fileBadgeColor(item: FileItem): Color {
    if (item.isDirectory) return MaterialTheme.colorScheme.primary
    return when (item.extension) {
        "py" -> TermInfo
        "apk", "apks", "xapk" -> TermSuccess
        "c", "cpp", "h", "hpp", "mk", "so", "dex", "bin" -> MaterialTheme.colorScheme.secondary
        "zip", "jar", "tar", "gz" -> TermWarning
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

private fun fileIcon(item: FileItem) = when {
    item.isDirectory -> Icons.Filled.Folder
    item.extension in listOf("apk", "apks", "xapk") -> Icons.Filled.Android
    item.extension in listOf("py", "kt", "java", "c", "cpp", "h", "sh", "mk", "js") -> Icons.Filled.Code
    item.extension in listOf("json", "xml", "gradle", "yml", "yaml") -> Icons.Filled.DataObject
    item.extension in listOf("so", "bin", "dex", "elf", "o") -> Icons.Filled.Memory
    item.extension in listOf("zip", "jar", "rar", "7z") -> Icons.Filled.FolderZip
    else -> Icons.Filled.Description
}
