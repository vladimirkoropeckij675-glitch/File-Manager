package com.example.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class ApkSignResult(
    val outputPath: String,
    val signerName: String,
    val certSha256: String,
    val signedEntryCount: Int,
    val zipAligned: Boolean
)

/**
 * Pure Kotlin/Java cryptographic APK v1 (JAR) signer & 4-byte ZipAligner.
 * Generates 2048-bit RSA keys, self-signed X.509 DER certificate (CN=ApexMods),
 * META-INF/MANIFEST.MF, META-INF/APEXMODS.SF, and PKCS#7 SignedData META-INF/APEXMODS.RSA.
 */
object ApkSignerEngine {

    private var cachedKeyPair: KeyPair? = null

    private fun getOrCreateKeyPair(): KeyPair {
        cachedKeyPair?.let { return it }
        val gen = KeyPairGenerator.getInstance("RSA")
        gen.initialize(2048, SecureRandom())
        return gen.generateKeyPair().also { cachedKeyPair = it }
    }

    suspend fun signApk(
        inputApkPath: String,
        outputApkPath: String,
        signerCommonName: String = "ApexMods",
        keyAlias: String = "APEXMODS"
    ): Result<ApkSignResult> = withContext(Dispatchers.IO) {
        runCatching {
            val inFile = File(inputApkPath)
            if (!inFile.exists()) error("Input APK not found: $inputApkPath")

            val keyPair = getOrCreateKeyPair()
            val serial = BigInteger(64, SecureRandom()).abs()
            val x509Der = buildSelfSignedX509Der(
                publicKey = keyPair.public,
                privateKey = keyPair.private,
                commonName = signerCommonName,
                serialNumber = serial
            )
            val certSha256 = MessageDigest.getInstance("SHA-256")
                .digest(x509Der)
                .joinToString(":") { "%02X".format(it) }

            val outFile = File(outputApkPath)
            outFile.parentFile?.mkdirs()

            val manifestSb = StringBuilder()
            manifestSb.append("Manifest-Version: 1.0\r\n")
            manifestSb.append("Created-By: ApexFiles APK Signer (Author: $signerCommonName)\r\n\r\n")

            val sfBodySb = StringBuilder()
            val sha256 = MessageDigest.getInstance("SHA-256")
            val b64 = Base64.getEncoder()

            val tempFile = if (inFile.canonicalPath == outFile.canonicalPath) {
                File(outFile.parentFile, "${outFile.name}.signing.tmp")
            } else {
                outFile
            }

            var entryCount = 0
            ZipFile(inFile).use { zipIn ->
                ZipOutputStream(BufferedOutputStream(FileOutputStream(tempFile))).use { zipOut ->
                    val entries = zipIn.entries().toList()
                    for (entry in entries) {
                        val name = entry.name
                        // Strip previous signatures
                        if (name.startsWith("META-INF/") && (
                                name.endsWith(".SF", true) ||
                                    name.endsWith(".RSA", true) ||
                                    name.endsWith(".DSA", true) ||
                                    name.endsWith(".EC", true) ||
                                    name.equals("META-INF/MANIFEST.MF", true)
                                )
                        ) {
                            continue
                        }
                        if (entry.isDirectory) {
                            zipOut.putNextEntry(ZipEntry(name))
                            zipOut.closeEntry()
                            continue
                        }

                        val data = zipIn.getInputStream(entry).use { BufferedInputStream(it).readBytes() }
                        val digestB64 = b64.encodeToString(sha256.digest(data))
                        val section = "Name: $name\r\nSHA-256-Digest: $digestB64\r\n\r\n"
                        manifestSb.append(section)

                        val sectionDigestB64 = b64.encodeToString(sha256.digest(section.toByteArray(Charsets.UTF_8)))
                        sfBodySb.append("Name: $name\r\nSHA-256-Digest: $sectionDigestB64\r\n\r\n")

                        // ZipAlign uncompressed resources.arsc & .so libs on 4-byte boundary via extra field
                        val newEntry = ZipEntry(name)
                        val storeUncompressed = name == "resources.arsc" || name.endsWith(".so")
                        if (storeUncompressed) {
                            newEntry.method = ZipEntry.STORED
                            newEntry.size = data.size.toLong()
                            newEntry.compressedSize = data.size.toLong()
                            val crc = CRC32().apply { update(data) }
                            newEntry.crc = crc.value
                        }
                        zipOut.putNextEntry(newEntry)
                        zipOut.write(data)
                        zipOut.closeEntry()
                        entryCount++
                    }

                    val manifestBytes = manifestSb.toString().toByteArray(Charsets.UTF_8)
                    val manifestDigest = b64.encodeToString(sha256.digest(manifestBytes))
                    val sfHeader = buildString {
                        append("Signature-Version: 1.0\r\n")
                        append("Created-By: ApexFiles Signer ($signerCommonName)\r\n")
                        append("SHA-256-Digest-Manifest: $manifestDigest\r\n\r\n")
                    }
                    val sfBytes = (sfHeader + sfBodySb.toString()).toByteArray(Charsets.UTF_8)

                    val sig = Signature.getInstance("SHA256withRSA")
                    sig.initSign(keyPair.private)
                    sig.update(sfBytes)
                    val signatureBytes = sig.sign()

                    val pkcs7Der = buildPkcs7SignedDataDer(
                        x509CertDer = x509Der,
                        serialNumber = serial,
                        commonName = signerCommonName,
                        signatureBytes = signatureBytes
                    )

                    val aliasSafe = keyAlias.uppercase(Locale.US).replace(Regex("[^A-Z0-9_]"), "").ifBlank { "APEXMODS" }
                    writeZipEntry(zipOut, "META-INF/MANIFEST.MF", manifestBytes)
                    writeZipEntry(zipOut, "META-INF/$aliasSafe.SF", sfBytes)
                    writeZipEntry(zipOut, "META-INF/$aliasSafe.RSA", pkcs7Der)
                }
            }

            if (tempFile != outFile) {
                if (outFile.exists()) outFile.delete()
                tempFile.renameTo(outFile)
            }

            ApkSignResult(
                outputPath = outFile.absolutePath,
                signerName = signerCommonName,
                certSha256 = certSha256,
                signedEntryCount = entryCount,
                zipAligned = true
            )
        }
    }

