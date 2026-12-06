package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ActiveEditor
import com.example.model.MainTab
import com.example.ui.viewmodel.ApexViewModel
import kotlinx.coroutines.launch

@Composable
fun MainShell(
    viewModel: ApexViewModel,
    onRequestAllFilesAccess: () -> Unit
) {
    val activeTab by viewModel.activeTab.collectAsState()
    val activeEditor by viewModel.activeEditor.collectAsState()
    val currentPath by viewModel.currentPath.collectAsState()
    val treeRoots by viewModel.treeRoots.collectAsState()
    val storageSummary by viewModel.storageSummary.collectAsState()
    val rootStatus by viewModel.rootStatus.collectAsState()
    val settings by viewModel.styleSettings.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 840.dp

            if (isExpanded) {
                // Adaptive Expanded Layout: NavigationRail + Permanent Folder Tree Sidebar + Main Content
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            MainTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = { Icon(tabIcon(tab, selected), contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_tab_${tab.name}")
                                )
                            }
                        }

                        if (activeTab == MainTab.FILES) {
                            FolderTreeSidebarContent(
                                currentPath = currentPath,
                                treeRoots = treeRoots,
                                storageSummary = storageSummary,
                                rootStatus = rootStatus,
                                rootEnabled = settings.rootEnabled,
                                workspacePath = viewModel.workspaceDir.absolutePath,
                                onSelectPath = { viewModel.navigateTo(it) },
                                onToggleNode = { viewModel.toggleTreeNode(it) },
                                onOpenTerminalHere = { viewModel.openTerminalInDirectory(it) },
                                modifier = Modifier.width(260.dp)
                            )
                            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            TabContent(
                                activeTab = activeTab,
                                viewModel = viewModel,
                                showDrawerButton = false,
                                onOpenDrawer = {},
                                onRequestAllFilesAccess = onRequestAllFilesAccess
                            )
                        }
                    }
                }
            } else {
                // Compact / Handheld Layout: Modal Folder Tree Drawer + Bottom NavigationBar
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = activeEditor is ActiveEditor.None,
                    drawerContent = {
                        ModalDrawerSheet(
                            modifier = Modifier.width(300.dp),
                            drawerContainerColor = MaterialTheme.colorScheme.surface
                        ) {
                            FolderTreeSidebarContent(
                                currentPath = currentPath,
                                treeRoots = treeRoots,
                                storageSummary = storageSummary,
                                rootStatus = rootStatus,
                                rootEnabled = settings.rootEnabled,
                                workspacePath = viewModel.workspaceDir.absolutePath,
                                onSelectPath = { path ->
                                    viewModel.navigateTo(path)
                                    viewModel.selectTab(MainTab.FILES)
                                    scope.launch { drawerState.close() }
                                },
                                onToggleNode = { viewModel.toggleTreeNode(it) },
                                onOpenTerminalHere = { path ->
                                    viewModel.openTerminalInDirectory(path)
                                    scope.launch { drawerState.close() }
                                }
                            )
                        }
                    }
                ) {
                    Scaffold(
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                MainTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(tab) },
                                        icon = { Icon(tabIcon(tab, selected), contentDescription = tab.label) },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag("nav_tab_${tab.name}")
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        TabContent(
                            activeTab = activeTab,
                            viewModel = viewModel,
                            showDrawerButton = true,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onRequestAllFilesAccess = onRequestAllFilesAccess,
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }
            }
        }

        // Fullscreen Editor / Inspector Overlays (with BackHandler inside each)
        when (val editor = activeEditor) {
            is ActiveEditor.None -> Unit
            is ActiveEditor.TextCode -> {
                CodeEditorScreen(
                    filePath = editor.filePath,
                    viewModel = viewModel,
                    onClose = { viewModel.closeEditor() },
                    onSwitchToHex = { viewModel.openHexEditor(it) }
                )
            }
            is ActiveEditor.Hex -> {
                HexEditorScreen(
                    filePath = editor.filePath,
                    viewModel = viewModel,
                    onClose = { viewModel.closeEditor() }
                )
            }
            is ActiveEditor.ApkInspector -> {
                ApkInspectorScreen(
                    apkPath = editor.filePath,
                    viewModel = viewModel,
                    onClose = { viewModel.closeEditor() },
                    onOpenCode = { viewModel.openCodeEditor(it) },
                    onOpenHex = { viewModel.openHexEditor(it) }
                )
            }
        }
    }
}

@Composable
private fun TabContent(
    activeTab: MainTab,
    viewModel: ApexViewModel,
    showDrawerButton: Boolean,
    onOpenDrawer: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (activeTab) {
        MainTab.FILES -> FileExplorerScreen(
            viewModel = viewModel,
            showDrawerButton = showDrawerButton,
            onOpenDrawer = onOpenDrawer,
            onRequestAllFilesAccess = onRequestAllFilesAccess,
            modifier = modifier
        )
        MainTab.TERMINAL -> TerminalScreen(
            viewModel = viewModel,
            modifier = modifier
        )
        MainTab.STUDIO -> ApkNdkStudioScreen(
            viewModel = viewModel,
            modifier = modifier
        )
        MainTab.SETTINGS -> SettingsScreen(
            viewModel = viewModel,
            onRequestAllFilesAccess = onRequestAllFilesAccess,
            modifier = modifier
        )
    }
}

private fun tabIcon(tab: MainTab, selected: Boolean) = when (tab) {
    MainTab.FILES -> if (selected) Icons.Filled.Folder else Icons.Outlined.Folder
    MainTab.TERMINAL -> if (selected) Icons.Filled.Terminal else Icons.Outlined.Terminal
    MainTab.STUDIO -> if (selected) Icons.Filled.Build else Icons.Outlined.Build
    MainTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
}
