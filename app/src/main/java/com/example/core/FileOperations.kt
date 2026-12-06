package com.example.core

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Environment
import android.os.StatFs
import com.example.model.FileItem
import com.example.model.FolderTreeNode
import com.example.model.InstalledAppItem
import com.example.model.SortField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class StorageSummary(
    val totalBytes: Long,
    val freeBytes: Long,
    val usedBytes: Long
) {
    val usedFraction: Float
        get() = if (totalBytes > 0) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class FileHashes(
    val md5: String,
    val sha1: String,
    val sha256: String
)

object FileOperations {

    suspend fun listDirectory(
        path: String,
        showHidden: Boolean,
        sortField: SortField,
        ascending: Boolean,
        useRootFallback: Boolean
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val dir = File(path)
        val rawFiles = dir.listFiles()

        val items = if (rawFiles != null) {
            rawFiles
                .filter { showHidden || !it.name.startsWith(".") }
                .map { file ->
                    val perms = buildString {
                        append(if (file.isDirectory) 'd' else '-')
                        append(if (file.canRead()) 'r' else '-')
                        append(if (file.canWrite()) 'w' else '-')
                        append(if (file.canExecute()) 'x' else '-')
                    }
                    FileItem(
                        name = file.name,
                        path = file.absolutePath,
                        isDirectory = file.isDirectory,
                        sizeBytes = if (file.isDirectory) 0L else file.length(),
                        lastModified = file.lastModified(),
                        permissions = perms,
                        canRead = file.canRead(),
                        canWrite = file.canWrite(),
                        isHidden = file.isHidden || file.name.startsWith("."),
                        childCount = if (file.isDirectory) {
                            runCatching { file.list()?.size ?: 0 }.getOrDefault(0)
                        } else 0
                    )
                }
        } else if (useRootFallback) {
            RootManager.listDirectoryAsRoot(path, showHidden)
        } else {
            emptyList()
        }

        sortItems(items, sortField, ascending)
    }

    fun sortItems(items: List<FileItem>, field: SortField, ascending: Boolean): List<FileItem> {
        val comparator = when (field) {
            SortField.NAME -> compareBy<FileItem> { it.name.lowercase(Locale.US) }
            SortField.SIZE -> compareBy<FileItem> { it.sizeBytes }
            SortField.DATE -> compareBy<FileItem> { it.lastModified }
            SortField.TYPE -> compareBy<FileItem> { it.extension }.thenBy { it.name.lowercase(Locale.US) }
        }
        val dirs = items.filter { it.isDirectory }
        val files = items.filter { !it.isDirectory }
        val sortedDirs = if (ascending) dirs.sortedWith(comparator) else dirs.sortedWith(comparator.reversed())
        val sortedFiles = if (ascending) files.sortedWith(comparator) else files.sortedWith(comparator.reversed())
        return sortedDirs + sortedFiles
    }

    suspend fun loadChildDirectories(
        parentPath: String,
        depth: Int,
        showHidden: Boolean
    ): List<FolderTreeNode> = withContext(Dispatchers.IO) {
        val dir = File(parentPath)
        val children = dir.listFiles()
            ?.filter { it.isDirectory && (showHidden || !it.name.startsWith(".")) }
            ?.sortedBy { it.name.lowercase(Locale.US) }
            ?.take(60)
            ?: emptyList()
        children.map {
            FolderTreeNode(
                name = it.name,
                path = it.absolutePath,
                depth = depth,
                isExpanded = false,
                isLoaded = false
            )
        }
    }

    suspend fun createFolder(parentPath: String, name: String, useRoot: Boolean): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val target = File(parentPath, name.trim())
                if (target.exists()) error("Already exists: ${target.name}")
                if (!target.mkdirs()) {
                    if (useRoot) {
                        val res = RootManager.execShell(
                            "mkdir -p ${RootManager.shellQuote(target.absolutePath)}",
                            parentPath,
                            asRoot = true
                        )
                        if (!res.isSuccess) error(res.stderr.ifBlank { "Failed to create folder as root" })
                    } else {
                        error("Cannot create folder in $parentPath")
                    }
                }
                target
            }
        }

    suspend fun createFile(
        parentPath: String,
        name: String,
        initialContent: String = "",
        useRoot: Boolean = false
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val target = File(parentPath, name.trim())
            if (target.exists()) error("Already exists: ${target.name}")
            if (!target.createNewFile()) {
                if (useRoot) {
                    val res = RootManager.execShell(
                        "touch ${RootManager.shellQuote(target.absolutePath)}",
                        parentPath,
                        asRoot = true
                    )
                    if (!res.isSuccess) error(res.stderr.ifBlank { "Root touch failed" })
                } else {
                    error("Cannot create file in $parentPath")
                }
            }
            if (initialContent.isNotEmpty()) {
                target.writeText(initialContent)
            }
            target
        }
    }

    suspend fun renameFile(path: String, newName: String, useRoot: Boolean): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val src = File(path)
                val dst = File(src.parentFile, newName.trim())
                if (dst.exists()) error("Target already exists: ${dst.name}")
                if (!src.renameTo(dst)) {
                    if (useRoot) {
                        val res = RootManager.execShell(
                            "mv ${RootManager.shellQuote(src.absolutePath)} ${RootManager.shellQuote(dst.absolutePath)}",
                            src.parent ?: "/",
                            asRoot = true
                        )
                        if (!res.isSuccess) error(res.stderr.ifBlank { "Root rename failed" })
                    } else {
                        error("Rename failed for ${src.name}")
                    }
                }
                dst
            }
        }

    suspend fun deletePaths(paths: List<String>, useRoot: Boolean): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                var count = 0
                for (path in paths) {
                    val f = File(path)
                    val deleted = if (f.exists()) f.deleteRecursively() else false
                    if (deleted) {
                        count++
                    } else if (useRoot) {
                        val res = RootManager.execShell(
                            "rm -rf ${RootManager.shellQuote(path)}",
                            "/",
                            asRoot = true
                        )
                        if (res.isSuccess) count++
                    }
                }
                count
            }
        }

    suspend fun copyOrMove(
        sourcePaths: List<String>,
        targetDir: String,
        move: Boolean,
        useRoot: Boolean
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val destFolder = File(targetDir)
            if (!destFolder.exists()) destFolder.mkdirs()
            var count = 0
            for (srcPath in sourcePaths) {
                val src = File(srcPath)
                if (!src.exists()) continue
                var dst = File(destFolder, src.name)
                if (dst.absolutePath == src.absolutePath) {
                    dst = uniqueTarget(destFolder, src.name)
                }
                val ok = runCatching {
                    if (move && src.renameTo(dst)) {
                        true
                    } else {
                        src.copyRecursively(dst, overwrite = true)
                        if (move) src.deleteRecursively()
                        true
                    }
                }.getOrDefault(false)

                if (ok) {
                    count++
                } else if (useRoot) {
                    val cmd = if (move) "mv" else "cp -r"
                    val res = RootManager.execShell(
                        "$cmd ${RootManager.shellQuote(src.absolutePath)} ${RootManager.shellQuote(dst.absolutePath)}",
                        targetDir,
                        asRoot = true
                    )
                    if (res.isSuccess) count++
                }
            }
            count
        }
    }

    private fun uniqueTarget(dir: File, originalName: String): File {
        val dot = originalName.lastIndexOf('.')
        val base = if (dot > 0) originalName.substring(0, dot) else originalName
        val ext = if (dot > 0) originalName.substring(dot) else ""
        var i = 1
        var candidate = File(dir, "${base}_copy$ext")
        while (candidate.exists()) {
            i++
            candidate = File(dir, "${base}_copy$i$ext")
        }
        return candidate
    }

    suspend fun searchRecursive(
        rootDir: String,
        query: String,
        showHidden: Boolean,
        maxResults: Int = 150
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return@withContext emptyList()
        val results = mutableListOf<FileItem>()
        val stack = ArrayDeque<File>()
        stack.add(File(rootDir))
        while (stack.isNotEmpty() && results.size < maxResults) {
            val current = stack.removeFirst()
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (!showHidden && child.name.startsWith(".")) continue
                if (child.name.lowercase(Locale.US).contains(q)) {
                    results.add(
                        FileItem(
                            name = child.name,
                            path = child.absolutePath,
                            isDirectory = child.isDirectory,
                            sizeBytes = if (child.isDirectory) 0L else child.length(),
                            lastModified = child.lastModified(),
                            permissions = if (child.isDirectory) "drwx" else "-rw-",
                            canRead = child.canRead(),
                            canWrite = child.canWrite(),
                            isHidden = child.name.startsWith(".")
                        )
                    )
                    if (results.size >= maxResults) break
                }
                if (child.isDirectory) {
                    stack.addLast(child)
                }
            }
        }
        results
    }

    suspend fun zipPaths(sourcePaths: List<String>, outputZipPath: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val outFile = File(outputZipPath)
                outFile.parentFile?.mkdirs()
                ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
                    for (path in sourcePaths) {
                        val file = File(path)
                        if (file.exists()) {
                            addFileToZip(file, file.name, zos)
                        }
                    }
                }
                outFile
            }
        }

    private fun addFileToZip(file: File, entryName: String, zos: ZipOutputStream) {
        if (file.isDirectory) {
            val dirEntry = if (entryName.endsWith("/")) entryName else "$entryName/"
            zos.putNextEntry(ZipEntry(dirEntry))
            zos.closeEntry()
            file.listFiles()?.forEach { child ->
                addFileToZip(child, "$dirEntry${child.name}", zos)
            }
        } else {
            zos.putNextEntry(ZipEntry(entryName))
            BufferedInputStream(FileInputStream(file)).use { bis ->
                bis.copyTo(zos, 16 * 1024)
            }
            zos.closeEntry()
        }
    }

    suspend fun extractArchive(archivePath: String, destinationDir: String): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val destRoot = File(destinationDir).apply { mkdirs() }
                val destCanonical = destRoot.canonicalPath
                var count = 0
                ZipInputStream(BufferedInputStream(FileInputStream(archivePath))).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val outFile = File(destRoot, entry.name)
                        if (!outFile.canonicalPath.startsWith(destCanonical)) {
                            error("Blocked unsafe archive entry: ${entry.name}")
                        }
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                                zis.copyTo(bos, 16 * 1024)
                            }
                            count++
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                count
            }
        }

    suspend fun computeHashes(filePath: String): Result<FileHashes> = withContext(Dispatchers.IO) {
        runCatching {
            val md5 = MessageDigest.getInstance("MD5")
            val sha1 = MessageDigest.getInstance("SHA-1")
            val sha256 = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(16 * 1024)
            FileInputStream(filePath).use { fis ->
                var read: Int
                while (fis.read(buffer).also { read = it } != -1) {
                    md5.update(buffer, 0, read)
                    sha1.update(buffer, 0, read)
                    sha256.update(buffer, 0, read)
                }
            }
            FileHashes(
                md5 = md5.digest().toHexString(),
                sha1 = sha1.digest().toHexString(),
                sha256 = sha256.digest().toHexString()
            )
        }
    }

    fun getStorageSummary(path: String): StorageSummary {
        return runCatching {
            val stat = StatFs(path)
            val total = stat.totalBytes
            val free = stat.availableBytes
            StorageSummary(totalBytes = total, freeBytes = free, usedBytes = (total - free).coerceAtLeast(0L))
        }.getOrElse {
            val stat = StatFs(Environment.getDataDirectory().absolutePath)
            val total = stat.totalBytes
            val free = stat.availableBytes
            StorageSummary(totalBytes = total, freeBytes = free, usedBytes = (total - free).coerceAtLeast(0L))
        }
    }

    suspend fun listInstalledApps(context: Context): List<InstalledAppItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                val packages = pm.getInstalledPackages(0)
                packages.mapNotNull { pkg ->
                    val appInfo = pkg.applicationInfo ?: return@mapNotNull null
                    val sourceDir = appInfo.sourceDir ?: return@mapNotNull null
                    val apkFile = File(sourceDir)
                    val label = runCatching { pm.getApplicationLabel(appInfo).toString() }
                        .getOrDefault(pkg.packageName)
                    val isSys = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    InstalledAppItem(
                        label = label,
                        packageName = pkg.packageName,
                        versionName = pkg.versionName ?: "1.0",
                        sourceApkPath = sourceDir,
                        apkSizeBytes = if (apkFile.exists()) apkFile.length() else 0L,
                        isSystem = isSys
                    )
                }.sortedWith(compareBy<InstalledAppItem> { it.isSystem }.thenBy { it.label.lowercase(Locale.US) })
            }.getOrDefault(emptyList())
        }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatDate(millis: Long): String {
        if (millis <= 0L) return "--"
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return sdf.format(Date(millis))
    }

    private fun ByteArray.toHexString(): String =
        joinToString("") { "%02x".format(it) }
}
