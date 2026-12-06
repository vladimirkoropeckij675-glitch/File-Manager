package com.example.core

import com.example.model.TerminalLine
import com.example.model.TerminalLineKind
import java.io.File

data class TerminalCommandOutcome(
    val newWorkingDir: String,
    val lines: List<TerminalLine>,
    val clearRequested: Boolean = false
)

/**
 * Interactive Terminal Engine integrating real Android shell (/system/bin/sh & su),
 * built-in ApexPython 3 engine, Android NDK builder, APK builder, APK signer, and APKS/XAPK converter.
 */
object TerminalEngine {

    private var lineIdCounter = 1L
    private fun nextLine(text: String, kind: TerminalLineKind = TerminalLineKind.STDOUT): TerminalLine =
        TerminalLine(id = lineIdCounter++, text = text, kind = kind)

    fun welcomeBanner(workingDir: String, isRoot: Boolean): List<TerminalLine> = listOf(
        nextLine("╔══════════════════════════════════════════════════╗", TerminalLineKind.ACCENT),
        nextLine("║  ApexFiles Terminal & Dev Shell  •  by ApexMods  ║", TerminalLineKind.ACCENT),
        nextLine("╚══════════════════════════════════════════════════╝", TerminalLineKind.ACCENT),
        nextLine("Built-in tools: python, ndk-info, ndk-build, apk-build, apk-sign, apks2apk, apk-info", TerminalLineKind.SYSTEM),
        nextLine("Mode: ${if (isRoot) "SUPERUSER (ROOT #)" else "USER SHELL ($)"}  |  CWD: $workingDir", TerminalLineKind.SYSTEM),
        nextLine("Type 'help' for all commands.", TerminalLineKind.SYSTEM)
    )

    suspend fun execute(
        rawCommand: String,
        workingDir: String,
        useRoot: Boolean
    ): TerminalCommandOutcome {
        val cmd = rawCommand.trim()
        val promptPrefix = if (useRoot) "root@apex:$workingDir# " else "apex:$workingDir$ "
        val outLines = mutableListOf(nextLine("$promptPrefix$cmd", TerminalLineKind.COMMAND))

        if (cmd.isEmpty()) {
            return TerminalCommandOutcome(workingDir, emptyList())
        }

        val tokens = tokenizeCommand(cmd)
        val bin = tokens.firstOrNull().orEmpty()
        val args = tokens.drop(1)

        when (bin) {
            "clear", "cls" -> {
                return TerminalCommandOutcome(workingDir, emptyList(), clearRequested = true)
            }
            "help" -> {
                outLines.add(nextLine("ApexFiles Built-in Developer Commands (by ApexMods):", TerminalLineKind.ACCENT))
                outLines.add(nextLine("  cd <dir>                     Change current working directory"))
                outLines.add(nextLine("  pwd                          Print current working directory"))
                outLines.add(nextLine("  ls [-la]                     List files in current directory"))
                outLines.add(nextLine("  python <file.py>             Run Python script via built-in ApexPython"))
                outLines.add(nextLine("  python -c \"<code>\"           Run inline Python 3 expression/code"))
                outLines.add(nextLine("  python --version             Show built-in & native Python version"))
                outLines.add(nextLine("  ndk-info                     Show Android NDK / ABI / Clang toolchain status"))
                outLines.add(nextLine("  ndk-build [project_dir]      Build Android NDK & package signed APK"))
                outLines.add(nextLine("  apk-build [project_dir]      Build & sign APK from project folder"))
                outLines.add(nextLine("  apk-info <file.apk>          Decode AndroidManifest.xml & inspect DEX/ABIs"))
                outLines.add(nextLine("  apk-sign <in.apk> [out.apk]  Sign & ZipAlign APK with ApexMods RSA key"))
                outLines.add(nextLine("  apks2apk <in.apks|xapk>      Convert APKS/XAPK split bundle to single signed APK"))
                outLines.add(nextLine("  clear                        Clear terminal buffer"))
                outLines.add(nextLine("  <any Linux shell command>    Runs directly in /system/bin/sh (or su in Root mode)", TerminalLineKind.SYSTEM))
                return TerminalCommandOutcome(workingDir, outLines)
            }
            "pwd" -> {
                outLines.add(nextLine(workingDir))
                return TerminalCommandOutcome(workingDir, outLines)
            }
            "cd" -> {
                val targetArg = args.firstOrNull() ?: workingDir
                val targetFile = when {
                    targetArg == ".." -> File(workingDir).parentFile ?: File("/")
                    targetArg.startsWith("/") -> File(targetArg)
                    else -> File(workingDir, targetArg)
                }.canonicalFile
                return if (targetFile.exists() && targetFile.isDirectory) {
                    outLines.add(nextLine("Changed directory -> ${targetFile.absolutePath}", TerminalLineKind.SUCCESS))
                    TerminalCommandOutcome(targetFile.absolutePath, outLines)
                } else {
                    outLines.add(nextLine("cd: no such directory: $targetArg", TerminalLineKind.STDERR))
                    TerminalCommandOutcome(workingDir, outLines)
                }
            }
            "python", "python3", "py" -> {
                if (args.isEmpty() || args.first() in listOf("-V", "--version")) {
                    val native = ApexPythonEngine.detectNativePython()
                    outLines.add(nextLine(ApexPythonEngine.VERSION_BANNER, TerminalLineKind.SUCCESS))
                    outLines.add(nextLine("Native system python3: ${native ?: "not installed (using built-in engine)"}", TerminalLineKind.SYSTEM))
                    return TerminalCommandOutcome(workingDir, outLines)
                }
                val result = if (args.first() == "-c") {
                    val code = args.drop(1).joinToString(" ")
                    ApexPythonEngine.executeCode(code, workingDir)
                } else {
                    val scriptTarget = args.first()
                    val resolved = if (scriptTarget.startsWith("/")) scriptTarget else File(workingDir, scriptTarget).absolutePath
                    ApexPythonEngine.runScriptFile(resolved, workingDir, args.drop(1))
                }
                if (result.output.isNotEmpty()) {
                    result.output.lines().forEach { outLines.add(nextLine(it, TerminalLineKind.STDOUT)) }
                }
                if (result.error.isNotEmpty()) {
                    result.error.lines().forEach { outLines.add(nextLine(it, TerminalLineKind.STDERR)) }
                }
                if (result.exitCode == 0 && result.output.isEmpty()) {
                    outLines.add(nextLine("(Python exited with code 0)", TerminalLineKind.SYSTEM))
                }
                return TerminalCommandOutcome(workingDir, outLines)
            }
            "ndk-info" -> {
                val info = ApkToolsEngine.inspectNdkEnvironment()
                outLines.add(nextLine("Android NDK & Native Toolchain Status:", TerminalLineKind.ACCENT))
                outLines.add(nextLine("  Device ABIs      : ${info.deviceAbis.joinToString()}"))
                outLines.add(nextLine("  Android API      : ${info.apiLevel}"))
                outLines.add(nextLine("  Native clang     : ${info.nativeClangPath ?: "Built-in Apex ELF packager active"}"))
                outLines.add(nextLine("  Native ndk-build : ${info.nativeNdkBuildPath ?: "Built-in Apex NDK pipeline active"}"))
                outLines.add(nextLine("  Native cmake     : ${info.nativeCmakePath ?: "Built-in CMake parser active"}"))
                outLines.add(nextLine("  Status           : READY", TerminalLineKind.SUCCESS))
                return TerminalCommandOutcome(workingDir, outLines)
            }
            "ndk-build", "apk-build" -> {
                val projArg = args.firstOrNull()
                val projDir = when {
                    projArg == null -> File(workingDir)
                    projArg.startsWith("/") -> File(projArg)
                    else -> File(workingDir, projArg)
                }
                val outDir = File(projDir, "build")
                val res = ApkToolsEngine.buildNdkAndApk(projDir.absolutePath, outDir.absolutePath)
                res.onSuccess { built ->
                    built.buildLog.forEach { line ->
                        val kind = if (line.startsWith("BUILD SUCCESSFUL")) TerminalLineKind.SUCCESS else TerminalLineKind.STDOUT
                        outLines.add(nextLine(line, kind))
                    }
                }.onFailure { err ->
                    outLines.add(nextLine("Build failed: ${err.message}", TerminalLineKind.STDERR))
                }
                return TerminalCommandOutcome(workingDir, outLines)
            }
            "apk-info" -> {
                val apkArg = args.firstOrNull()
                if (apkArg == null) {
                    outLines.add(nextLine("Usage: apk-info <file.apk>", TerminalLineKind.STDERR))
                    return TerminalCommandOutcome(workingDir, outLines)
                }
                val apkFile = if (apkArg.startsWith("/")) File(apkArg) else File(workingDir, apkArg)
                ApkToolsEngine.inspectApk(apkFile.absolutePath).onSuccess { rep ->
                    outLines.add(nextLine("APK Report: ${rep.fileName}", TerminalLineKind.ACCENT))
                    outLines.add(nextLine("  Package   : ${rep.packageName}"))
                    outLines.add(nextLine("  Version   : ${rep.versionName} (${rep.versionCode})"))
                    outLines.add(nextLine("  SDK       : min=${rep.minSdk}, target=${rep.targetSdk}"))
                    outLines.add(nextLine("  DEX Files : ${rep.dexSummaries.size} | Entries: ${rep.entries.size}"))
                    outLines.add(nextLine("  ABIs      : ${rep.nativeAbis.ifEmpty { listOf("universal / no native libs") }.joinToString()}"))
                    outLines.add(nextLine("  Signed    : ${if (rep.isSigned) "YES (${rep.signatureFiles.joinToString()})" else "NO"}", TerminalLineKind.SUCCESS))
                }.onFailure { err ->
                    outLines.add(nextLine("apk-info error: ${err.message}", TerminalLineKind.STDERR))
                }
                return TerminalCommandOutcome(workingDir, outLines)
            }
            "apk-sign" -> {
                val inArg = args.firstOrNull()
                if (inArg == null) {
                    outLines.add(nextLine("Usage: apk-sign <input.apk> [output.apk]", TerminalLineKind.STDERR))
                    return TerminalCommandOutcome(workingDir, outLines)
                }
                val inFile = if (inArg.startsWith("/")) File(inArg) else File(workingDir, inArg)
                val outFile = args.getOrNull(1)?.let {
                    if (it.startsWith("/")) File(it) else File(workingDir, it)
                } ?: File(inFile.parentFile, "${inFile.nameWithoutExtension}_signed.apk")
                ApkSignerEngine.signApk(inFile.absolutePath, outFile.absolutePath).onSuccess { res ->
                    outLines.add(nextLine("Signed ${res.signedEntryCount} entries -> ${res.outputPath}", TerminalLineKind.SUCCESS))
                    outLines.add(nextLine("Cert SHA-256: ${res.certSha256}", TerminalLineKind.SYSTEM))
                }.onFailure { err ->
                    outLines.add(nextLine("Signing failed: ${err.message}", TerminalLineKind.STDERR))
                }
                return TerminalCommandOutcome(workingDir, outLines)
            }
            "apks2apk" -> {
                val inArg = args.firstOrNull()
                if (inArg == null) {
                    outLines.add(nextLine("Usage: apks2apk <bundle.apks|xapk> [output.apk]", TerminalLineKind.STDERR))
                    return TerminalCommandOutcome(workingDir, outLines)
                }
                val inFile = if (inArg.startsWith("/")) File(inArg) else File(workingDir, inArg)
                val outFile = args.getOrNull(1)?.let {
                    if (it.startsWith("/")) File(it) else File(workingDir, it)
                } ?: File(inFile.parentFile, "${inFile.nameWithoutExtension}_converted.apk")
                ApkToolsEngine.convertBundleToApk(inFile.absolutePath, outFile.absolutePath).onSuccess { (_, logs) ->
                    logs.forEach { outLines.add(nextLine(it, TerminalLineKind.SUCCESS)) }
                }.onFailure { err ->
                    outLines.add(nextLine("Conversion failed: ${err.message}", TerminalLineKind.STDERR))
                }
                return TerminalCommandOutcome(workingDir, outLines)
            }
            else -> {
                // Execute directly in real Android Linux shell (/system/bin/sh or su)
                val res = RootManager.execShell(cmd, workingDir, asRoot = useRoot)
                if (res.stdout.isNotEmpty()) {
                    res.stdout.lines().forEach { outLines.add(nextLine(it, TerminalLineKind.STDOUT)) }
                }
                if (res.stderr.isNotEmpty()) {
                    res.stderr.lines().forEach { outLines.add(nextLine(it, TerminalLineKind.STDERR)) }
                }
                if (res.stdout.isEmpty() && res.stderr.isEmpty()) {
                    val kind = if (res.isSuccess) TerminalLineKind.SYSTEM else TerminalLineKind.STDERR
                    outLines.add(nextLine("(exit code ${res.exitCode})", kind))
                }
                return TerminalCommandOutcome(workingDir, outLines)
            }
        }
    }

    private fun tokenizeCommand(input: String): List<String> {
        val tokens = mutableListOf<String>()
        val cur = StringBuilder()
        var inSingle = false
        var inDouble = false
        for (ch in input) {
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                ch.isWhitespace() && !inSingle && !inDouble -> {
                    if (cur.isNotEmpty()) {
                        tokens.add(cur.toString())
                        cur.clear()
                    }
                }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) tokens.add(cur.toString())
        return tokens
    }
}
