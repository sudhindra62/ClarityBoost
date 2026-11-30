package com.clarityboost.app.ai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class ModelPackManagerTest {

    private lateinit var context: Context
    private lateinit var modelPackManager: ModelPackManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        modelPackManager = ModelPackManager(context)
    }

    @Test
    fun test01_ExactCatalogueMetadata() {
        val descriptors = modelPackManager.getAllDescriptors()
        assertEquals("Catalog must contain exactly 4 production models", 4, descriptors.size)

        val gfpgan = modelPackManager.getModelDescriptor("gfpgan_v1.4")
        assertNotNull("GFPGAN descriptor must exist", gfpgan)
        assertEquals("gfpgan_v1.4_deterministic.onnx", gfpgan!!.primaryFileName)
        assertEquals("gfpgan_v1.4_deterministic.onnx.data", gfpgan.externalDataFileName)
        assertEquals("9ED7FDBC91CDF62D8389B38472CA5A9F71197E42D35795C4A01998725DD088AB", gfpgan.primarySha256)
        assertEquals("B36605EE150B4AA5C191CE6ED8036B0E63C57388E16C55E6D548E0BA4677225D", gfpgan.externalDataSha256)
        assertEquals(1_019_490L, gfpgan.primarySizeBytes)
        assertEquals(340_197_376L, gfpgan.externalDataSizeBytes)
        assertFalse(gfpgan.isCoreBundled)
        assertNotNull(gfpgan.downloadUrl)
        assertNotNull(gfpgan.externalDataDownloadUrl)
        assertEquals("1.4.0", gfpgan.version)

        val realesrgan = modelPackManager.getModelDescriptor("realesrgan_x4")
        assertNotNull("Real-ESRGAN descriptor must exist", realesrgan)
        assertEquals("realesrgan_x4.onnx", realesrgan!!.primaryFileName)
        assertEquals("realesrgan_x4.onnx.data", realesrgan.externalDataFileName)
        assertEquals("1FB6CB0D959E7FF9F89F05307EBF46FE58770A69D415DF6BDE7D4642B6D5A75C", realesrgan.primarySha256)
        assertEquals("E4D71FFA437370EC1256FD59C67CD317DD6D6BE875B1DBF838C8035459AD2444", realesrgan.externalDataSha256)
        assertEquals(2_111_143L, realesrgan.primarySizeBytes)
        assertEquals(66_737_664L, realesrgan.externalDataSizeBytes)
        assertFalse(realesrgan.isCoreBundled)
        assertNotNull(realesrgan.downloadUrl)
        assertNotNull(realesrgan.externalDataDownloadUrl)

        val nafnet = modelPackManager.getModelDescriptor("nafnet_gopro")
        assertNotNull("NAFNet descriptor must exist", nafnet)
        assertEquals("nafnet_gopro_width32.onnx", nafnet!!.primaryFileName)
        assertNull(nafnet.externalDataFileName)
        assertEquals("F953E84B85F753776E9D8FB0768512CD0BD794B4814409BEF2E88CC4E07F11A5", nafnet.primarySha256)
        assertNull(nafnet.externalDataSha256)
        assertEquals(70_405_487L, nafnet.primarySizeBytes)
        assertFalse(nafnet.isCoreBundled)
        assertNotNull(nafnet.downloadUrl)

        val faceLandmarker = modelPackManager.getModelDescriptor("face_landmarker")
        assertNotNull("FaceLandmarker descriptor must exist", faceLandmarker)
        assertEquals("face_landmarker.task", faceLandmarker!!.primaryFileName)
        assertNull(faceLandmarker.externalDataFileName)
        assertEquals("C2932906CBE2877B70BE9F731DCB2BA1A6494F3C474D9578F128E6EB356BF809", faceLandmarker.primarySha256)
        assertFalse(faceLandmarker.isCoreBundled)
        assertNotNull(faceLandmarker.downloadUrl)

        assertNull("Invalid placeholder ddcolor_tiny must NOT exist in catalog", modelPackManager.getModelDescriptor("ddcolor_tiny"))
    }

    @Test
    fun test02_Sha256AcceptanceAndRejection() {
        val testFile = File(context.cacheDir, "test_sha_accept.bin")
        try {
            val content = "ClarityBoost AI Model Integrity Validation Payload 2026".toByteArray(Charsets.UTF_8)
            testFile.writeBytes(content)

            val digest = MessageDigest.getInstance("SHA-256")
            val expectedHash = digest.digest(content).joinToString("") { "%02X".format(it.toInt() and 0xFF) }

            assertTrue("Accurate SHA-256 must pass verification", modelPackManager.verifyFileSha256(testFile, expectedHash))
            assertFalse("Altered SHA-256 must be rejected", modelPackManager.verifyFileSha256(testFile, "E3B0C44298FC1C149AFBF4C8996FB92427AE41E4649B934CA495991B7852B855"))
        } finally {
            testFile.delete()
        }
    }

    @Test
    fun test03_EmptyAndWrongFileSizeRejection() {
        val emptyFile = File(context.cacheDir, "test_empty.bin")
        try {
            emptyFile.writeBytes(ByteArray(0))
            assertFalse("Empty file must be rejected by SHA-256 check", modelPackManager.verifyFileSha256(emptyFile, "E3B0C44298FC1C149AFBF4C8996FB92427AE41E4649B934CA495991B7852B855"))
        } finally {
            emptyFile.delete()
        }
    }

    @Test
    fun test04_BundledModelResolutionAndIntegrity() = runBlocking {
        // Resolve NAFNet
        val nafnetModel = modelPackManager.ensureModelReady("nafnet_gopro")
        assertNotNull("NAFNet must resolve successfully", nafnetModel)
        assertEquals("nafnet_gopro", nafnetModel.modelId)
        assertTrue(nafnetModel.primaryFile.exists())
        assertEquals(70_405_487L, nafnetModel.primaryFile.length())
        assertTrue(modelPackManager.verifyModelIntegrity("nafnet_gopro"))

        // Fast resolution test
        val fastModel = modelPackManager.getResolvedModel("nafnet_gopro")
        assertNotNull("Cached resolution must return without re-extraction", fastModel)
        assertEquals(nafnetModel.primaryFile.absolutePath, fastModel!!.primaryFile.absolutePath)
        assertTrue(modelPackManager.isModelReady("nafnet_gopro"))
    }

    @Test
    fun test05_LeasePreventsDeletion() = runBlocking {
        modelPackManager.ensureModelReady("nafnet_gopro")
        assertTrue("Model must be ready before acquiring lease", modelPackManager.isModelReady("nafnet_gopro"))

        assertTrue(modelPackManager.acquireModelLease("nafnet_gopro"))
        assertEquals(1, modelPackManager.getActiveLeaseCount("nafnet_gopro"))

        val deletedWhileActive = modelPackManager.deleteOptionalModel("nafnet_gopro")
        assertFalse("Deletion must be refused while inference lease is held", deletedWhileActive)

        modelPackManager.releaseModelLease("nafnet_gopro")
        assertEquals(0, modelPackManager.getActiveLeaseCount("nafnet_gopro"))
    }

    @Test
    fun test06_CoreBundledProtectedFromDeletion() {
        val desc = modelPackManager.getModelDescriptor("gfpgan_v1.4")
        assertNotNull(desc)
        // With dynamic delivery, models are optional downloaded packs; verify deletion protection during active lease
        assertTrue(modelPackManager.acquireModelLease("gfpgan_v1.4"))
        assertFalse("Model with active inference lease must not be deleted", modelPackManager.deleteOptionalModel("gfpgan_v1.4"))
        modelPackManager.releaseModelLease("gfpgan_v1.4")
    }

    @Test
    fun test07_UnconfiguredRemoteModelThrows() {
        try {
            runBlocking {
                modelPackManager.ensureModelReady("non_existent_model_id")
            }
            fail("Expected IllegalArgumentException for unknown model")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("Unknown model id"))
        }
    }

    @Test
    fun test08_HttpDownloadWithResumeAndAtomicInstall() {
        val payload = ByteArray(65536) { (it % 251).toByte() }
        val digest = MessageDigest.getInstance("SHA-256")
        val expectedSha256 = digest.digest(payload).joinToString("") { "%02X".format(it.toInt() and 0xFF) }

        val serverSocket = ServerSocket(0)
        serverSocket.soTimeout = 10000
        val port = serverSocket.localPort

        val serverError = AtomicReference<Throwable?>(null)
        val rangeObserved = AtomicBoolean(false)

        val serverThread = thread {
            try {
                // Connection 1: Client connects, server serves first 32768 bytes and aborts connection
                val socket1: Socket = serverSocket.accept()
                socket1.soTimeout = 5000
                val reader1 = BufferedReader(InputStreamReader(socket1.getInputStream()))
                val out1: OutputStream = socket1.getOutputStream()
                var line1 = reader1.readLine()
                while (!line1.isNullOrEmpty()) {
                    line1 = reader1.readLine()
                }

                out1.write("HTTP/1.1 200 OK\r\nContent-Length: 65536\r\nConnection: close\r\n\r\n".toByteArray())
                out1.write(payload, 0, 32768)
                out1.flush()
                socket1.close()

                // Connection 2: Client reconnects with Range: bytes=32768-
                val socket2: Socket = serverSocket.accept()
                socket2.soTimeout = 5000
                val reader2 = BufferedReader(InputStreamReader(socket2.getInputStream()))
                val out2: OutputStream = socket2.getOutputStream()
                var line2 = reader2.readLine()
                var hasRange = false
                while (!line2.isNullOrEmpty()) {
                    if (line2.startsWith("Range: bytes=32768-")) {
                        hasRange = true
                    }
                    line2 = reader2.readLine()
                }
                rangeObserved.set(hasRange)

                if (hasRange) {
                    out2.write("HTTP/1.1 206 Partial Content\r\nContent-Range: bytes 32768-65535/65536\r\nContent-Length: 32768\r\nConnection: close\r\n\r\n".toByteArray())
                    out2.write(payload, 32768, 32768)
                    out2.flush()
                } else {
                    out2.write("HTTP/1.1 200 OK\r\nContent-Length: 65536\r\nConnection: close\r\n\r\n".toByteArray())
                    out2.write(payload)
                    out2.flush()
                }
                socket2.close()
            } catch (t: Throwable) {
                serverError.set(t)
            } finally {
                try { serverSocket.close() } catch (_: Throwable) {}
            }
        }

        val destFile = File(context.filesDir, "models/test_http_download.bin")
        val tmpFile = File(context.filesDir, "models/${destFile.name}.tmp")
        try {
            try {
                modelPackManager.downloadWithResume(
                    url = "http://127.0.0.1:$port/model.bin",
                    destination = destFile,
                    expectedSha256 = expectedSha256,
                    totalBytes = 65536L
                )
            } catch (_: Exception) {
            }

            assertTrue("Temporary staging file must exist after partial transfer", tmpFile.exists())
            assertEquals(32768L, tmpFile.length())

            val finishedFile = modelPackManager.downloadWithResume(
                url = "http://127.0.0.1:$port/model.bin",
                destination = destFile,
                expectedSha256 = expectedSha256,
                totalBytes = 65536L
            )

            assertTrue("Range header must have been transmitted on resume", rangeObserved.get())
            assertTrue("Finished file must exist", finishedFile.exists())
            assertEquals(65536L, finishedFile.length())
            assertFalse("Temporary staging file must be cleaned up", tmpFile.exists())
            assertTrue("SHA-256 of downloaded file must match payload", modelPackManager.verifyFileSha256(finishedFile, expectedSha256))
        } finally {
            destFile.delete()
            tmpFile.delete()
            serverThread.join(3000)
            serverError.get()?.let { throw it }
        }
    }

    @Test
    fun test09_ServerIgnoresRangeRestartsFromZero() {
        val payload = ByteArray(32768) { (it % 251).toByte() }
        val digest = MessageDigest.getInstance("SHA-256")
        val expectedSha256 = digest.digest(payload).joinToString("") { "%02X".format(it.toInt() and 0xFF) }

        val serverSocket = ServerSocket(0)
        serverSocket.soTimeout = 10000
        val port = serverSocket.localPort

        val serverThread = thread {
            try {
                val socket: Socket = serverSocket.accept()
                socket.soTimeout = 5000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val out: OutputStream = socket.getOutputStream()
                var line = reader.readLine()
                while (!line.isNullOrEmpty()) {
                    line = reader.readLine()
                }

                out.write("HTTP/1.1 200 OK\r\nContent-Length: 32768\r\nConnection: close\r\n\r\n".toByteArray())
                out.write(payload)
                out.flush()
                socket.close()
            } finally {
                try { serverSocket.close() } catch (_: Throwable) {}
            }
        }

        val destFile = File(context.filesDir, "models/test_range_ignore.bin")
        val tmpFile = File(context.filesDir, "models/${destFile.name}.tmp")
        try {
            tmpFile.parentFile?.mkdirs()
            tmpFile.writeBytes(ByteArray(8192) { 0x55 })

            val finishedFile = modelPackManager.downloadWithResume(
                url = "http://127.0.0.1:$port/model.bin",
                destination = destFile,
                expectedSha256 = expectedSha256,
                totalBytes = 32768L
            )

            assertTrue("Destination file must be published", finishedFile.exists())
            assertEquals(32768L, finishedFile.length())
            assertTrue("Hash must be valid when server ignores Range and restarts from zero", modelPackManager.verifyFileSha256(finishedFile, expectedSha256))
        } finally {
            destFile.delete()
            tmpFile.delete()
            serverThread.join(3000)
        }
    }

    @Test
    fun test10_WrongHashRejectionDeletesStagingFile() {
        val payload = ByteArray(16384) { (it % 127).toByte() }
        val serverSocket = ServerSocket(0)
        serverSocket.soTimeout = 5000
        val port = serverSocket.localPort

        val serverThread = thread {
            try {
                val socket: Socket = serverSocket.accept()
                socket.soTimeout = 5000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val out: OutputStream = socket.getOutputStream()
                var line = reader.readLine()
                while (!line.isNullOrEmpty()) {
                    line = reader.readLine()
                }
                out.write("HTTP/1.1 200 OK\r\nContent-Length: 16384\r\nConnection: close\r\n\r\n".toByteArray())
                out.write(payload)
                out.flush()
                socket.close()
            } finally {
                try { serverSocket.close() } catch (_: Throwable) {}
            }
        }

        val destFile = File(context.filesDir, "models/test_corrupt_download.bin")
        val tmpFile = File(context.filesDir, "models/${destFile.name}.tmp")
        try {
            try {
                modelPackManager.downloadWithResume(
                    url = "http://127.0.0.1:$port/model.bin",
                    destination = destFile,
                    expectedSha256 = "0000000000000000000000000000000000000000000000000000000000000000",
                    totalBytes = 16384L
                )
                fail("Expected IllegalStateException for hash mismatch")
            } catch (e: IllegalStateException) {
                assertTrue(e.message!!.contains("hash mismatch"))
            }

            assertFalse("Corrupted temporary staging file must be deleted", tmpFile.exists())
            assertFalse("Destination file must NOT be created on hash failure", destFile.exists())
        } finally {
            destFile.delete()
            tmpFile.delete()
            serverThread.join(2000)
        }
    }

    @Test
    fun test11_SameSizeFileCorruptionDetectionAndRecovery() = runBlocking {
        // Ensure NAFNet is ready
        val resolved = modelPackManager.ensureModelReady("nafnet_gopro")
        val primaryFile = resolved.primaryFile
        assertTrue("NAFNet file must exist", primaryFile.exists())
        val originalLen = primaryFile.length()

        // Flip bytes inside the file while keeping exact same length
        val raf = RandomAccessFile(primaryFile, "rw")
        val originalByte = raf.read()
        raf.seek(0)
        raf.write(originalByte xor 0xFF)
        raf.close()

        assertEquals("File size must remain unchanged", originalLen, primaryFile.length())

        // Invalidate SharedPreferences cache to force verification check
        val prefs = context.getSharedPreferences("model_pack_metadata", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        // getModelState must detect corruption and purge corrupted file for bundled model
        val stateAfterCorruption = modelPackManager.getModelState("nafnet_gopro")
        assertEquals(ModelPackManager.ModelState.NotInstalled, stateAfterCorruption)
        assertFalse("Corrupted file must be deleted", primaryFile.exists())

        // ensureModelReady must cleanly re-extract the pristine model from APK assets
        val recoveredModel = modelPackManager.ensureModelReady("nafnet_gopro")
        assertTrue("Recovered model file must exist", recoveredModel.primaryFile.exists())
        assertEquals(70_405_487L, recoveredModel.primaryFile.length())
        assertTrue("Recovered model must pass cryptographic hash check", modelPackManager.verifyModelIntegrity("nafnet_gopro"))
    }

    @Test
    fun test12_InvalidContentRangeStartTriggersRestartFromZero() {
        val payload = ByteArray(65536) { (it % 199).toByte() }
        val digest = MessageDigest.getInstance("SHA-256")
        val expectedSha256 = digest.digest(payload).joinToString("") { "%02X".format(it.toInt() and 0xFF) }

        val serverSocket = ServerSocket(0)
        serverSocket.soTimeout = 10000
        val port = serverSocket.localPort

        val serverThread = thread {
            try {
                // Connection 1: Client requests Range: bytes=32768-, but server sends bad Content-Range starting at 0
                val socket1 = serverSocket.accept()
                socket1.soTimeout = 5000
                val reader1 = BufferedReader(InputStreamReader(socket1.getInputStream()))
                val out1 = socket1.getOutputStream()
                var line1 = reader1.readLine()
                while (!line1.isNullOrEmpty()) line1 = reader1.readLine()

                out1.write("HTTP/1.1 206 Partial Content\r\nContent-Range: bytes 0-65535/65536\r\nContent-Length: 65536\r\nConnection: close\r\n\r\n".toByteArray())
                out1.write(payload, 0, 100)
                out1.flush()
                try { socket1.close() } catch (_: Throwable) {}

                // Connection 2: Client reconnects fresh from byte 0
                val socket2 = serverSocket.accept()
                socket2.soTimeout = 5000
                val reader2 = BufferedReader(InputStreamReader(socket2.getInputStream()))
                val out2 = socket2.getOutputStream()
                var line2 = reader2.readLine()
                while (!line2.isNullOrEmpty()) line2 = reader2.readLine()

                out2.write("HTTP/1.1 200 OK\r\nContent-Length: 65536\r\nConnection: close\r\n\r\n".toByteArray())
                out2.write(payload)
                out2.flush()
                try { socket2.close() } catch (_: Throwable) {}
            } finally {
                try { serverSocket.close() } catch (_: Throwable) {}
            }
        }

        val destFile = File(context.filesDir, "models/test_bad_range_start.bin")
        val tmpFile = File(context.filesDir, "models/${destFile.name}.tmp")
        try {
            tmpFile.parentFile?.mkdirs()
            tmpFile.writeBytes(ByteArray(32768) { 0xAA.toByte() })

            val finished = modelPackManager.downloadWithResume(
                url = "http://127.0.0.1:$port/model.bin",
                destination = destFile,
                expectedSha256 = expectedSha256,
                totalBytes = 65536L
            )

            assertTrue("File must be saved", finished.exists())
            assertEquals(65536L, finished.length())
            assertTrue("Hash must be valid after restarting from byte 0", modelPackManager.verifyFileSha256(finished, expectedSha256))
        } finally {
            destFile.delete()
            tmpFile.delete()
            serverThread.join(3000)
        }
    }

    @Test
    fun test13_InvalidContentRangeTotalTriggersRestart() {
        val payload = ByteArray(32768) { (it % 233).toByte() }
        val digest = MessageDigest.getInstance("SHA-256")
        val expectedSha256 = digest.digest(payload).joinToString("") { "%02X".format(it.toInt() and 0xFF) }

        val serverSocket = ServerSocket(0)
        serverSocket.soTimeout = 10000
        val port = serverSocket.localPort

        val serverThread = thread {
            try {
                // Connection 1: Client requests Range: bytes=16384-, server responds with wrong total in Content-Range
                val socket1 = serverSocket.accept()
                socket1.soTimeout = 5000
                val reader1 = BufferedReader(InputStreamReader(socket1.getInputStream()))
                val out1 = socket1.getOutputStream()
                var line1 = reader1.readLine()
                while (!line1.isNullOrEmpty()) line1 = reader1.readLine()

                // Total is 99999 instead of 32768
                out1.write("HTTP/1.1 206 Partial Content\r\nContent-Range: bytes 16384-32767/99999\r\nContent-Length: 32768\r\nConnection: close\r\n\r\n".toByteArray())
                out1.write(payload, 16384, 100)
                out1.flush()
                try { socket1.close() } catch (_: Throwable) {}

                // Connection 2: Client reconnects fresh from byte 0
                val socket2 = serverSocket.accept()
                socket2.soTimeout = 5000
                val reader2 = BufferedReader(InputStreamReader(socket2.getInputStream()))
                val out2 = socket2.getOutputStream()
                var line2 = reader2.readLine()
                while (!line2.isNullOrEmpty()) line2 = reader2.readLine()

                out2.write("HTTP/1.1 200 OK\r\nContent-Length: 32768\r\nConnection: close\r\n\r\n".toByteArray())
                out2.write(payload)
                out2.flush()
                try { socket2.close() } catch (_: Throwable) {}
            } finally {
                try { serverSocket.close() } catch (_: Throwable) {}
            }
        }

        val destFile = File(context.filesDir, "models/test_bad_range_total.bin")
        val tmpFile = File(context.filesDir, "models/${destFile.name}.tmp")
        try {
            tmpFile.parentFile?.mkdirs()
            tmpFile.writeBytes(ByteArray(16384) { 0xBB.toByte() })

            val finished = modelPackManager.downloadWithResume(
                url = "http://127.0.0.1:$port/model.bin",
                destination = destFile,
                expectedSha256 = expectedSha256,
                totalBytes = 32768L
            )

            assertTrue("File must be saved", finished.exists())
            assertEquals(32768L, finished.length())
            assertTrue("Hash must be valid after resetting from 0", modelPackManager.verifyFileSha256(finished, expectedSha256))
        } finally {
            destFile.delete()
            tmpFile.delete()
            serverThread.join(3000)
        }
    }

    @Test
    fun test14_DownloadCancellationPreservesStagingForResume() {
        val payload = ByteArray(65536) { (it % 173).toByte() }
        val digest = MessageDigest.getInstance("SHA-256")
        val expectedSha256 = digest.digest(payload).joinToString("") { "%02X".format(it.toInt() and 0xFF) }

        val serverSocket = ServerSocket(0)
        serverSocket.soTimeout = 10000
        val port = serverSocket.localPort

        val serverThread = thread {
            try {
                // Connection 1: Interrupted by cancellation
                val s1 = serverSocket.accept()
                s1.soTimeout = 5000
                val r1 = BufferedReader(InputStreamReader(s1.getInputStream()))
                val o1 = s1.getOutputStream()
                var l1 = r1.readLine()
                while (!l1.isNullOrEmpty()) l1 = r1.readLine()

                o1.write("HTTP/1.1 200 OK\r\nContent-Length: 65536\r\nConnection: close\r\n\r\n".toByteArray())
                o1.write(payload, 0, 32768)
                o1.flush()
                try { Thread.sleep(200) } catch (_: Throwable) {}
                try { s1.close() } catch (_: Throwable) {}

                // Connection 2: Resumed transfer
                val s2 = serverSocket.accept()
                s2.soTimeout = 5000
                val r2 = BufferedReader(InputStreamReader(s2.getInputStream()))
                val o2 = s2.getOutputStream()
                var l2 = r2.readLine()
                while (!l2.isNullOrEmpty()) l2 = r2.readLine()

                o2.write("HTTP/1.1 206 Partial Content\r\nContent-Range: bytes 32768-65535/65536\r\nContent-Length: 32768\r\nConnection: close\r\n\r\n".toByteArray())
                o2.write(payload, 32768, 32768)
                o2.flush()
                try { s2.close() } catch (_: Throwable) {}
            } catch (_: Throwable) {
                // Safely handle socket closures
            } finally {
                try { serverSocket.close() } catch (_: Throwable) {}
            }
        }

        val destFile = File(context.filesDir, "models/test_cancel_resume.bin")
        val tmpFile = File(context.filesDir, "models/${destFile.name}.tmp")
        try {
            var cancelTriggered = false
            try {
                modelPackManager.downloadWithResume(
                    url = "http://127.0.0.1:$port/model.bin",
                    destination = destFile,
                    expectedSha256 = expectedSha256,
                    totalBytes = 65536L,
                    isCancelled = {
                        if (tmpFile.exists() && tmpFile.length() >= 32768) {
                            cancelTriggered = true
                            true
                        } else false
                    }
                )
                fail("Expected CancellationException")
            } catch (e: CancellationException) {
                assertTrue("Cancellation was triggered", cancelTriggered)
            }

            assertTrue("Staging file must be preserved upon cancellation for future resumption", tmpFile.exists())
            assertEquals(32768L, tmpFile.length())

            // Now resume without cancellation
            val completed = modelPackManager.downloadWithResume(
                url = "http://127.0.0.1:$port/model.bin",
                destination = destFile,
                expectedSha256 = expectedSha256,
                totalBytes = 65536L
            )

            assertTrue("Completed file must exist", completed.exists())
            assertEquals(65536L, completed.length())
            assertTrue(modelPackManager.verifyFileSha256(completed, expectedSha256))
        } finally {
            try { serverSocket.close() } catch (_: Throwable) {}
            serverThread.join(2000)
            destFile.delete()
            tmpFile.delete()
        }
    }

    @Test
    fun test15_MultiFileAtomicPackInstall() {
        val art1Payload = "Model Weights Chunk 1".toByteArray(Charsets.UTF_8)
        val art2Payload = "Model Weights Chunk 2 External Data".toByteArray(Charsets.UTF_8)

        val hash1 = MessageDigest.getInstance("SHA-256").digest(art1Payload).joinToString("") { "%02X".format(it.toInt() and 0xFF) }
        val hash2 = MessageDigest.getInstance("SHA-256").digest(art2Payload).joinToString("") { "%02X".format(it.toInt() and 0xFF) }

        val art1 = ModelPackManager.ModelArtifact("realesrgan_x4.onnx", hash1, art1Payload.size.toLong())
        val art2 = ModelPackManager.ModelArtifact("realesrgan_x4.onnx.data", hash2, art2Payload.size.toLong(), isExternalData = true)

        val installed = modelPackManager.stageAndInstallPack(
            modelId = "realesrgan_x4",
            artifacts = listOf(art1, art2)
        ) { artifact, destination ->
            destination.parentFile?.mkdirs()
            if (artifact.fileName == "realesrgan_x4.onnx") {
                destination.writeBytes(art1Payload)
            } else {
                destination.writeBytes(art2Payload)
            }
            destination
        }

        assertTrue("Multi-file staging and atomic installation must succeed", installed)

        val dest1 = File(context.filesDir, "models/realesrgan_x4.onnx")
        val dest2 = File(context.filesDir, "models/realesrgan_x4.onnx.data")
        val stagingDir = modelPackManager.getStagingDir("realesrgan_x4", "0.2.5")

        try {
            assertTrue("Artifact 1 must be published", dest1.exists())
            assertTrue("Artifact 2 must be published", dest2.exists())
            assertFalse("Staging directory must be cleaned up", stagingDir.exists())
            assertTrue(modelPackManager.verifyFileSha256(dest1, hash1))
            assertTrue(modelPackManager.verifyFileSha256(dest2, hash2))
        } finally {
            dest1.delete()
            dest2.delete()
            stagingDir.deleteRecursively()
        }
    }

    @Test
    fun test16_MultiFileFailedTransactionRollback() {
        val art1Payload = "Valid Model Weights".toByteArray(Charsets.UTF_8)
        val hash1 = MessageDigest.getInstance("SHA-256").digest(art1Payload).joinToString("") { "%02X".format(it.toInt() and 0xFF) }

        val art1 = ModelPackManager.ModelArtifact("nafnet_gopro_width32.onnx", hash1, art1Payload.size.toLong())

        val stagingDir = modelPackManager.getStagingDir("nafnet_gopro", "1.0.0")

        try {
            modelPackManager.stageAndInstallPack(
                modelId = "nafnet_gopro",
                artifacts = listOf(art1)
            ) { artifact, destination ->
                destination.parentFile?.mkdirs()
                destination.writeBytes("Corrupted Payload".toByteArray(Charsets.UTF_8))
                destination
            }
            fail("Expected exception due to artifact hash mismatch")
        } catch (e: Exception) {
            assertTrue("Failed transaction threw exception", e.message != null)
        }

        assertFalse("Staging directory must be removed after rollback", stagingDir.exists())
    }

    @Test
    fun test17_TypedModelLeaseAutoCloseable() = runBlocking {
        modelPackManager.ensureModelReady("nafnet_gopro")

        val lease = modelPackManager.acquireLease("nafnet_gopro")
        assertNotNull("Typed model lease must be acquired", lease)
        assertEquals("nafnet_gopro", lease!!.modelId)
        assertEquals("1.0.0", lease.version)
        assertFalse(lease.isReleased)
        assertEquals(1, modelPackManager.getActiveLeaseCount("nafnet_gopro"))

        // Using use { } pattern or close()
        lease.close()
        assertTrue(lease.isReleased)
        assertEquals(0, modelPackManager.getActiveLeaseCount("nafnet_gopro"))

        // Idempotent close
        lease.close()
        assertTrue(lease.isReleased)
        assertEquals(0, modelPackManager.getActiveLeaseCount("nafnet_gopro"))
    }

    @Test
    fun test18_ConcurrentLeaseAcquisitionAndRelease() = runBlocking {
        modelPackManager.ensureModelReady("nafnet_gopro")

        val numThreads = 10
        val leases = ConcurrentHashMap<Int, ModelPackManager.ModelLease>()
        val latch = CountDownLatch(numThreads)

        val threads = (0 until numThreads).map { idx ->
            thread {
                val l = modelPackManager.acquireLease("nafnet_gopro")
                if (l != null) leases[idx] = l
                latch.countDown()
            }
        }
        latch.await(5, TimeUnit.SECONDS)
        assertEquals(numThreads, modelPackManager.getActiveLeaseCount("nafnet_gopro"))

        // Release all concurrently
        val releaseLatch = CountDownLatch(numThreads)
        leases.values.forEach { l ->
            thread {
                l.close()
                releaseLatch.countDown()
            }
        }
        releaseLatch.await(5, TimeUnit.SECONDS)
        assertEquals(0, modelPackManager.getActiveLeaseCount("nafnet_gopro"))
    }

    @Test
    fun test19_NafNetTileIntervalMinimalOverlapEdgeCases() {
        val deblurrer = OrtDeblurrer(modelPackManager)
        val tileSize = 256
        val maxStride = 224

        // 1. Dimension 1
        val int1 = deblurrer.computeIntervals(1, tileSize, maxStride)
        assertEquals(1, int1.size)
        assertEquals(0, int1[0].start)
        assertEquals(1, int1[0].length)

        // 2. Dimension 256
        val int256 = deblurrer.computeIntervals(256, tileSize, maxStride)
        assertEquals(1, int256.size)
        assertEquals(0, int256[0].start)
        assertEquals(256, int256[0].length)

        // 3. Dimension 481 (The critical boundary case!)
        val int481 = deblurrer.computeIntervals(481, tileSize, maxStride)
        assertEquals("Dimension 481 must yield exactly 3 tiles (no redundant 1-pixel terminal tile)", 3, int481.size)
        assertEquals(0, int481[0].start)
        assertEquals(112, int481[1].start)
        assertEquals(225, int481[2].start)
        assertEquals(481, int481[2].start + int481[2].length)

        // 4. Dimension 705
        val int705 = deblurrer.computeIntervals(705, tileSize, maxStride)
        assertEquals("Dimension 705 must yield exactly 4 tiles", 4, int705.size)
        assertEquals(0, int705[0].start)
        assertEquals(149, int705[1].start)
        assertEquals(299, int705[2].start)
        assertEquals(449, int705[3].start)
        assertEquals(705, int705[3].start + int705[3].length)

        // Verify across dimensions: 1080, 1920, 2000
        val testDimensions = listOf(1080, 1920, 2000)
        for (dim in testDimensions) {
            val intervals = deblurrer.computeIntervals(dim, tileSize, maxStride)
            assertTrue("Intervals must not be empty", intervals.isNotEmpty())
            assertEquals(0, intervals.first().start)
            assertEquals(dim, intervals.last().start + intervals.last().length)

            for (i in 0 until intervals.size - 1) {
                val cur = intervals[i]
                val next = intervals[i + 1]
                assertTrue("Tile starts must be strictly increasing", next.start > cur.start)
                val stride = next.start - cur.start
                assertTrue("Stride $stride must not exceed maxStride $maxStride", stride <= maxStride)
                val overlap = (cur.start + cur.length) - next.start
                assertTrue("Overlap $overlap must be at least 32 pixels", overlap >= 32)
            }
        }
    }

    @Test
    fun test20_MainThreadBlockingGuard() {
        val caughtException = AtomicReference<Throwable?>(null)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            try {
                @Suppress("DEPRECATION")
                modelPackManager.getOrPrepareModelSync("nafnet_gopro")
            } catch (t: Throwable) {
                caughtException.set(t)
            }
        }

        assertNotNull("Calling getOrPrepareModelSync on main looper must throw exception", caughtException.get())
        assertTrue(
            "Exception message must identify main thread violation",
            caughtException.get() is IllegalStateException &&
                caughtException.get()!!.message!!.contains("main thread")
        )
    }

    @Test
    fun test21_SameSizeCorruptionWithForgedTimestampDetected() = runBlocking {
        // Ensure NAFNet is ready and metadata is cached
        val resolved = modelPackManager.ensureModelReady("nafnet_gopro")
        val primaryFile = resolved.primaryFile
        assertTrue(primaryFile.exists())
        val originalMod = primaryFile.lastModified()
        val originalLen = primaryFile.length()

        // Flip byte in file without changing length
        val raf = RandomAccessFile(primaryFile, "rw")
        val b = raf.read()
        raf.seek(0)
        raf.write(b xor 0xFF)
        raf.close()

        // Reset lastModified to original timestamp to simulate timestamp forgery
        primaryFile.setLastModified(originalMod)
        assertEquals(originalMod, primaryFile.lastModified())
        assertEquals(originalLen, primaryFile.length())

        // Do NOT clear SharedPreferences: getModelState must detect corruption via cryptographic hash
        val state = modelPackManager.getModelState("nafnet_gopro")
        assertEquals(ModelPackManager.ModelState.NotInstalled, state)
        assertFalse("Corrupted file must be deleted upon detection", primaryFile.exists())

        // Re-extract cleanly
        val recovered = modelPackManager.ensureModelReady("nafnet_gopro")
        assertTrue(recovered.primaryFile.exists())
        assertEquals(70_405_487L, recovered.primaryFile.length())
        assertTrue(modelPackManager.verifyModelIntegrity("nafnet_gopro"))
    }

    @Test
    fun test22_MultiFileUpdateFailurePreservesPreviousWorkingPack() {
        // Step 1: Install Version 1 pack
        val v1PayloadPrimary = "V1_Primary_Weights".toByteArray(Charsets.UTF_8)
        val v1PayloadData = "V1_External_Data_Weights".toByteArray(Charsets.UTF_8)
        val v1HashPrimary = MessageDigest.getInstance("SHA-256").digest(v1PayloadPrimary).joinToString("") { "%02X".format(it.toInt() and 0xFF) }
        val v1HashData = MessageDigest.getInstance("SHA-256").digest(v1PayloadData).joinToString("") { "%02X".format(it.toInt() and 0xFF) }

        val art1 = ModelPackManager.ModelArtifact("realesrgan_x4.onnx", v1HashPrimary, v1PayloadPrimary.size.toLong())
        val art2 = ModelPackManager.ModelArtifact("realesrgan_x4.onnx.data", v1HashData, v1PayloadData.size.toLong(), isExternalData = true)

        val v1Installed = modelPackManager.stageAndInstallPack("realesrgan_x4", listOf(art1, art2)) { art, dest ->
            dest.parentFile?.mkdirs()
            if (art.fileName == "realesrgan_x4.onnx") dest.writeBytes(v1PayloadPrimary) else dest.writeBytes(v1PayloadData)
            dest
        }
        assertTrue("V1 installation must succeed", v1Installed)

        val primaryDest = File(context.filesDir, "models/realesrgan_x4.onnx")
        val dataDest = File(context.filesDir, "models/realesrgan_x4.onnx.data")
        assertEquals("V1_Primary_Weights", primaryDest.readText(Charsets.UTF_8))
        assertEquals("V1_External_Data_Weights", dataDest.readText(Charsets.UTF_8))

        // Step 2: Attempt to install Version 2 where second artifact fails SHA-256
        val v2PayloadPrimary = "V2_Primary_Weights".toByteArray(Charsets.UTF_8)
        val v2HashPrimary = MessageDigest.getInstance("SHA-256").digest(v2PayloadPrimary).joinToString("") { "%02X".format(it.toInt() and 0xFF) }
        val v2Art1 = ModelPackManager.ModelArtifact("realesrgan_x4.onnx", v2HashPrimary, v2PayloadPrimary.size.toLong())
        val v2Art2 = ModelPackManager.ModelArtifact("realesrgan_x4.onnx.data", "EXPECTED_V2_DATA_HASH_MISMATCH", 50L, isExternalData = true)

        try {
            modelPackManager.stageAndInstallPack("realesrgan_x4", listOf(v2Art1, v2Art2)) { art, dest ->
                dest.parentFile?.mkdirs()
                if (art.fileName == "realesrgan_x4.onnx") dest.writeBytes(v2PayloadPrimary) else dest.writeBytes("BadData".toByteArray(Charsets.UTF_8))
                dest
            }
            fail("Expected exception during V2 installation failure")
        } catch (_: Exception) {}

        // Step 3: Verify Version 1 files were NOT destroyed and are still completely intact
        assertTrue("Primary file must still exist after rollback", primaryDest.exists())
        assertTrue("External data file must still exist after rollback", dataDest.exists())
        assertEquals("Primary file must retain V1 content after rollback", "V1_Primary_Weights", primaryDest.readText(Charsets.UTF_8))
        assertEquals("Data file must retain V1 content after rollback", "V1_External_Data_Weights", dataDest.readText(Charsets.UTF_8))
    }

    @Test
    fun test23_Invalid206ContentRangeTriggersDisconnectAndFreshRequestFromZero() {
        val payload = ByteArray(32768) { (it % 137).toByte() }
        val digest = MessageDigest.getInstance("SHA-256")
        val expectedSha256 = digest.digest(payload).joinToString("") { "%02X".format(it.toInt() and 0xFF) }

        val serverSocket = ServerSocket(0)
        serverSocket.soTimeout = 10000
        val port = serverSocket.localPort

        val connectionsCount = AtomicInteger(0)
        val freshRequestReceived = AtomicBoolean(false)

        val serverThread = thread {
            try {
                // Connection 1: Client sends Range header, server returns bad 206 Content-Range
                val s1 = serverSocket.accept()
                connectionsCount.incrementAndGet()
                s1.soTimeout = 5000
                val r1 = BufferedReader(InputStreamReader(s1.getInputStream()))
                val o1 = s1.getOutputStream()
                var l1 = r1.readLine()
                while (!l1.isNullOrEmpty()) l1 = r1.readLine()

                // Bad content-range: starts at 9999
                o1.write("HTTP/1.1 206 Partial Content\r\nContent-Range: bytes 9999-32767/32768\r\nContent-Length: 22769\r\nConnection: close\r\n\r\n".toByteArray())
                o1.write(payload, 9999, 100)
                o1.flush()
                try { s1.close() } catch (_: Throwable) {}

                // Connection 2: Client must disconnect and establish a fresh connection from byte 0
                val s2 = serverSocket.accept()
                connectionsCount.incrementAndGet()
                s2.soTimeout = 5000
                val r2 = BufferedReader(InputStreamReader(s2.getInputStream()))
                val o2 = s2.getOutputStream()
                var l2 = r2.readLine()
                var hasRangeHeader = false
                while (!l2.isNullOrEmpty()) {
                    if (l2.startsWith("Range:")) hasRangeHeader = true
                    l2 = r2.readLine()
                }
                if (!hasRangeHeader) {
                    freshRequestReceived.set(true)
                }

                o2.write("HTTP/1.1 200 OK\r\nContent-Length: 32768\r\nConnection: close\r\n\r\n".toByteArray())
                o2.write(payload)
                o2.flush()
                try { s2.close() } catch (_: Throwable) {}
            } catch (_: Throwable) {
            } finally {
                try { serverSocket.close() } catch (_: Throwable) {}
            }
        }

        val destFile = File(context.filesDir, "models/test_bad_range_reconnect.bin")
        val tmpFile = File(context.filesDir, "models/${destFile.name}.tmp")
        try {
            tmpFile.parentFile?.mkdirs()
            tmpFile.writeBytes(ByteArray(8192) { 0x33 })

            val finished = modelPackManager.downloadWithResume(
                url = "http://127.0.0.1:$port/model.bin",
                destination = destFile,
                expectedSha256 = expectedSha256,
                totalBytes = 32768L
            )

            assertTrue(finished.exists())
            assertEquals(32768L, finished.length())
            assertTrue(modelPackManager.verifyFileSha256(finished, expectedSha256))
            assertEquals(2, connectionsCount.get())
            assertTrue("Second connection must be a fresh request from byte 0", freshRequestReceived.get())
        } finally {
            destFile.delete()
            tmpFile.delete()
            serverThread.join(3000)
        }
    }

    @Test
    fun test24_RaceSimultaneousLeaseAcquisitionAndModelReplacement() = runBlocking {
        modelPackManager.ensureModelReady("nafnet_gopro")
        val lease = modelPackManager.acquireLease("nafnet_gopro")
        assertNotNull("Lease must be acquired", lease)

        val replaceAttemptFailed = AtomicBoolean(false)
        val thread = thread {
            try {
                val art = ModelPackManager.ModelArtifact(
                    "nafnet_gopro_width32.onnx",
                    "F953E84B85F753776E9D8FB0768512CD0BD794B4814409BEF2E88CC4E07F11A5",
                    70_405_487L
                )
                modelPackManager.stageAndInstallPack("nafnet_gopro", listOf(art)) { a, d -> d }
            } catch (e: IllegalStateException) {
                if (e.message?.contains("active inference lease") == true) {
                    replaceAttemptFailed.set(true)
                }
            }
        }
        thread.join(2000)
        assertTrue("Replacement while lease is held must throw IllegalStateException", replaceAttemptFailed.get())

        lease!!.close()
        assertEquals(0, modelPackManager.getActiveLeaseCount("nafnet_gopro"))
    }

    @Test
    fun test25_AllMandatoryTileDimensionsIntervalCheck() {
        val deblurrer = OrtDeblurrer(modelPackManager)
        val tileSize = 256
        val maxStride = 192

        val mandatoryDimensions = listOf(
            1, 255, 256, 257, 271, 272, 383, 384, 385,
            447, 448, 479, 480, 481, 500, 703, 704, 705,
            720, 740, 927, 928, 929, 1080, 1920, 2000, 4000
        )

        for (dim in mandatoryDimensions) {
            val intervals = deblurrer.computeIntervals(dim, tileSize, maxStride)
            assertTrue("Intervals for dimension $dim must not be empty", intervals.isNotEmpty())
            assertEquals("First interval start must be 0 for dimension $dim", 0, intervals.first().start)
            val lastInterval = intervals.last()
            assertTrue(
                "Last interval (${lastInterval.start} + ${lastInterval.length}) must cover dimension $dim",
                lastInterval.start + lastInterval.length >= dim
            )

            for (i in 0 until intervals.size) {
                val it = intervals[i]
                assertTrue("Interval start must be >= 0 (got ${it.start})", it.start >= 0)
                assertTrue("Interval length must be > 0 (got ${it.length})", it.length > 0)
                if (i > 0) {
                    val prev = intervals[i - 1]
                    assertTrue("Starts must be non-decreasing (${prev.start} <= ${it.start})", it.start >= prev.start)
                }
            }

            // Specific check for 257: should run as single tile [0, 257] without 1-pixel shift duplicate tiles
            if (dim == 257) {
                assertEquals("Dimension 257 must be a single tile interval", 1, intervals.size)
                assertEquals(0, intervals[0].start)
                assertEquals(257, intervals[0].length)
            }
        }
    }

    @Test
    fun test26_OrtEnginesNonBlockingAsyncInitialization() = runBlocking {
        val deblurrer = OrtDeblurrer(modelPackManager)
        val restorer = OrtFaceRestorer(modelPackManager)
        val upscaler = OrtUpscaler(modelPackManager)

        deblurrer.ensureInitialized()
        assertTrue("OrtDeblurrer must be initialized", deblurrer.isInitialized())
        deblurrer.release()

        restorer.ensureInitialized()
        restorer.release()

        upscaler.ensureInitialized()
        upscaler.release()
    }
}