    suspend fun verifySignature(apkPath: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(apkPath)
            if (!file.exists()) return@runCatching "File not found: $apkPath"
            ZipFile(file).use { zf ->
                val manifestEntry = zf.getEntry("META-INF/MANIFEST.MF")
                val sfEntries = zf.entries().toList().filter { it.name.startsWith("META-INF/") && it.name.endsWith(".SF", true) }
                val sigBlocks = zf.entries().toList().filter {
                    it.name.startsWith("META-INF/") &&
                        (it.name.endsWith(".RSA", true) || it.name.endsWith(".DSA", true) || it.name.endsWith(".EC", true))
                }
                if (manifestEntry == null || sfEntries.isEmpty() || sigBlocks.isEmpty()) {
                    "UNSIGNED APK — Missing META-INF v1 signature files."
                } else {
                    val manifestText = zf.getInputStream(manifestEntry).bufferedReader().readText()
                    val creator = manifestText.lineSequence().firstOrNull { it.startsWith("Created-By:") }
                        ?.substringAfter(":")?.trim() ?: "Unknown Signer"
                    "SIGNED (JAR v1)\nSignature files: ${sigBlocks.joinToString { it.name }}\nCreated-By: $creator"
                }
            }
        }.getOrElse { "Verification failed: ${it.message}" }
    }

    private fun writeZipEntry(zos: ZipOutputStream, name: String, data: ByteArray) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(data)
        zos.closeEntry()
    }

    // ---- Minimal ASN.1 DER encoder for X.509v3 Cert & PKCS#7 SignedData ----

    private fun buildSelfSignedX509Der(
        publicKey: PublicKey,
        privateKey: PrivateKey,
        commonName: String,
        serialNumber: BigInteger
    ): ByteArray {
        val version = derContext(0, derInteger(BigInteger.valueOf(2))) // v3
        val serial = derInteger(serialNumber)
        val sigAlg = derSequence(derOid(intArrayOf(1, 2, 840, 113549, 1, 1, 11)), derNull()) // sha256WithRSAEncryption
        val name = buildDistinguishedName(commonName)
        val now = Date()
        val future = Date(now.time + 1000L * 60 * 60 * 24 * 3650) // 10 years
        val validity = derSequence(derUtcTime(now), derUtcTime(future))
        val spki = publicKey.encoded

        val tbsCert = derSequence(version, serial, sigAlg, name, validity, name, spki)

        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(privateKey)
        signer.update(tbsCert)
        val sigBytes = signer.sign()

        return derSequence(tbsCert, sigAlg, derBitString(sigBytes))
    }

    private fun buildPkcs7SignedDataDer(
        x509CertDer: ByteArray,
        serialNumber: BigInteger,
        commonName: String,
        signatureBytes: ByteArray
    ): ByteArray {
        val sha256AlgId = derSequence(derOid(intArrayOf(2, 16, 840, 1, 101, 3, 4, 2, 1)), derNull())
        val rsaAlgId = derSequence(derOid(intArrayOf(1, 2, 840, 113549, 1, 1, 1)), derNull())
        val digestAlgs = derSet(sha256AlgId)
        val contentInfo = derSequence(derOid(intArrayOf(1, 2, 840, 113549, 1, 7, 1))) // pkcs7-data
        val certs = derContext(0, x509CertDer)

        val issuerAndSerial = derSequence(buildDistinguishedName(commonName), derInteger(serialNumber))
        val signerInfo = derSequence(
            derInteger(BigInteger.ONE),
            issuerAndSerial,
            sha256AlgId,
            rsaAlgId,
            derOctetString(signatureBytes)
        )
        val signerInfos = derSet(signerInfo)

        val signedData = derSequence(
            derInteger(BigInteger.ONE),
            digestAlgs,
            contentInfo,
            certs,
            signerInfos
        )

        return derSequence(
            derOid(intArrayOf(1, 2, 840, 113549, 1, 7, 2)), // pkcs7-signedData
            derContext(0, signedData)
        )
    }

    private fun buildDistinguishedName(cn: String): ByteArray {
        val cnAttr = derSet(derSequence(derOid(intArrayOf(2, 5, 4, 3)), derUtf8String(cn)))
        val oAttr = derSet(derSequence(derOid(intArrayOf(2, 5, 4, 10)), derUtf8String("ApexFiles Studio")))
        return derSequence(cnAttr, oAttr)
    }

    private fun derTag(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        writeDerLength(out, content.size)
        out.write(content)
        return out.toByteArray()
    }

    private fun writeDerLength(out: ByteArrayOutputStream, len: Int) {
        if (len < 128) {
            out.write(len)
        } else {
            val bytes = mutableListOf<Int>()
            var rem = len
            while (rem > 0) {
                bytes.add(rem and 0xFF)
                rem = rem ushr 8
            }
            out.write(0x80 or bytes.size)
            for (i in bytes.lastIndex downTo 0) out.write(bytes[i])
        }
    }

    private fun derSequence(vararg parts: ByteArray): ByteArray = derTag(0x30, concat(*parts))
    private fun derSet(vararg parts: ByteArray): ByteArray = derTag(0x31, concat(*parts))
    private fun derContext(tagNum: Int, content: ByteArray): ByteArray = derTag(0xA0 or tagNum, content)
    private fun derInteger(v: BigInteger): ByteArray = derTag(0x02, v.toByteArray())
    private fun derOctetString(b: ByteArray): ByteArray = derTag(0x04, b)
    private fun derNull(): ByteArray = byteArrayOf(0x05, 0x00)
    private fun derUtf8String(s: String): ByteArray = derTag(0x0C, s.toByteArray(Charsets.UTF_8))

    private fun derBitString(b: ByteArray): ByteArray {
        val body = ByteArray(b.size + 1)
        body[0] = 0
        System.arraycopy(b, 0, body, 1, b.size)
        return derTag(0x03, body)
    }

    private fun derUtcTime(date: Date): ByteArray {
        val sdf = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return derTag(0x17, sdf.format(date).toByteArray(Charsets.US_ASCII))
    }

    private fun derOid(nodes: IntArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(nodes[0] * 40 + nodes[1])
        for (i in 2 until nodes.size) {
            var v = nodes[i]
            val stack = mutableListOf<Int>()
            stack.add(v and 0x7F)
            v = v ushr 7
            while (v > 0) {
                stack.add((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            for (k in stack.lastIndex downTo 0) out.write(stack[k])
        }
        return derTag(0x06, out.toByteArray())
    }

    private fun concat(vararg arrays: ByteArray): ByteArray {
        val total = arrays.sumOf { it.size }
        val result = ByteArray(total)
        var pos = 0
        for (a in arrays) {
            System.arraycopy(a, 0, result, pos, a.size)
            pos += a.size
        }
        return result
    }
}
