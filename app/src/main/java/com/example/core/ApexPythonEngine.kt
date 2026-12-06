package com.example.core

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

data class PythonRunResult(
    val output: String,
    val error: String,
    val exitCode: Int,
    val runtimeName: String
)

/**
 * Self-contained offline Python 3 runtime built into ApexFiles by ApexMods,
 * with automatic bridge to native system/Termux python3 if installed.
 */
object ApexPythonEngine {

    const val VERSION_BANNER = "ApexPython 3.12 (Built-in Engine by ApexMods)"

    fun detectNativePython(): String? {
        val candidates = listOf(
            "/data/data/com.termux/files/usr/bin/python3",
            "/usr/bin/python3",
            "/system/bin/python3",
            "/vendor/bin/python3"
        )
        return candidates.firstOrNull { path ->
            runCatching { File(path).let { it.exists() && it.canExecute() } }.getOrDefault(false)
        }
    }

    suspend fun runScriptFile(
        scriptPath: String,
        workingDir: String,
        args: List<String> = emptyList(),
        preferBuiltIn: Boolean = true
    ): PythonRunResult = withContext(Dispatchers.IO) {
        val file = File(scriptPath)
        if (!file.exists()) {
            return@withContext PythonRunResult(
                output = "",
                error = "python: can't open file '$scriptPath': No such file or directory",
                exitCode = 2,
                runtimeName = VERSION_BANNER
            )
        }
        val native = if (!preferBuiltIn) detectNativePython() else null
        if (native != null) {
            val cmd = buildString {
                append(RootManager.shellQuote(native)).append(' ')
                append(RootManager.shellQuote(file.absolutePath))
                args.forEach { append(' ').append(RootManager.shellQuote(it)) }
            }
            val res = RootManager.execShell(cmd, workingDir)
            return@withContext PythonRunResult(res.stdout, res.stderr, res.exitCode, "Native $native")
        }
        val code = runCatching { file.readText() }.getOrElse {
            return@withContext PythonRunResult("", "Failed to read script: ${it.message}", 1, VERSION_BANNER)
        }
        executeCode(code, workingDir, listOf(file.name) + args)
    }

    suspend fun executeCode(
        code: String,
        workingDir: String,
        argv: List<String> = listOf("-c")
    ): PythonRunResult = withContext(Dispatchers.IO) {
        val interpreter = PyInterpreter(workingDir = workingDir, argv = argv)
        try {
            interpreter.execute(code)
            PythonRunResult(
                output = interpreter.stdout.toString().trimEnd(),
                error = "",
                exitCode = 0,
                runtimeName = VERSION_BANNER
            )
        } catch (ex: PyRuntimeError) {
            PythonRunResult(
                output = interpreter.stdout.toString().trimEnd(),
                error = ex.message ?: "Python Error",
                exitCode = 1,
                runtimeName = VERSION_BANNER
            )
        } catch (ex: Exception) {
            PythonRunResult(
                output = interpreter.stdout.toString().trimEnd(),
                error = "Traceback (most recent call last):\n  ${ex.javaClass.simpleName}: ${ex.message}",
                exitCode = 1,
                runtimeName = VERSION_BANNER
            )
        }
    }
}

private class PyRuntimeError(message: String) : RuntimeException(message)
private class PyBreakSignal : RuntimeException()
private class PyContinueSignal : RuntimeException()
private class PyReturnSignal(val value: Any?) : RuntimeException()

private data class PyFunction(
    val name: String,
    val params: List<String>,
    val bodyLines: List<Pair<Int, String>>
)

private data class PyBytes(val bytes: ByteArray) {
    override fun toString(): String = "b'${String(bytes)}'"
}

private class PyHashObj(private val alg: String, initial: ByteArray) {
    private val digest = MessageDigest.getInstance(alg).apply { update(initial) }
    fun update(b: ByteArray) { digest.update(b) }
    fun hexdigest(): String = digest.digest().joinToString("") { "%02x".format(it) }
}

private class PyFileHandle(private val file: File, private val mode: String) {
    fun read(): String = if (file.exists()) file.readText() else throw PyRuntimeError("FileNotFoundError: ${file.path}")
    fun readlines(): MutableList<Any?> = read().lines().toMutableList()
    fun write(text: String): Int {
        file.parentFile?.mkdirs()
        if (mode.contains("a")) file.appendText(text) else file.writeText(text)
        return text.length
    }
    fun close(): Any? = null
}

