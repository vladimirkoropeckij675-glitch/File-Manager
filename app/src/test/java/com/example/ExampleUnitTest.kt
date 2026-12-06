package com.example

import com.example.core.ApexPythonEngine
import com.example.core.ApkSignerEngine
import com.example.core.ApkToolsEngine
import com.example.core.AxmlCodec
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExampleUnitTest {

    @Test
    fun builtInPythonEngineExecutesRecursionAndHashlib() = runTest {
        val res = ApexPythonEngine.executeCode(
            code = """
                import hashlib
                def fact(n):
                    if n <= 1:
                        return 1
                    return n * fact(n - 1)
                h = hashlib.sha256("ApexMods".encode()).hexdigest()
                print("ApexMods:", fact(6), len(h))
            """.trimIndent(),
            workingDir = System.getProperty("java.io.tmpdir") ?: "/tmp"
        )
        assertEquals(0, res.exitCode)
        assertEquals("ApexMods: 720 64", res.output)
    }

    @Test
    fun axmlEncodeDecodeAndNdkApkBuildSignVerifyWorkEndToEnd() = runTest {
        val tmpRoot = File(System.getProperty("java.io.tmpdir"), "apex_unit_${System.currentTimeMillis()}").apply { mkdirs() }
        val projectsDir = File(tmpRoot, "Projects").apply { mkdirs() }
        val buildsDir = File(tmpRoot, "Builds").apply { mkdirs() }

        val project = ApkToolsEngine.createNdkProject(
            projectsRoot = projectsDir,
            projectName = "DemoNDK",
            packageName = "com.apexmods.demondk",
            nativeLibName = "demolib"
        ).getOrThrow()

        val built = ApkToolsEngine.buildNdkAndApk(
            projectDirPath = project.absolutePath,
            outputDirPath = buildsDir.absolutePath,
            targetAbi = "arm64-v8a",
            signerName = "ApexMods"
        ).getOrThrow()

        val apkFile = File(built.outputApkPath)
        assertTrue(apkFile.exists() && apkFile.length() > 500)

        val report = ApkToolsEngine.inspectApk(apkFile.absolutePath).getOrThrow()
        assertEquals("com.apexmods.demondk", report.packageName)
        assertTrue(report.isSigned)
        assertTrue(report.nativeAbis.contains("arm64-v8a"))

        val verify = ApkSignerEngine.verifySignature(apkFile.absolutePath)
        assertTrue(verify.contains("SIGNED"))

        val axml = AxmlCodec.encodeSimpleManifestAxml("com.apexmods.test", "TestApp")
        val decoded = AxmlCodec.decodeAxml(axml)
        assertEquals("com.apexmods.test", decoded.packageName)

        tmpRoot.deleteRecursively()
    }
}
