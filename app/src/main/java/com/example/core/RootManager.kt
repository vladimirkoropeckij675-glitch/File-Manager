package com.example.core

import com.example.model.FileItem
import com.example.model.RootStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
) {
    val isSuccess: Boolean get() = exitCode == 0
}

object RootManager {

    private val suCandidatePaths = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/data/local/su",
        "/data/local/bin/su",
        "/data/local/xbin/su",
        "/vendor/bin/su",
        "/magisk/.core/bin/su"
    )

    fun findSuBinary(): String? {
        return suCandidatePaths.firstOrNull { path ->
            runCatching { File(path).exists() }.getOrDefault(false)
        }
    }

    suspend fun detectRootStatus(): RootStatus = withContext(Dispatchers.IO) {
        val suPath = findSuBinary()
        if (suPath == null) {
            // Also try `which su`
            val whichRes = execShell("which su", workingDir = "/", asRoot = false, timeoutSec = 3)
            if (!whichRes.isSuccess || whichRes.stdout.isBlank()) {
                return@withContext RootStatus.NOT_DETECTED
            }
        }
        return@withContext RootStatus.AVAILABLE_NOT_GRANTED
    }

    suspend fun requestRootAccess(): RootStatus = withContext(Dispatchers.IO) {
        val result = execShell("id", workingDir = "/", asRoot = true, timeoutSec = 10)
        if (result.isSuccess && result.stdout.contains("uid=0")) {
            RootStatus.GRANTED
        } else if (findSuBinary() != null) {
            RootStatus.AVAILABLE_NOT_GRANTED
        } else {
            RootStatus.NOT_DETECTED
        }
    }

    suspend fun execShell(
        command: String,
        workingDir: String,
        asRoot: Boolean = false,
        timeoutSec: Long = 20
    ): ShellResult = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(workingDir).takeIf { it.exists() && it.isDirectory } ?: File("/")
            val cmdList = if (asRoot) {
                listOf("su", "-c", "cd ${shellQuote(dir.absolutePath)} && $command")
            } else {
                listOf("/system/bin/sh", "-c", command)
            }
            val pb = ProcessBuilder(cmdList)
            if (!asRoot) {
                pb.directory(dir)
            }
            val process = pb.start()
            val outBuilder = StringBuilder()
            val errBuilder = StringBuilder()

            val outThread = Thread {
                BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        outBuilder.append(line).append('\n')
                    }
                }
            }
            val errThread = Thread {
                BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        errBuilder.append(line).append('\n')
                    }
                }
            }
            outThread.start()
            errThread.start()

            val finished = process.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return@withContext ShellResult(
                    exitCode = 124,
                    stdout = outBuilder.toString().trimEnd(),
                    stderr = "Command timed out after ${timeoutSec}s"
                )
            }
            outThread.join(1000)
            errThread.join(1000)

            ShellResult(
                exitCode = process.exitValue(),
                stdout = outBuilder.toString().trimEnd(),
                stderr = errBuilder.toString().trimEnd()
            )
        }.getOrElse { ex ->
            ShellResult(
                exitCode = 1,
                stdout = "",
                stderr = ex.message ?: "Execution failed"
            )
        }
    }

    suspend fun listDirectoryAsRoot(path: String, showHidden: Boolean): List<FileItem> =
        withContext(Dispatchers.IO) {
            val flags = if (showHidden) "-la" else "-l"
            val res = execShell("ls $flags ${shellQuote(path)}", workingDir = "/", asRoot = true)
            if (!res.isSuccess || res.stdout.isBlank()) return@withContext emptyList()

            val base = if (path.endsWith("/")) path else "$path/"
            res.stdout.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("total ") }
                .mapNotNull { line ->
                    val parts = line.split(Regex("\\s+"), limit = 8)
                    if (parts.size < 8) return@mapNotNull null
                    val perms = parts[0]
                    val size = parts[4].toLongOrNull() ?: 0L
                    var name = parts[7]
                    if (perms.startsWith("l") && name.contains(" -> ")) {
                        name = name.substringBefore(" -> ")
                    }
                    if (name == "." || name == "..") return@mapNotNull null
                    val isDir = perms.startsWith("d")
                    FileItem(
                        name = name,
                        path = "$base$name",
                        isDirectory = isDir,
                        sizeBytes = size,
                        lastModified = System.currentTimeMillis(),
                        permissions = perms,
                        canRead = true,
                        canWrite = true,
                        isHidden = name.startsWith("."),
                        isRootEntry = true
                    )
                }
                .toList()
        }

    suspend fun chmod(path: String, octalMode: String, asRoot: Boolean): ShellResult {
        return execShell("chmod $octalMode ${shellQuote(path)}", workingDir = "/", asRoot = asRoot)
    }

    fun shellQuote(raw: String): String {
        return "'" + raw.replace("'", "'\"'\"'") + "'"
    }
}