private class PyInterpreter(
    private var workingDir: String,
    private val argv: List<String>
) {
    val stdout = StringBuilder()
    private val globals = LinkedHashMap<String, Any?>()
    private val functions = LinkedHashMap<String, PyFunction>()
    private val importedModules = mutableSetOf<String>()
    private var stepCounter = 0
    private val maxSteps = 200_000

    init {
        globals["__name__"] = "__main__"
        globals["__author__"] = "ApexMods"
        globals["True"] = true
        globals["False"] = false
        globals["None"] = null
    }

    fun execute(source: String) {
        val rawLines = source.replace("\r\n", "\n").split("\n")
        val parsed = rawLines.mapIndexedNotNull { index, raw ->
            val stripped = stripInlineComment(raw)
            if (stripped.isBlank()) null else Pair(index + 1, stripped)
        }
        execBlock(parsed, globals)
    }

    private fun tick(lineNum: Int) {
        if (++stepCounter > maxSteps) {
            throw PyRuntimeError("RuntimeError at line $lineNum: Execution step limit exceeded ($maxSteps steps)")
        }
    }

    private fun indentOf(line: String): Int {
        var count = 0
        for (ch in line) {
            if (ch == ' ') count++
            else if (ch == '\t') count += 4
            else break
        }
        return count
    }

    private fun execBlock(lines: List<Pair<Int, String>>, scope: MutableMap<String, Any?>) {
        var i = 0
        while (i < lines.size) {
            val (lineNum, rawLine) = lines[i]
            tick(lineNum)
            val baseIndent = indentOf(rawLine)
            val stmt = rawLine.trim()

            when {
                stmt == "pass" -> i++
                stmt == "break" -> throw PyBreakSignal()
                stmt == "continue" -> throw PyContinueSignal()
                stmt == "return" -> throw PyReturnSignal(null)
                stmt.startsWith("return ") -> {
                    val expr = stmt.removePrefix("return ").trim()
                    throw PyReturnSignal(evalExpr(expr, scope, lineNum))
                }
                stmt.startsWith("import ") -> {
                    stmt.removePrefix("import ").split(",").forEach { part ->
                        val mod = part.trim().substringBefore(" as ").trim()
                        importedModules.add(mod)
                    }
                    i++
                }
                stmt.startsWith("from ") && stmt.contains(" import ") -> {
                    val mod = stmt.removePrefix("from ").substringBefore(" import ").trim()
                    importedModules.add(mod)
                    i++
                }
                stmt.startsWith("def ") && stmt.endsWith(":") -> {
                    val header = stmt.removePrefix("def ").removeSuffix(":").trim()
                    val fnName = header.substringBefore("(").trim()
                    val paramStr = header.substringAfter("(").substringBeforeLast(")").trim()
                    val params = if (paramStr.isEmpty()) emptyList() else paramStr.split(",").map {
                        it.substringBefore("=").trim()
                    }
                    val (body, nextIdx) = collectBlock(lines, i + 1, baseIndent)
                    functions[fnName] = PyFunction(fnName, params, body)
                    i = nextIdx
                }
                stmt.startsWith("if ") && stmt.endsWith(":") -> {
                    val branches = mutableListOf<Pair<String?, List<Pair<Int, String>>>>()
                    val firstCond = stmt.removePrefix("if ").removeSuffix(":").trim()
                    var (body, nextIdx) = collectBlock(lines, i + 1, baseIndent)
                    branches.add(firstCond to body)

                    while (nextIdx < lines.size) {
                        val nextRaw = lines[nextIdx].second
                        if (indentOf(nextRaw) != baseIndent) break
                        val nextTrim = nextRaw.trim()
                        if (nextTrim.startsWith("elif ") && nextTrim.endsWith(":")) {
                            val cond = nextTrim.removePrefix("elif ").removeSuffix(":").trim()
                            val collected = collectBlock(lines, nextIdx + 1, baseIndent)
                            branches.add(cond to collected.first)
                            nextIdx = collected.second
                        } else if (nextTrim == "else:") {
                            val collected = collectBlock(lines, nextIdx + 1, baseIndent)
                            branches.add(null to collected.first)
                            nextIdx = collected.second
                            break
                        } else {
                            break
                        }
                    }

                    for ((cond, branchBody) in branches) {
                        if (cond == null || isTruthy(evalExpr(cond, scope, lineNum))) {
                            execBlock(branchBody, scope)
                            break
                        }
                    }
                    i = nextIdx
                }
                stmt.startsWith("while ") && stmt.endsWith(":") -> {
                    val cond = stmt.removePrefix("while ").removeSuffix(":").trim()
                    val (body, nextIdx) = collectBlock(lines, i + 1, baseIndent)
                    while (isTruthy(evalExpr(cond, scope, lineNum))) {
                        tick(lineNum)
                        try {
                            execBlock(body, scope)
                        } catch (_: PyBreakSignal) {
                            break
                        } catch (_: PyContinueSignal) {
                            continue
                        }
                    }
                    i = nextIdx
                }
                stmt.startsWith("for ") && stmt.contains(" in ") && stmt.endsWith(":") -> {
                    val inner = stmt.removePrefix("for ").removeSuffix(":").trim()
                    val varPart = inner.substringBefore(" in ").trim()
                    val iterExpr = inner.substringAfter(" in ").trim()
                    val iterable = evalExpr(iterExpr, scope, lineNum)
                    val (body, nextIdx) = collectBlock(lines, i + 1, baseIndent)
                    val elements: List<Any?> = when (iterable) {
                        is List<*> -> iterable
                        is String -> iterable.map { it.toString() }
                        is Map<*, *> -> iterable.keys.toList()
                        else -> throw PyRuntimeError("TypeError at line $lineNum: Object is not iterable")
                    }
                    val targetVars = varPart.split(",").map { it.trim() }
                    for (el in elements) {
                        tick(lineNum)
                        if (targetVars.size == 1) {
                            scope[targetVars[0]] = el
                        } else if (el is List<*>) {
                            targetVars.forEachIndexed { idx, v -> scope[v] = el.getOrNull(idx) }
                        }
                        try {
                            execBlock(body, scope)
                        } catch (_: PyBreakSignal) {
                            break
                        } catch (_: PyContinueSignal) {
                            continue
                        }
                    }
                    i = nextIdx
                }
                stmt.startsWith("try:") -> {
                    val (tryBody, afterTry) = collectBlock(lines, i + 1, baseIndent)
                    var nextIdx = afterTry
                    var exceptBody: List<Pair<Int, String>>? = null
                    var exceptVar: String? = null
                    if (nextIdx < lines.size && indentOf(lines[nextIdx].second) == baseIndent) {
                        val excLine = lines[nextIdx].second.trim()
                        if (excLine.startsWith("except") && excLine.endsWith(":")) {
                            if (excLine.contains(" as ")) {
                                exceptVar = excLine.substringAfter(" as ").removeSuffix(":").trim()
                            }
                            val collected = collectBlock(lines, nextIdx + 1, baseIndent)
                            exceptBody = collected.first
                            nextIdx = collected.second
                        }
                    }
                    try {
                        execBlock(tryBody, scope)
                    } catch (err: Exception) {
                        if (err is PyBreakSignal || err is PyContinueSignal || err is PyReturnSignal) throw err
                        if (exceptBody != null) {
                            if (exceptVar != null) scope[exceptVar] = err.message ?: "Error"
                            execBlock(exceptBody, scope)
                        } else {
                            throw err
                        }
                    }
                    i = nextIdx
                }
                else -> {
                    execSimpleStatement(stmt, scope, lineNum)
                    i++
                }
            }
        }
    }

    private fun collectBlock(
        lines: List<Pair<Int, String>>,
        startIndex: Int,
        parentIndent: Int
    ): Pair<List<Pair<Int, String>>, Int> {
        val block = mutableListOf<Pair<Int, String>>()
        var idx = startIndex
        while (idx < lines.size) {
            val indent = indentOf(lines[idx].second)
            if (indent > parentIndent) {
                block.add(lines[idx])
                idx++
            } else {
                break
            }
        }
        return block to idx
    }

    private fun execSimpleStatement(stmt: String, scope: MutableMap<String, Any?>, lineNum: Int) {
        // Compound assignments (+=, -=, *=, /=)
        val augOps = listOf("+=", "-=", "*=", "/=", "%=")
        for (op in augOps) {
            val idx = findTopLevelOperator(stmt, op)
            if (idx > 0) {
                val lhs = stmt.substring(0, idx).trim()
                val rhs = stmt.substring(idx + op.length).trim()
                val current = evalExpr(lhs, scope, lineNum)
                val delta = evalExpr(rhs, scope, lineNum)
                val updated = applyBinaryOp(current, op.substring(0, 1), delta, lineNum)
                assignTarget(lhs, updated, scope, lineNum)
                return
            }
        }

        // Standard assignment (=) avoiding ==, !=, <=, >=
        val assignIdx = findAssignmentEquals(stmt)
        if (assignIdx > 0) {
            val lhs = stmt.substring(0, assignIdx).trim()
            val rhs = stmt.substring(assignIdx + 1).trim()
            val value = evalExpr(rhs, scope, lineNum)
            if (lhs.contains(",") && value is List<*>) {
                val names = lhs.split(",").map { it.trim() }
                names.forEachIndexed { idx, name -> assignTarget(name, value.getOrNull(idx), scope, lineNum) }
            } else {
                assignTarget(lhs, value, scope, lineNum)
            }
            return
        }

        // Expression statement
        evalExpr(stmt, scope, lineNum)
    }

    @Suppress("UNCHECKED_CAST")
    private fun assignTarget(lhs: String, value: Any?, scope: MutableMap<String, Any?>, lineNum: Int) {
        if (lhs.endsWith("]") && lhs.contains("[")) {
            val containerName = lhs.substringBefore("[").trim()
            val keyExpr = lhs.substringAfter("[").substringBeforeLast("]").trim()
            val container = evalExpr(containerName, scope, lineNum)
            val key = evalExpr(keyExpr, scope, lineNum)
            when (container) {
                is MutableList<*> -> {
                    val list = container as MutableList<Any?>
                    val idx = toLong(key, lineNum).toInt()
                    val realIdx = if (idx < 0) list.size + idx else idx
                    list[realIdx] = value
                }
                is MutableMap<*, *> -> {
                    (container as MutableMap<Any?, Any?>)[key] = value
                }
                else -> throw PyRuntimeError("TypeError at line $lineNum: Cannot assign index on $containerName")
            }
        } else {
            scope[lhs] = value
        }
    }

    private fun evalExpr(raw: String, scope: MutableMap<String, Any?>, lineNum: Int): Any? {
        val expr = stripOuterParens(raw.trim())
        if (expr.isEmpty()) return null

        // Boolean 'or'
        val orIdx = findTopLevelKeyword(expr, "or")
        if (orIdx >= 0) {
            val left = evalExpr(expr.substring(0, orIdx), scope, lineNum)
            return if (isTruthy(left)) left else evalExpr(expr.substring(orIdx + 2), scope, lineNum)
        }

        // Boolean 'and'
        val andIdx = findTopLevelKeyword(expr, "and")
        if (andIdx >= 0) {
            val left = evalExpr(expr.substring(0, andIdx), scope, lineNum)
            return if (!isTruthy(left)) left else evalExpr(expr.substring(andIdx + 3), scope, lineNum)
        }

        // Unary 'not'
        if (expr.startsWith("not ")) {
            return !isTruthy(evalExpr(expr.removePrefix("not "), scope, lineNum))
        }

        // Comparisons
        val cmpOps = listOf("==", "!=", "<=", ">=", "<", ">", " not in ", " in ")
        for (op in cmpOps) {
            val idx = findTopLevelOperator(expr, op)
            if (idx > 0) {
                val left = evalExpr(expr.substring(0, idx), scope, lineNum)
                val right = evalExpr(expr.substring(idx + op.length), scope, lineNum)
                return evalComparison(left, op.trim(), right, lineNum)
            }
        }

        // Addition / Subtraction (right-to-left for left-associativity)
        val addSub = findLastTopLevelAddSub(expr)
        if (addSub != null) {
            val (idx, opChar) = addSub
            val left = evalExpr(expr.substring(0, idx), scope, lineNum)
            val right = evalExpr(expr.substring(idx + 1), scope, lineNum)
            return applyBinaryOp(left, opChar.toString(), right, lineNum)
        }

        // Multiplication / Division / FloorDiv / Modulo
        val mulDiv = findLastTopLevelMulDiv(expr)
        if (mulDiv != null) {
            val (idx, op) = mulDiv
            val left = evalExpr(expr.substring(0, idx), scope, lineNum)
            val right = evalExpr(expr.substring(idx + op.length), scope, lineNum)
            return applyBinaryOp(left, op, right, lineNum)
        }

        // Unary minus / plus
        if (expr.startsWith("-")) {
            val v = evalExpr(expr.substring(1), scope, lineNum)
            return when (v) {
                is Long -> -v
                is Double -> -v
                else -> throw PyRuntimeError("TypeError at line $lineNum: Bad unary - operand")
            }
        }

        // Power **
        val powIdx = findTopLevelOperator(expr, "**")
        if (powIdx > 0) {
            val base = toDouble(evalExpr(expr.substring(0, powIdx), scope, lineNum), lineNum)
            val exp = toDouble(evalExpr(expr.substring(powIdx + 2), scope, lineNum), lineNum)
            val res = base.pow(exp)
            return if (res == res.roundToLong().toDouble() && abs(res) < 1e15) res.roundToLong() else res
        }

        // Literals
        if (expr == "True") return true
        if (expr == "False") return false
        if (expr == "None") return null

        // f-string
        if ((expr.startsWith("f\"") && expr.endsWith("\"")) || (expr.startsWith("f'") && expr.endsWith("'"))) {
            val inner = expr.substring(2, expr.length - 1)
            return evalFString(inner, scope, lineNum)
        }

        // String literals
        if ((expr.startsWith("\"") && expr.endsWith("\"") && isSingleStringLiteral(expr)) ||
            (expr.startsWith("'") && expr.endsWith("'") && isSingleStringLiteral(expr))
        ) {
            return unescapeString(expr.substring(1, expr.length - 1))
        }

        // List literal or simple list comprehension
        if (expr.startsWith("[") && expr.endsWith("]")) {
            val inner = expr.substring(1, expr.length - 1).trim()
            if (inner.isEmpty()) return mutableListOf<Any?>()
            val forIdx = findTopLevelKeyword(inner, "for")
            if (forIdx > 0) {
                return evalListComp(inner, forIdx, scope, lineNum)
            }
            return splitTopLevel(inner, ',').map { evalExpr(it, scope, lineNum) }.toMutableList()
        }

        // Dict literal
        if (expr.startsWith("{") && expr.endsWith("}")) {
            val inner = expr.substring(1, expr.length - 1).trim()
            val map = LinkedHashMap<Any?, Any?>()
            if (inner.isNotEmpty()) {
                for (entry in splitTopLevel(inner, ',')) {
                    val colon = findTopLevelChar(entry, ':')
                    if (colon > 0) {
                        val k = evalExpr(entry.substring(0, colon), scope, lineNum)
                        val v = evalExpr(entry.substring(colon + 1), scope, lineNum)
                        map[k] = v
                    }
                }
            }
            return map
        }

        // Numeric literals
        if (expr.startsWith("0x", ignoreCase = true)) {
            return expr.substring(2).toLongOrNull(16)
                ?: throw PyRuntimeError("SyntaxError at line $lineNum: Invalid hex literal $expr")
        }
        expr.toLongOrNull()?.let { return it }
        expr.toDoubleOrNull()?.let { return it }

        // Postfix chaining: member access, calls, indexing
        return evalPostfix(expr, scope, lineNum)
    }

    private fun evalListComp(
        inner: String,
        forIdx: Int,
        scope: MutableMap<String, Any?>,
        lineNum: Int
    ): MutableList<Any?> {
        val itemExpr = inner.substring(0, forIdx).trim()
        val afterFor = inner.substring(forIdx + 3).trim()
        val varName = afterFor.substringBefore(" in ").trim()
        val rest = afterFor.substringAfter(" in ").trim()
        val ifIdx = findTopLevelKeyword(rest, "if")
        val iterExpr = if (ifIdx > 0) rest.substring(0, ifIdx).trim() else rest
        val condExpr = if (ifIdx > 0) rest.substring(ifIdx + 2).trim() else null
        val iterable = evalExpr(iterExpr, scope, lineNum) as? List<*> ?: emptyList<Any?>()
        val out = mutableListOf<Any?>()
        val localScope = LinkedHashMap(scope)
        for (item in iterable) {
            localScope[varName] = item
            if (condExpr == null || isTruthy(evalExpr(condExpr, localScope, lineNum))) {
                out.add(evalExpr(itemExpr, localScope, lineNum))
            }
        }
        return out
    }

    private fun evalPostfix(expr: String, scope: MutableMap<String, Any?>, lineNum: Int): Any? {
        // Check trailing call (...)
        if (expr.endsWith(")")) {
            val openIdx = findMatchingOpen(expr, expr.length - 1, '(', ')')
            if (openIdx > 0) {
                val target = expr.substring(0, openIdx).trim()
                val argStr = expr.substring(openIdx + 1, expr.length - 1).trim()
                val args = if (argStr.isEmpty()) emptyList() else splitTopLevel(argStr, ',').map {
                    evalExpr(it, scope, lineNum)
                }

                // Method or module call: obj.method(args)
                val lastDot = findLastTopLevelChar(target, '.')
                if (lastDot > 0) {
                    val receiverExpr = target.substring(0, lastDot).trim()
                    val methodName = target.substring(lastDot + 1).trim()
                    // Module call check
                    if (receiverExpr in setOf("math", "os", "sys", "hashlib", "base64", "random", "time", "json", "re")) {
                        return callModuleFunction(receiverExpr, methodName, args, lineNum)
                    }
                    val receiver = evalExpr(receiverExpr, scope, lineNum)
                    return callMethod(receiver, methodName, args, lineNum)
                }

                // Builtin or user function
                return callFunction(target, args, scope, lineNum)
            }
        }

        // Check trailing index [...]
        if (expr.endsWith("]")) {
            val openIdx = findMatchingOpen(expr, expr.length - 1, '[', ']')
            if (openIdx > 0) {
                val target = evalExpr(expr.substring(0, openIdx).trim(), scope, lineNum)
                val indexStr = expr.substring(openIdx + 1, expr.length - 1).trim()
                if (indexStr.contains(":")) {
                    return evalSlice(target, indexStr, scope, lineNum)
                }
                val idxVal = evalExpr(indexStr, scope, lineNum)
                return when (target) {
                    is List<*> -> {
                        val i = toLong(idxVal, lineNum).toInt()
                        val real = if (i < 0) target.size + i else i
                        target.getOrNull(real)
                    }
                    is String -> {
                        val i = toLong(idxVal, lineNum).toInt()
                        val real = if (i < 0) target.length + i else i
                        target.getOrNull(real)?.toString() ?: ""
                    }
                    is Map<*, *> -> target[idxVal]
                    else -> throw PyRuntimeError("TypeError at line $lineNum: Object is not subscriptable")
                }
            }
        }

        // Module constant access (e.g. math.pi, sys.argv)
        val lastDot = findLastTopLevelChar(expr, '.')
        if (lastDot > 0) {
            val left = expr.substring(0, lastDot).trim()
            val attr = expr.substring(lastDot + 1).trim()
            if (left == "math" && attr == "pi") return PI
            if (left == "math" && attr == "e") return kotlin.math.E
            if (left == "sys" && attr == "argv") return argv.toMutableList()
            if (left == "sys" && attr == "platform") return "android"
            if (left == "sys" && attr == "version") return ApexPythonEngine.VERSION_BANNER
            if (left == "os" && attr == "sep") return File.separator
            if (left == "os" && attr == "name") return "posix"
        }

        // Variable lookup
        if (scope.containsKey(expr)) return scope[expr]
        if (globals.containsKey(expr)) return globals[expr]
        throw PyRuntimeError("NameError at line $lineNum: name '$expr' is not defined")
    }

    private fun evalSlice(target: Any?, sliceExpr: String, scope: MutableMap<String, Any?>, lineNum: Int): Any? {
        val parts = sliceExpr.split(":")
        val size = when (target) {
            is List<*> -> target.size
            is String -> target.length
            else -> throw PyRuntimeError("TypeError at line $lineNum: Cannot slice object")
        }
        val start = parts.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { toLong(evalExpr(it, scope, lineNum), lineNum).toInt() }
            ?.let { if (it < 0) (size + it).coerceAtLeast(0) else it.coerceAtMost(size) } ?: 0
        val end = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { toLong(evalExpr(it, scope, lineNum), lineNum).toInt() }
            ?.let { if (it < 0) (size + it).coerceAtLeast(0) else it.coerceAtMost(size) } ?: size
        val safeEnd = end.coerceAtLeast(start)
        return when (target) {
            is List<*> -> target.subList(start, safeEnd).toMutableList()
            is String -> target.substring(start, safeEnd)
            else -> null
        }
    }

    private fun callFunction(
        name: String,
        args: List<Any?>,
        scope: MutableMap<String, Any?>,
        lineNum: Int
    ): Any? {
        when (name) {
            "print" -> {
                stdout.append(args.joinToString(" ") { formatValue(it) }).append('\n')
                return null
            }
            "len" -> {
                val target = args.firstOrNull()
                return when (target) {
                    is String -> target.length.toLong()
                    is List<*> -> target.size.toLong()
                    is Map<*, *> -> target.size.toLong()
                    is PyBytes -> target.bytes.size.toLong()
                    else -> throw PyRuntimeError("TypeError at line $lineNum: object has no len()")
                }
            }
            "range" -> {
                val start: Long
                val stop: Long
                val step: Long
                when (args.size) {
                    1 -> { start = 0; stop = toLong(args[0], lineNum); step = 1 }
                    2 -> { start = toLong(args[0], lineNum); stop = toLong(args[1], lineNum); step = 1 }
                    3 -> { start = toLong(args[0], lineNum); stop = toLong(args[1], lineNum); step = toLong(args[2], lineNum) }
                    else -> throw PyRuntimeError("TypeError at line $lineNum: range() expects 1..3 args")
                }
                if (step == 0L) throw PyRuntimeError("ValueError at line $lineNum: range() step cannot be 0")
                val list = mutableListOf<Any?>()
                var cur = start
                if (step > 0) {
                    while (cur < stop && list.size < 100_000) { list.add(cur); cur += step }
                } else {
                    while (cur > stop && list.size < 100_000) { list.add(cur); cur += step }
                }
                return list
            }
            "int" -> {
                val v = args.firstOrNull() ?: return 0L
                val base = args.getOrNull(1)?.let { toLong(it, lineNum).toInt() } ?: 10
                return when (v) {
                    is Long -> v
                    is Double -> v.toLong()
                    is Boolean -> if (v) 1L else 0L
                    is String -> v.trim().toLongOrNull(base) ?: v.trim().toDoubleOrNull()?.toLong()
                        ?: throw PyRuntimeError("ValueError at line $lineNum: invalid int '$v'")
                    else -> 0L
                }
            }
            "float" -> return toDouble(args.firstOrNull() ?: 0.0, lineNum)
            "str" -> return formatValue(args.firstOrNull())
            "bool" -> return isTruthy(args.firstOrNull())
            "abs" -> {
                val v = args.firstOrNull()
                return if (v is Long) abs(v) else abs(toDouble(v, lineNum))
            }
            "round" -> {
                val v = toDouble(args.firstOrNull(), lineNum)
                val digits = args.getOrNull(1)?.let { toLong(it, lineNum).toInt() }
                return if (digits == null) v.roundToLong() else {
                    val factor = 10.0.pow(digits)
                    kotlin.math.round(v * factor) / factor
                }
            }
            "sum" -> {
                val items = (args.firstOrNull() as? List<*>) ?: emptyList<Any?>()
                var isDouble = false
                var acc = 0.0
                for (it in items) {
                    if (it is Double) isDouble = true
                    acc += toDouble(it, lineNum)
                }
                return if (isDouble) acc else acc.toLong()
            }
            "min" -> {
                val items = if (args.size == 1 && args[0] is List<*>) args[0] as List<*> else args
                return items.minByOrNull { toDouble(it, lineNum) }
            }
            "max" -> {
                val items = if (args.size == 1 && args[0] is List<*>) args[0] as List<*> else args
                return items.maxByOrNull { toDouble(it, lineNum) }
            }
            "sorted" -> {
                val items = (args.firstOrNull() as? List<*>) ?: emptyList<Any?>()
                return items.sortedWith { a, b ->
                    if (a is Number && b is Number) a.toDouble().compareTo(b.toDouble())
                    else formatValue(a).compareTo(formatValue(b))
                }.toMutableList()
            }
            "reversed" -> {
                val items = (args.firstOrNull() as? List<*>) ?: emptyList<Any?>()
                return items.reversed().toMutableList()
            }
            "enumerate" -> {
                val items = (args.firstOrNull() as? List<*>) ?: emptyList<Any?>()
                return items.mapIndexed { idx, v -> mutableListOf<Any?>(idx.toLong(), v) }.toMutableList()
            }
            "hex" -> return "0x" + toLong(args.firstOrNull(), lineNum).toString(16)
            "bin" -> return "0b" + toLong(args.firstOrNull(), lineNum).toString(2)
            "ord" -> return (args.firstOrNull()?.toString()?.firstOrNull()?.code ?: 0).toLong()
            "chr" -> return toLong(args.firstOrNull(), lineNum).toInt().toChar().toString()
            "type" -> {
                val t = when (args.firstOrNull()) {
                    is Long -> "int"
                    is Double -> "float"
                    is String -> "str"
                    is Boolean -> "bool"
                    is List<*> -> "list"
                    is Map<*, *> -> "dict"
                    is PyBytes -> "bytes"
                    null -> "NoneType"
                    else -> "object"
                }
                return "<class '$t'>"
            }
            "open" -> {
                val p = args.firstOrNull()?.toString() ?: throw PyRuntimeError("TypeError: open() requires path")
                val mode = args.getOrNull(1)?.toString() ?: "r"
                val file = if (p.startsWith("/")) File(p) else File(workingDir, p)
                return PyFileHandle(file, mode)
            }
            "list" -> {
                val arg = args.firstOrNull()
                return when (arg) {
                    null -> mutableListOf<Any?>()
                    is List<*> -> arg.toMutableList()
                    is String -> arg.map { it.toString() }.toMutableList()
                    is Map<*, *> -> arg.keys.toMutableList()
                    else -> mutableListOf(arg)
                }
            }
        }

        val fn = functions[name]
            ?: throw PyRuntimeError("NameError at line $lineNum: function '$name' is not defined")
        val fnScope = LinkedHashMap<String, Any?>()
        fn.params.forEachIndexed { idx, paramName ->
            fnScope[paramName] = args.getOrNull(idx)
        }
        return try {
            execBlock(fn.bodyLines, fnScope)
            null
        } catch (ret: PyReturnSignal) {
            ret.value
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun callMethod(receiver: Any?, method: String, args: List<Any?>, lineNum: Int): Any? {
        return when (receiver) {
            is String -> when (method) {
                "upper" -> receiver.uppercase()
                "lower" -> receiver.lowercase()
                "strip" -> receiver.trim()
                "lstrip" -> receiver.trimStart()
                "rstrip" -> receiver.trimEnd()
                "split" -> {
                    val sep = args.firstOrNull()?.toString()
                    (if (sep == null) receiver.trim().split(Regex("\\s+")) else receiver.split(sep)).toMutableList()
                }
                "join" -> {
                    val items = (args.firstOrNull() as? List<*>) ?: emptyList<Any?>()
                    items.joinToString(receiver) { formatValue(it) }
                }
                "replace" -> receiver.replace(
                    args.getOrNull(0)?.toString() ?: "",
                    args.getOrNull(1)?.toString() ?: ""
                )
                "startswith" -> receiver.startsWith(args.firstOrNull()?.toString() ?: "")
                "endswith" -> receiver.endsWith(args.firstOrNull()?.toString() ?: "")
                "find" -> receiver.indexOf(args.firstOrNull()?.toString() ?: "").toLong()
                "encode" -> PyBytes(receiver.toByteArray(Charsets.UTF_8))
                "isdigit" -> receiver.isNotEmpty() && receiver.all { it.isDigit() }
                else -> throw PyRuntimeError("AttributeError at line $lineNum: 'str' has no method '$method'")
            }
            is MutableList<*> -> {
                val list = receiver as MutableList<Any?>
                when (method) {
                    "append" -> { list.add(args.firstOrNull()); null }
                    "pop" -> if (list.isEmpty()) null else list.removeAt(list.lastIndex)
                    "clear" -> { list.clear(); null }
                    "reverse" -> { list.reverse(); null }
                    "extend" -> {
                        val other = args.firstOrNull() as? List<*> ?: emptyList<Any?>()
                        list.addAll(other)
                        null
                    }
                    "count" -> list.count { it == args.firstOrNull() }.toLong()
                    "index" -> list.indexOf(args.firstOrNull()).toLong()
                    else -> throw PyRuntimeError("AttributeError at line $lineNum: 'list' has no method '$method'")
                }
            }
            is MutableMap<*, *> -> {
                val map = receiver as MutableMap<Any?, Any?>
                when (method) {
                    "keys" -> map.keys.toMutableList()
                    "values" -> map.values.toMutableList()
                    "items" -> map.entries.map { mutableListOf(it.key, it.value) }.toMutableList()
                    "get" -> map[args.firstOrNull()] ?: args.getOrNull(1)
                    "pop" -> map.remove(args.firstOrNull())
                    "clear" -> { map.clear(); null }
                    else -> throw PyRuntimeError("AttributeError at line $lineNum: 'dict' has no method '$method'")
                }
            }
            is PyBytes -> when (method) {
                "decode" -> String(receiver.bytes, Charsets.UTF_8)
                "hex" -> receiver.bytes.joinToString("") { "%02x".format(it) }
                else -> throw PyRuntimeError("AttributeError at line $lineNum: 'bytes' has no method '$method'")
            }
            is PyHashObj -> when (method) {
                "hexdigest" -> receiver.hexdigest()
                "update" -> {
                    val b = (args.firstOrNull() as? PyBytes)?.bytes
                        ?: args.firstOrNull()?.toString()?.toByteArray() ?: ByteArray(0)
                    receiver.update(b)
                    null
                }
                else -> throw PyRuntimeError("AttributeError at line $lineNum: hash has no method '$method'")
            }
            is PyFileHandle -> when (method) {
                "read" -> receiver.read()
                "readlines" -> receiver.readlines()
                "write" -> receiver.write(args.firstOrNull()?.toString() ?: "").toLong()
                "close" -> receiver.close()
                else -> throw PyRuntimeError("AttributeError at line $lineNum: file has no method '$method'")
            }
            else -> throw PyRuntimeError("AttributeError at line $lineNum: Cannot call '$method' on $receiver")
        }
    }

    private fun callModuleFunction(module: String, func: String, args: List<Any?>, lineNum: Int): Any? {
        return when (module) {
            "math" -> {
                val x = toDouble(args.firstOrNull() ?: 0.0, lineNum)
                when (func) {
                    "sqrt" -> sqrt(x)
                    "sin" -> sin(x)
                    "cos" -> cos(x)
                    "tan" -> tan(x)
                    "floor" -> floor(x).toLong()
                    "ceil" -> ceil(x).toLong()
                    "log" -> ln(x)
                    "log10" -> log10(x)
                    "pow" -> x.pow(toDouble(args.getOrNull(1) ?: 1.0, lineNum))
                    "fabs" -> abs(x)
                    else -> throw PyRuntimeError("AttributeError: math.$func not found")
                }
            }
            "os" -> when (func) {
                "getcwd" -> workingDir
                "listdir" -> {
                    val p = args.firstOrNull()?.toString() ?: workingDir
                    val dir = if (p.startsWith("/")) File(p) else File(workingDir, p)
                    (dir.list()?.sorted() ?: emptyList()).toMutableList()
                }
                "mkdir", "makedirs" -> {
                    val p = args.firstOrNull()?.toString() ?: ""
                    val dir = if (p.startsWith("/")) File(p) else File(workingDir, p)
                    dir.mkdirs()
                    null
                }
                "remove" -> {
                    val p = args.firstOrNull()?.toString() ?: ""
                    val f = if (p.startsWith("/")) File(p) else File(workingDir, p)
                    f.delete()
                    null
                }
                "uname" -> "Android ${Build.VERSION.RELEASE} (${Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64"})"
                else -> throw PyRuntimeError("AttributeError: os.$func not found")
            }
            "hashlib" -> {
                val raw = args.firstOrNull()
                val bytes = when (raw) {
                    is PyBytes -> raw.bytes
                    is String -> raw.toByteArray(Charsets.UTF_8)
                    else -> ByteArray(0)
                }
                when (func) {
                    "md5" -> PyHashObj("MD5", bytes)
                    "sha1" -> PyHashObj("SHA-1", bytes)
                    "sha256" -> PyHashObj("SHA-256", bytes)
                    "sha512" -> PyHashObj("SHA-512", bytes)
                    else -> throw PyRuntimeError("AttributeError: hashlib.$func not found")
                }
            }
            "base64" -> {
                val raw = args.firstOrNull()
                val bytes = when (raw) {
                    is PyBytes -> raw.bytes
                    is String -> raw.toByteArray(Charsets.UTF_8)
                    else -> ByteArray(0)
                }
                when (func) {
                    "b64encode" -> PyBytes(Base64.getEncoder().encode(bytes))
                    "b64decode" -> PyBytes(Base64.getDecoder().decode(bytes))
                    else -> throw PyRuntimeError("AttributeError: base64.$func not found")
                }
            }
            "random" -> when (func) {
                "random" -> Random.nextDouble()
                "randint" -> {
                    val a = toLong(args.getOrNull(0) ?: 0, lineNum)
                    val b = toLong(args.getOrNull(1) ?: 100, lineNum)
                    Random.nextLong(a, b + 1)
                }
                "choice" -> {
                    val list = args.firstOrNull() as? List<*> ?: emptyList<Any?>()
                    if (list.isEmpty()) null else list[Random.nextInt(list.size)]
                }
                else -> throw PyRuntimeError("AttributeError: random.$func not found")
            }
            "time" -> when (func) {
                "time" -> System.currentTimeMillis() / 1000.0
                "sleep" -> {
                    val sec = toDouble(args.firstOrNull() ?: 0.0, lineNum).coerceIn(0.0, 5.0)
                    Thread.sleep((sec * 1000).toLong())
                    null
                }
                else -> throw PyRuntimeError("AttributeError: time.$func not found")
            }
            "json" -> when (func) {
                "dumps" -> toJsonString(args.firstOrNull())
                else -> throw PyRuntimeError("AttributeError: json.$func not found")
            }
            "re" -> when (func) {
                "findall" -> {
                    val pat = Regex(args.getOrNull(0)?.toString() ?: "")
                    val txt = args.getOrNull(1)?.toString() ?: ""
                    pat.findAll(txt).map { it.value }.toMutableList()
                }
                else -> throw PyRuntimeError("AttributeError: re.$func not found")
            }
            else -> throw PyRuntimeError("ImportError at line $lineNum: Unknown module '$module'")
        }
    }

    private fun toJsonString(v: Any?): String = when (v) {
        null -> "null"
        is Boolean, is Long, is Double -> v.toString()
        is String -> "\"${v.replace("\\", "\\\\").replace("\"", "\\\"")}\""
        is List<*> -> v.joinToString(", ", "[", "]") { toJsonString(it) }
        is Map<*, *> -> v.entries.joinToString(", ", "{", "}") {
            "\"${it.key}\": ${toJsonString(it.value)}"
        }
        else -> "\"$v\""
    }

    private fun evalFString(template: String, scope: MutableMap<String, Any?>, lineNum: Int): String {
        val sb = StringBuilder()
        var i = 0
        while (i < template.length) {
            if (template[i] == '{') {
                val close = template.indexOf('}', i + 1)
                if (close > i) {
                    val innerExpr = template.substring(i + 1, close).trim()
                    sb.append(formatValue(evalExpr(innerExpr, scope, lineNum)))
                    i = close + 1
                    continue
                }
            }
            sb.append(template[i])
            i++
        }
        return unescapeString(sb.toString())
    }

    private fun evalComparison(left: Any?, op: String, right: Any?, lineNum: Int): Boolean {
        return when (op) {
            "==" -> valuesEqual(left, right)
            "!=" -> !valuesEqual(left, right)
            "<" -> compareValues(left, right, lineNum) < 0
            "<=" -> compareValues(left, right, lineNum) <= 0
            ">" -> compareValues(left, right, lineNum) > 0
            ">=" -> compareValues(left, right, lineNum) >= 0
            "in" -> containsValue(right, left)
            "not in" -> !containsValue(right, left)
            else -> false
        }
    }

    private fun containsValue(container: Any?, item: Any?): Boolean = when (container) {
        is List<*> -> container.any { valuesEqual(it, item) }
        is String -> container.contains(item?.toString() ?: "")
        is Map<*, *> -> container.containsKey(item)
        else -> false
    }

    private fun valuesEqual(a: Any?, b: Any?): Boolean {
        if (a is Number && b is Number) return a.toDouble() == b.toDouble()
        return a == b
    }

    private fun compareValues(a: Any?, b: Any?, lineNum: Int): Int {
        if (a is Number && b is Number) return a.toDouble().compareTo(b.toDouble())
        if (a is String && b is String) return a.compareTo(b)
        throw PyRuntimeError("TypeError at line $lineNum: Cannot compare ${a?.javaClass?.simpleName} and ${b?.javaClass?.simpleName}")
    }

    private fun applyBinaryOp(left: Any?, op: String, right: Any?, lineNum: Int): Any? {
        return when (op) {
            "+" -> when {
                left is String || right is String -> formatValue(left) + formatValue(right)
                left is List<*> && right is List<*> -> (left + right).toMutableList()
                left is Long && right is Long -> left + right
                else -> toDouble(left, lineNum) + toDouble(right, lineNum)
            }
            "-" -> if (left is Long && right is Long) left - right else toDouble(left, lineNum) - toDouble(right, lineNum)
            "*" -> when {
                left is String && right is Number -> left.repeat(right.toInt().coerceIn(0, 10_000))
                right is String && left is Number -> right.repeat(left.toInt().coerceIn(0, 10_000))
                left is Long && right is Long -> left * right
                else -> toDouble(left, lineNum) * toDouble(right, lineNum)
            }
            "/" -> {
                val r = toDouble(right, lineNum)
                if (r == 0.0) throw PyRuntimeError("ZeroDivisionError at line $lineNum: division by zero")
                toDouble(left, lineNum) / r
            }
            "//" -> {
                val r = toLong(right, lineNum)
                if (r == 0L) throw PyRuntimeError("ZeroDivisionError at line $lineNum: integer division by zero")
                Math.floorDiv(toLong(left, lineNum), r)
            }
            "%" -> {
                val r = toLong(right, lineNum)
                if (r == 0L) throw PyRuntimeError("ZeroDivisionError at line $lineNum: modulo by zero")
                Math.floorMod(toLong(left, lineNum), r)
            }
            else -> throw PyRuntimeError("SyntaxError at line $lineNum: Unknown operator '$op'")
        }
    }

    private fun isTruthy(v: Any?): Boolean = when (v) {
        null -> false
        is Boolean -> v
        is Long -> v != 0L
        is Double -> v != 0.0
        is String -> v.isNotEmpty()
        is List<*> -> v.isNotEmpty()
        is Map<*, *> -> v.isNotEmpty()
        else -> true
    }

    private fun toLong(v: Any?, lineNum: Int): Long = when (v) {
        is Long -> v
        is Int -> v.toLong()
        is Double -> v.toLong()
        is Boolean -> if (v) 1L else 0L
        is String -> v.trim().toLongOrNull() ?: throw PyRuntimeError("ValueError at line $lineNum: '$v' is not int")
        else -> throw PyRuntimeError("TypeError at line $lineNum: expected int")
    }

    private fun toDouble(v: Any?, lineNum: Int): Double = when (v) {
        is Double -> v
        is Long -> v.toDouble()
        is Int -> v.toDouble()
        is Boolean -> if (v) 1.0 else 0.0
        is String -> v.trim().toDoubleOrNull() ?: throw PyRuntimeError("ValueError at line $lineNum: '$v' is not float")
        else -> throw PyRuntimeError("TypeError at line $lineNum: expected number")
    }

    private fun formatValue(v: Any?): String = when (v) {
        null -> "None"
        is Boolean -> if (v) "True" else "False"
        is List<*> -> v.joinToString(", ", "[", "]") { formatRepr(it) }
        is Map<*, *> -> v.entries.joinToString(", ", "{", "}") { "${formatRepr(it.key)}: ${formatRepr(it.value)}" }
        else -> v.toString()
    }

    private fun formatRepr(v: Any?): String = if (v is String) "'$v'" else formatValue(v)

    private fun stripInlineComment(line: String): String {
        var inSingle = false
        var inDouble = false
        var escape = false
        for (i in line.indices) {
            val c = line[i]
            if (escape) { escape = false; continue }
            if (c == '\\') { escape = true; continue }
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (c == '#' && !inSingle && !inDouble) return line.substring(0, i)
        }
        return line
    }

    private fun unescapeString(s: String): String {
        return s.replace("\\n", "\n")
            .replace("\\t", "\t")
            .replace("\\r", "\r")
            .replace("\\\"", "\"")
            .replace("\\'", "'")
            .replace("\\\\", "\\")
    }

    private fun isSingleStringLiteral(expr: String): Boolean {
        val quote = expr.first()
        var escape = false
        for (i in 1 until expr.length - 1) {
            val c = expr[i]
            if (escape) { escape = false; continue }
            if (c == '\\') { escape = true; continue }
            if (c == quote) return false
        }
        return true
    }

    private fun stripOuterParens(expr: String): String {
        var cur = expr.trim()
        while (cur.startsWith("(") && cur.endsWith(")")) {
            if (findMatchingOpen(cur, cur.length - 1, '(', ')') == 0) {
                cur = cur.substring(1, cur.length - 1).trim()
            } else break
        }
        return cur
    }

    private fun findMatchingOpen(s: String, closeIdx: Int, openCh: Char, closeCh: Char): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in closeIdx downTo 0) {
            val c = s[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                if (c == closeCh) depth++
                else if (c == openCh) {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private fun findAssignmentEquals(stmt: String): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in stmt.indices) {
            val c = stmt[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> depth--
                    '=' -> if (depth == 0) {
                        val prev = stmt.getOrNull(i - 1)
                        val next = stmt.getOrNull(i + 1)
                        if (prev !in listOf('=', '!', '<', '>', '+', '-', '*', '/', '%') && next != '=') {
                            return i
                        }
                    }
                }
            }
        }
        return -1
    }

    private fun findTopLevelOperator(expr: String, op: String): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        var i = 0
        while (i <= expr.length - op.length) {
            val c = expr[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> depth--
                }
                if (depth == 0 && expr.startsWith(op, i)) {
                    if (op == "<" || op == ">") {
                        if (expr.getOrNull(i + 1) == '=') { i++; continue }
                    }
                    return i
                }
            }
            i++
        }
        return -1
    }

    private fun findTopLevelKeyword(expr: String, keyword: String): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in 0..expr.length - keyword.length) {
            val c = expr[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> depth--
                }
                if (depth == 0 && expr.startsWith(keyword, i)) {
                    val beforeOk = i == 0 || expr[i - 1].isWhitespace() || expr[i - 1] == ')'
                    val afterIdx = i + keyword.length
                    val afterOk = afterIdx == expr.length || expr[afterIdx].isWhitespace() || expr[afterIdx] == '('
                    if (beforeOk && afterOk) return i
                }
            }
        }
        return -1
    }

    private fun findLastTopLevelAddSub(expr: String): Pair<Int, Char>? {
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in expr.length - 1 downTo 1) {
            val c = expr[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    ')', ']', '}' -> depth++
                    '(', '[', '{' -> depth--
                    '+', '-' -> if (depth == 0) {
                        val prev = expr.substring(0, i).trimEnd().lastOrNull()
                        if (prev != null && prev !in listOf('+', '-', '*', '/', '%', '(', '[', ',', '=', '<', '>', 'e', 'E')) {
                            return i to c
                        }
                    }
                }
            }
        }
        return null
    }

    private fun findLastTopLevelMulDiv(expr: String): Pair<Int, String>? {
        var depth = 0
        var inSingle = false
        var inDouble = false
        var i = expr.length - 1
        while (i >= 1) {
            val c = expr[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    ')', ']', '}' -> depth++
                    '(', '[', '{' -> depth--
                    '/' -> if (depth == 0) {
                        return if (expr.getOrNull(i - 1) == '/') (i - 1) to "//" else i to "/"
                    }
                    '*' -> if (depth == 0) {
                        if (expr.getOrNull(i - 1) == '*') { i -= 2; continue }
                        return i to "*"
                    }
                    '%' -> if (depth == 0) return i to "%"
                }
            }
            i--
        }
        return null
    }

    private fun findTopLevelChar(s: String, target: Char): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in s.indices) {
            val c = s[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> depth--
                }
                if (depth == 0 && c == target) return i
            }
        }
        return -1
    }

    private fun findLastTopLevelChar(s: String, target: Char): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in s.length - 1 downTo 0) {
            val c = s[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    ')', ']', '}' -> depth++
                    '(', '[', '{' -> depth--
                }
                if (depth == 0 && c == target) return i
            }
        }
        return -1
    }

    private fun splitTopLevel(s: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        var depth = 0
        var inSingle = false
        var inDouble = false
        var start = 0
        for (i in s.indices) {
            val c = s[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (!inSingle && !inDouble) {
                when (c) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> depth--
                }
                if (depth == 0 && c == delimiter) {
                    result.add(s.substring(start, i).trim())
                    start = i + 1
                }
            }
        }
        val tail = s.substring(start).trim()
        if (tail.isNotEmpty()) result.add(tail)
        return result
    }
}
