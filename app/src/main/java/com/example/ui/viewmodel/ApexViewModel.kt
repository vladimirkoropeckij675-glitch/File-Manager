package com.example.ui.viewmodel

import android.app.Application
import android.os.Build
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ApkSignerEngine
import com.example.core.ApkToolsEngine
import com.example.core.ApexPythonEngine
import com.example.core.FileOperations
import com.example.core.RootManager
import com.example.core.StorageSummary
import com.example.core.TerminalEngine
import com.example.data.SettingsRepository
import com.example.data.WorkspaceSeeder
import com.example.model.ActiveEditor
import com.example.model.AppThemePreset
import com.example.model.ClipboardMode
import com.example.model.FileClipboard
import com.example.model.FileItem
import com.example.model.FolderTreeNode
import com.example.model.InstalledAppItem
import com.example.model.MainTab
import com.example.model.RootStatus
import com.example.model.SortField
import com.example.model.StyleSettings
import com.example.model.TerminalLine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class ApexViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    val workspaceDir: File = WorkspaceSeeder.ensureWorkspace(application)

    val styleSettings: StateFlow<StyleSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, StyleSettings())

    private val _hasAllFilesAccess = MutableStateFlow(checkAllFilesPermission())
    val hasAllFilesAccess: StateFlow<Boolean> = _hasAllFilesAccess.asStateFlow()

    private val _rootStatus = MutableStateFlow(RootStatus.CHECKING)
    val rootStatus: StateFlow<RootStatus> = _rootStatus.asStateFlow()

    private val _activeTab = MutableStateFlow(MainTab.FILES)
    val activeTab: StateFlow<MainTab> = _activeTab.asStateFlow()

    private val _activeEditor = MutableStateFlow<ActiveEditor>(ActiveEditor.None)
    val activeEditor: StateFlow<ActiveEditor> = _activeEditor.asStateFlow()

    // File Explorer State
    private val initialDir: String = run {
        if (checkAllFilesPermission()) {
            val ext = Environment.getExternalStorageDirectory()
            if (ext.exists() && ext.canRead()) ext.absolutePath else workspaceDir.absolutePath
        } else {
            workspaceDir.absolutePath
        }
    }

    private val _currentPath = MutableStateFlow(initialDir)
    val currentPath: StateFlow<String> = _currentPath.asStateFlow()

    private val _files = MutableStateFlow<List<FileItem>>(emptyList())
    val files: StateFlow<List<FileItem>> = _files.asStateFlow()

    private val _isLoadingFiles = MutableStateFlow(false)
    val isLoadingFiles: StateFlow<Boolean> = _isLoadingFiles.asStateFlow()

    private val _sortField = MutableStateFlow(SortField.NAME)
    val sortField: StateFlow<SortField> = _sortField.asStateFlow()

    private val _sortAscending = MutableStateFlow(true)
    val sortAscending: StateFlow<Boolean> = _sortAscending.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isSearchActive = MutableStateFlow(false)
    val isSearchActive: StateFlow<Boolean> = _isSearchActive.asStateFlow()

    private val _selectedPaths = MutableStateFlow<Set<String>>(emptySet())
    val selectedPaths: StateFlow<Set<String>> = _selectedPaths.asStateFlow()

    private val _clipboard = MutableStateFlow<FileClipboard?>(null)
    val clipboard: StateFlow<FileClipboard?> = _clipboard.asStateFlow()

    private val _storageSummary = MutableStateFlow(FileOperations.getStorageSummary(workspaceDir.absolutePath))
    val storageSummary: StateFlow<StorageSummary> = _storageSummary.asStateFlow()

    // Folder Tree State
    private val _treeRoots = MutableStateFlow<List<FolderTreeNode>>(emptyList())
    val treeRoots: StateFlow<List<FolderTreeNode>> = _treeRoots.asStateFlow()

    // Terminal State
    private val _terminalDir = MutableStateFlow(initialDir)
    val terminalDir: StateFlow<String> = _terminalDir.asStateFlow()

    private val _terminalLines = MutableStateFlow(
        TerminalEngine.welcomeBanner(initialDir, isRoot = false)
    )
    val terminalLines: StateFlow<List<TerminalLine>> = _terminalLines.asStateFlow()

    private val _terminalHistory = MutableStateFlow<List<String>>(emptyList())
    val terminalHistory: StateFlow<List<String>> = _terminalHistory.asStateFlow()

    private val _isTerminalBusy = MutableStateFlow(false)
    val isTerminalBusy: StateFlow<Boolean> = _isTerminalBusy.asStateFlow()

    // Installed Apps Cache for Studio
    private val _installedApps = MutableStateFlow<List<InstalledAppItem>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppItem>> = _installedApps.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    init {
        refreshRootDetection()
        initFolderTree()
        refreshDirectory()
        viewModelScope.launch {
            styleSettings.collect {
                refreshDirectory()
            }
        }
    }

    fun emitMessage(msg: String) {
        _toastEvents.tryEmit(msg)
    }

    fun checkAllFilesPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    fun refreshPermissionsState() {
        val granted = checkAllFilesPermission()
        _hasAllFilesAccess.value = granted
        initFolderTree()
        refreshDirectory()
    }

    fun refreshRootDetection() {
        viewModelScope.launch {
            _rootStatus.value = RootStatus.CHECKING
            val status = RootManager.detectRootStatus()
            _rootStatus.value = status
            if (status == RootStatus.NOT_DETECTED && styleSettings.value.rootEnabled) {
                settingsRepo.setRootEnabled(false)
            }
        }
    }

    fun requestSuperuserAccess() {
        viewModelScope.launch {
            _rootStatus.value = RootStatus.CHECKING
            val status = RootManager.requestRootAccess()
            _rootStatus.value = status
            when (status) {
                RootStatus.GRANTED -> {
                    settingsRepo.setRootEnabled(true)
                    emitMessage("Superuser (Root) access granted.")
                    refreshDirectory()
                }
                RootStatus.AVAILABLE_NOT_GRANTED -> {
                    settingsRepo.setRootEnabled(false)
                    emitMessage("Root binary found, but su permission was denied.")
                }
                RootStatus.NOT_DETECTED -> {
                    settingsRepo.setRootEnabled(false)
                    emitMessage("No root (su) binary detected on this device.")
                }
                RootStatus.CHECKING -> Unit
            }
        }
    }

    fun toggleRootMode(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                requestSuperuserAccess()
            } else {
                settingsRepo.setRootEnabled(false)
                emitMessage("Root mode disabled.")
                refreshDirectory()
            }
        }
    }

    private fun initFolderTree() {
        val extStorage = Environment.getExternalStorageDirectory()
        val roots = buildList {
            add(FolderTreeNode("ApexWorkspace", workspaceDir.absolutePath, depth = 0))
            if (extStorage.exists()) {
                add(FolderTreeNode("Internal Storage", extStorage.absolutePath, depth = 0))
                val dl = File(extStorage, "Download")
                if (dl.exists()) add(FolderTreeNode("Download", dl.absolutePath, depth = 0))
                val docs = File(extStorage, "Documents")
                if (docs.exists()) add(FolderTreeNode("Documents", docs.absolutePath, depth = 0))
            }
            add(FolderTreeNode("System Root (/)", "/", depth = 0))
        }
        _treeRoots.value = roots
    }

    fun toggleTreeNode(path: String) {
        viewModelScope.launch {
            _treeRoots.value = updateTreeNode(_treeRoots.value, path)
        }
    }

    private suspend fun updateTreeNode(
        nodes: List<FolderTreeNode>,
        targetPath: String
    ): List<FolderTreeNode> {
        return nodes.map { node ->
            if (node.path == targetPath) {
                if (node.isExpanded) {
                    node.copy(isExpanded = false)
                } else {
                    val children = if (node.isLoaded) node.children else {
                        FileOperations.loadChildDirectories(
                            node.path,
                            node.depth + 1,
                            styleSettings.value.showHiddenFiles
                        )
                    }
                    node.copy(isExpanded = true, isLoaded = true, children = children)
                }
            } else if (node.children.isNotEmpty()) {
                node.copy(children = updateTreeNode(node.children, targetPath))
            } else {
                node
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _activeTab.value = tab
        if (tab == MainTab.STUDIO && _installedApps.value.isEmpty()) {
            loadInstalledApps()
        }
    }

    fun closeEditor() {
        _activeEditor.value = ActiveEditor.None
        refreshDirectory()
    }

    fun openCodeEditor(filePath: String) {
        _activeEditor.value = ActiveEditor.TextCode(filePath)
    }

    fun openHexEditor(filePath: String) {
        _activeEditor.value = ActiveEditor.Hex(filePath)
    }

    fun openApkInspector(filePath: String) {
        _activeEditor.value = ActiveEditor.ApkInspector(filePath)
    }

    fun navigateTo(path: String) {
        val target = File(path)
        if (target.exists() && target.isDirectory) {
            _currentPath.value = target.absolutePath
            _selectedPaths.value = emptySet()
            _isSearchActive.value = false
            _searchQuery.value = ""
            refreshDirectory()
        } else if (styleSettings.value.rootEnabled && _rootStatus.value == RootStatus.GRANTED) {
            _currentPath.value = path
            _selectedPaths.value = emptySet()
            refreshDirectory()
        } else {
            emitMessage("Directory not accessible: $path")
        }
    }

    fun navigateUp(): Boolean {
        val current = File(_currentPath.value)
        val parent = current.parentFile ?: return false
        navigateTo(parent.absolutePath)
        return true
    }

    fun refreshDirectory() {
        viewModelScope.launch {
            _isLoadingFiles.value = true
            val settings = styleSettings.value
            val useRoot = settings.rootEnabled && _rootStatus.value == RootStatus.GRANTED
            val list = if (_isSearchActive.value && _searchQuery.value.isNotBlank()) {
                FileOperations.searchRecursive(_currentPath.value, _searchQuery.value, settings.showHiddenFiles)
            } else {
                FileOperations.listDirectory(
                    path = _currentPath.value,
                    showHidden = settings.showHiddenFiles,
                    sortField = _sortField.value,
                    ascending = _sortAscending.value,
                    useRootFallback = useRoot
                )
            }
            _files.value = list
            _storageSummary.value = FileOperations.getStorageSummary(_currentPath.value)
            _isLoadingFiles.value = false
        }
    }

    fun setSort(field: SortField) {
        if (_sortField.value == field) {
            _sortAscending.value = !_sortAscending.value
        } else {
            _sortField.value = field
            _sortAscending.value = true
        }
        refreshDirectory()
    }

    fun setSearch(query: String, active: Boolean) {
        _searchQuery.value = query
        _isSearchActive.value = active
        refreshDirectory()
    }

    fun toggleSelection(path: String) {
        val cur = _selectedPaths.value
        _selectedPaths.value = if (path in cur) cur - path else cur + path
    }

    fun selectAll() {
        _selectedPaths.value = _files.value.map { it.path }.toSet()
    }

    fun clearSelection() {
        _selectedPaths.value = emptySet()
    }

    /**
     * Windows Explorer-style Address / Command bar handler:
     * - If input starts with '/' and is a valid directory -> navigates there.
     * - If input is 'cmd' or 'terminal' or 'sh' -> opens Terminal right in current folder.
     * - Otherwise executes the command directly in Terminal scoped to currentPath!
     */
    fun submitAddressOrCommand(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return

        if (trimmed.equals("cmd", true) || trimmed.equals("terminal", true) || trimmed.equals("sh", true)) {
            openTerminalInDirectory(_currentPath.value)
            return
        }

        if (trimmed.startsWith("/")) {
            val f = File(trimmed)
            if (f.exists() && f.isDirectory) {
                navigateTo(f.absolutePath)
                return
            } else if (f.exists() && f.isFile) {
                openCodeEditor(f.absolutePath)
                return
            }
        }

        // Launch terminal in current folder and run the command directly
        _terminalDir.value = _currentPath.value
        _activeTab.value = MainTab.TERMINAL
        runTerminalCommand(trimmed)
    }

    fun openTerminalInDirectory(dirPath: String) {
        _terminalDir.value = dirPath
        _activeTab.value = MainTab.TERMINAL
        emitMessage("Terminal working directory -> $dirPath")
    }

    fun runPythonFileInTerminal(filePath: String) {
        val file = File(filePath)
        _terminalDir.value = file.parent ?: _currentPath.value
        _activeTab.value = MainTab.TERMINAL
        runTerminalCommand("python \"${file.name}\"")
    }

    fun runTerminalCommand(rawCommand: String) {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            _isTerminalBusy.value = true
            _terminalHistory.value = (_terminalHistory.value + trimmed).takeLast(50)
            val useRoot = styleSettings.value.rootEnabled && _rootStatus.value == RootStatus.GRANTED
            val outcome = TerminalEngine.execute(trimmed, _terminalDir.value, useRoot)
            _terminalDir.value = outcome.newWorkingDir
            if (outcome.clearRequested) {
                _terminalLines.value = TerminalEngine.welcomeBanner(outcome.newWorkingDir, useRoot)
            } else {
                _terminalLines.value = (_terminalLines.value + outcome.lines).takeLast(400)
            }
            _isTerminalBusy.value = false
            refreshDirectory()
        }
    }

    fun clearTerminal() {
        val useRoot = styleSettings.value.rootEnabled && _rootStatus.value == RootStatus.GRANTED
        _terminalLines.value = TerminalEngine.welcomeBanner(_terminalDir.value, useRoot)
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            val useRoot = styleSettings.value.rootEnabled && _rootStatus.value == RootStatus.GRANTED
            FileOperations.createFolder(_currentPath.value, name, useRoot)
                .onSuccess {
                    emitMessage("Created folder: ${it.name}")
                    refreshDirectory()
                }
                .onFailure { emitMessage(it.message ?: "Failed to create folder") }
        }
    }

    fun createFile(name: String, templateContent: String = "") {
        viewModelScope.launch {
            val useRoot = styleSettings.value.rootEnabled && _rootStatus.value == RootStatus.GRANTED
            FileOperations.createFile(_currentPath.value, name, templateContent, useRoot)
                .onSuccess {
                    emitMessage("Created file: ${it.name}")
                    refreshDirectory()
                }
                .onFailure { emitMessage(it.message ?: "Failed to create file") }
        }
    }

    fun renameItem(path: String, newName: String) {
        viewModelScope.launch {
            val useRoot = styleSettings.value.rootEnabled && _rootStatus.value == RootStatus.GRANTED
            FileOperations.renameFile(path, newName, useRoot)
                .onSuccess {
                    emitMessage("Renamed to ${it.name}")
                    refreshDirectory()
                }
                .onFailure { emitMessage(it.message ?: "Rename failed") }
        }
    }

    fun deleteItems(paths: List<String>) {
        viewModelScope.launch {
            val useRoot = styleSettings.value.rootEnabled && _rootStatus.value == RootStatus.GRANTED
            FileOperations.deletePaths(paths, useRoot)
                .onSuccess { count ->
                    emitMessage("Deleted $count item(s)")
                    _selectedPaths.value = emptySet()
                    refreshDirectory()
                }
                .onFailure { emitMessage(it.message ?: "Delete failed") }
        }
    }

    fun setClipboard(paths: List<String>, mode: ClipboardMode) {
        if (paths.isEmpty()) return
        _clipboard.value = FileClipboard(paths, mode)
        _selectedPaths.value = emptySet()
        val verb = if (mode == ClipboardMode.COPY) "Copied" else "Cut"
        emitMessage("$verb ${paths.size} item(s). Navigate to destination and Paste.")
    }

    fun clearClipboard() {
        _clipboard.value = null
    }

    fun pasteClipboard() {
        val cb = _clipboard.value ?: return
        viewModelScope.launch {
            val useRoot = styleSettings.value.rootEnabled && _rootStatus.value == RootStatus.GRANTED
            FileOperations.copyOrMove(cb.paths, _currentPath.value, cb.mode == ClipboardMode.CUT, useRoot)
                .onSuccess { count ->
                    emitMessage("Pasted $count item(s)")
                    if (cb.mode == ClipboardMode.CUT) _clipboard.value = null
                    refreshDirectory()
                }
                .onFailure { emitMessage(it.message ?: "Paste failed") }
        }
    }

    fun zipItems(paths: List<String>, archiveName: String) {
        viewModelScope.launch {
            val finalName = if (archiveName.endsWith(".zip", true)) archiveName else "$archiveName.zip"
            val outPath = File(_currentPath.value, finalName).absolutePath
            FileOperations.zipPaths(paths, outPath)
                .onSuccess {
                    emitMessage("Created archive: ${it.name}")
                    _selectedPaths.value = emptySet()
                    refreshDirectory()
                }
                .onFailure { emitMessage(it.message ?: "Archive creation failed") }
        }
    }

    fun extractArchive(archivePath: String) {
        viewModelScope.launch {
            val archive = File(archivePath)
            val dest = File(archive.parentFile, "${archive.nameWithoutExtension}_extracted").absolutePath
            FileOperations.extractArchive(archivePath, dest)
                .onSuccess { count ->
                    emitMessage("Extracted $count files to ${File(dest).name}")
                    refreshDirectory()
                }
                .onFailure { emitMessage(it.message ?: "Extraction failed") }
        }
    }

    fun quickSignApk(apkPath: String) {
        viewModelScope.launch {
            val src = File(apkPath)
            val out = File(src.parentFile, "${src.nameWithoutExtension}_signed.apk")
            ApkSignerEngine.signApk(src.absolutePath, out.absolutePath, signerCommonName = "ApexMods")
                .onSuccess {
                    emitMessage("Signed APK saved: ${out.name}")
                    refreshDirectory()
                }
                .onFailure { emitMessage("Signing failed: ${it.message}") }
        }
    }

    fun quickConvertBundleToApk(bundlePath: String) {
        viewModelScope.launch {
            val src = File(bundlePath)
            val out = File(src.parentFile, "${src.nameWithoutExtension}_converted.apk")
            ApkToolsEngine.convertBundleToApk(src.absolutePath, out.absolutePath)
                .onSuccess {
                    emitMessage("Converted to signed APK: ${out.name}")
                    refreshDirectory()
                }
                .onFailure { emitMessage("Conversion failed: ${it.message}") }
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            _installedApps.value = FileOperations.listInstalledApps(getApplication())
        }
    }

    fun exportInstalledApk(app: InstalledAppItem) {
        viewModelScope.launch {
            val destDir = File(workspaceDir, "Builds").apply { mkdirs() }
            val safe = app.packageName.replace('.', '_')
            val outFile = File(destDir, "${safe}_${app.versionName}.apk")
            FileOperations.copyOrMove(
                sourcePaths = listOf(app.sourceApkPath),
                targetDir = destDir.absolutePath,
                move = false,
                useRoot = styleSettings.value.rootEnabled && _rootStatus.value == RootStatus.GRANTED
            ).onSuccess {
                val copied = File(destDir, File(app.sourceApkPath).name)
                if (copied.exists() && copied.absolutePath != outFile.absolutePath) {
                    copied.renameTo(outFile)
                }
                emitMessage("Exported APK -> Builds/${outFile.name}")
                refreshDirectory()
            }.onFailure {
                emitMessage("Export failed: ${it.message}")
            }
        }
    }

    // Style & Settings Updaters
    fun setThemePreset(preset: AppThemePreset) {
        viewModelScope.launch { settingsRepo.updateThemePreset(preset) }
    }

    fun setFlowingGradient(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setFlowingGradient(enabled) }
    }

    fun setCustomColors(primary: Long, secondary: Long, darkBase: Boolean) {
        viewModelScope.launch { settingsRepo.setCustomColors(primary, secondary, darkBase) }
    }

    fun setShowHidden(show: Boolean) {
        viewModelScope.launch { settingsRepo.setShowHidden(show) }
    }

    fun setGridView(grid: Boolean) {
        viewModelScope.launch { settingsRepo.setGridView(grid) }
    }

    fun setTerminalFontSize(size: Int) {
        viewModelScope.launch { settingsRepo.setTerminalFontSize(size) }
    }

    fun setEditorFontSize(size: Int) {
        viewModelScope.launch { settingsRepo.setEditorFontSize(size) }
    }
}
