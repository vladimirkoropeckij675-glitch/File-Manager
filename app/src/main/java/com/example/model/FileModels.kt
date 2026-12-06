package com.example.model

import androidx.compose.ui.graphics.Color

enum class AppThemePreset(val displayName: String, val subtitle: String) {
    NEON("Neon Cyber", "Electric cyan & magenta on deep obsidian"),
    RED_BLACK("Crimson Dark", "Aggressive crimson red & pitch black"),
    WHITE_RED("Crimson Light", "Crisp white surface & sharp red accents"),
    CUSTOM("Custom Studio", "Pick your own primary, secondary & base")
}

data class StyleSettings(
    val themePreset: AppThemePreset = AppThemePreset.NEON,
    val flowingGradientEnabled: Boolean = true,
    val customPrimaryHex: Long = 0xFF00F0FF,
    val customSecondaryHex: Long = 0xFFFF007F,
    val customDarkBase: Boolean = true,
    val showHiddenFiles: Boolean = true,
    val rootEnabled: Boolean = false,
    val terminalFontSizeSp: Int = 13,
    val editorFontSizeSp: Int = 13,
    val isGridView: Boolean = false
)

enum class RootStatus {
    CHECKING,
    NOT_DETECTED,
    AVAILABLE_NOT_GRANTED,
    GRANTED
}

enum class SortField(val label: String) {
    NAME("Name"),
    SIZE("Size"),
    DATE("Modified"),
    TYPE("Type")
}

data class FileItem(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val permissions: String,
    val canRead: Boolean,
    val canWrite: Boolean,
    val isHidden: Boolean,
    val childCount: Int = 0,
    val isRootEntry: Boolean = false
) {
    val extension: String
        get() = if (isDirectory) "" else name.substringAfterLast('.', "").lowercase()
}

enum class ClipboardMode {
    COPY, CUT
}

data class FileClipboard(
    val paths: List<String>,
    val mode: ClipboardMode
)

data class FolderTreeNode(
    val name: String,
    val path: String,
    val depth: Int,
    val isExpanded: Boolean = false,
    val children: List<FolderTreeNode> = emptyList(),
    val isLoaded: Boolean = false
)

enum class MainTab(val label: String) {
    FILES("Files"),
    TERMINAL("Terminal"),
    STUDIO("APK & NDK"),
    SETTINGS("Settings")
}

sealed interface ActiveEditor {
    data object None : ActiveEditor
    data class TextCode(val filePath: String) : ActiveEditor
    data class Hex(val filePath: String) : ActiveEditor
    data class ApkInspector(val filePath: String) : ActiveEditor
}

data class TerminalLine(
    val id: Long,
    val text: String,
    val kind: TerminalLineKind = TerminalLineKind.STDOUT
)

enum class TerminalLineKind {
    COMMAND,
    STDOUT,
    STDERR,
    SYSTEM,
    SUCCESS,
    ACCENT
}

data class ApkEntryItem(
    val name: String,
    val compressedSize: Long,
    val uncompressedSize: Long,
    val isDirectory: Boolean
)

data class DexSummary(
    val entryName: String,
    val magic: String,
    val fileSize: Int,
    val stringCount: Int,
    val typeCount: Int,
    val methodCount: Int,
    val classCount: Int,
    val sampleStrings: List<String>
)

data class ApkInspectionReport(
    val filePath: String,
    val fileName: String,
    val fileSize: Long,
    val packageName: String,
    val versionName: String,
    val versionCode: String,
    val minSdk: String,
    val targetSdk: String,
    val permissions: List<String>,
    val manifestXml: String,
    val entries: List<ApkEntryItem>,
    val dexSummaries: List<DexSummary>,
    val nativeAbis: List<String>,
    val isSigned: Boolean,
    val signatureFiles: List<String>
)

data class InstalledAppItem(
    val label: String,
    val packageName: String,
    val versionName: String,
    val sourceApkPath: String,
    val apkSizeBytes: Long,
    val isSystem: Boolean
)

data class CustomColorSwatch(
    val name: String,
    val colorLong: Long
) {
    val color: Color get() = Color(colorLong)
}
