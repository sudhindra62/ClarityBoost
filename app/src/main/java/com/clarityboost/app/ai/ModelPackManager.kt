package com.clarityboost.app.ai

import android.content.Context
import android.os.Looper
import android.os.StatFs
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelPackManager @Inject constructor(
    @ApplicationContext val context: Context,
    private val modelAssetManager: ModelAssetManager
) {
    // Secondary constructor for standalone or test instantiation
    constructor(context: Context) : this(context, ModelAssetManager(context))

    private val tag = "ClarityBoostAI"
    private val prefsName = "model_pack_metadata"

    data class ModelArtifact(
        val fileName: String,
        val expectedSha256: String,
        val expectedSizeBytes: Long,
        val isExternalData: Boolean = false,
        val downloadUrl: String? = null
    )

    data class ModelDescriptor(
        val id: String,
        val displayName: String,
        val version: String,
        val primaryFileName: String,
        val externalDataFileName: String? = null,
        val primarySha256: String,
        val externalDataSha256: String? = null,
        val primarySizeBytes: Long,
        val externalDataSizeBytes: Long? = null,
        val isCoreBundled: Boolean,
        val downloadUrl: String? = null,
        val externalDataDownloadUrl: String? = null,
        val requiredForFeatures: List<String>,
        val license: String = "Research / Non-Commercial / Apache-2.0",
        val provenance: String = "",
        val inputTensorName: String = "input",
        val outputTensorName: String = "output",
        val inputTensorShape: List<Long> = emptyList(),
        val outputTensorShape: List<Long> = emptyList()
    ) {
        val artifacts: List<ModelArtifact>
            get() {
                val list = mutableListOf(
                    ModelArtifact(
                        fileName = primaryFileName,
                        expectedSha256 = primarySha256,
                        expectedSizeBytes = primarySizeBytes,
                        isExternalData = false,
                        downloadUrl = downloadUrl
                    )
                )
                if (externalDataFileName != null && externalDataSha256 != null && externalDataSizeBytes != null) {
                    list.add(
                        ModelArtifact(
                            fileName = externalDataFileName,
                            expectedSha256 = externalDataSha256,
                            expectedSizeBytes = externalDataSizeBytes,
                            isExternalData = true,
                            downloadUrl = externalDataDownloadUrl
                        )
                    )
                }
                return list
            }
    }

    data class ResolvedModel(
        val modelId: String,
        val primaryFile: File,
        val externalDataFile: File? = null,
        val sha256: String,
        val version: String = "1.0.0"
    )

    class ModelLease(
        val modelId: String,
        val version: String,
        private val onRelease: () -> Unit
    ) : AutoCloseable {
        private val released = AtomicBoolean(false)
        val isReleased: Boolean get() = released.get()

        override fun close() {
            if (released.compareAndSet(false, true)) {
                onRelease()
            }
        }
    }

    sealed class ModelState {
        object NotInstalled : ModelState()
        object NotDownloaded : ModelState()
        data class Downloading(val progress: Float, val bytesDownloaded: Long, val totalBytes: Long) : ModelState()
        object Verifying : ModelState()
        data class Ready(val model: ResolvedModel) : ModelState() {
            constructor(primaryFile: File, externalDataFile: File?, modelId: String = "", sha256: String = "") :
                this(ResolvedModel(modelId, primaryFile, externalDataFile, sha256))
            val primaryFile: File get() = model.primaryFile
            val externalDataFile: File? get() = model.externalDataFile
        }
        data class Corrupted(val reason: String) : ModelState()
        data class Failed(val reason: String) : ModelState()
        object Cancelled : ModelState()
        object SourceNotConfigured : ModelState()
    }

    private val catalog = mapOf(
        "gfpgan_v1.4" to ModelDescriptor(
            id = "gfpgan_v1.4",
            displayName = "GFPGAN v1.4 Deterministic",
            version = "1.4.0",
            primaryFileName = "gfpgan_v1.4_deterministic.onnx",
            externalDataFileName = "gfpgan_v1.4_deterministic.onnx.data",
            primarySha256 = "9ED7FDBC91CDF62D8389B38472CA5A9F71197E42D35795C4A01998725DD088AB",
            externalDataSha256 = "B36605EE150B4AA5C191CE6ED8036B0E63C57388E16C55E6D548E0BA4677225D",
            primarySizeBytes = 1_019_490L,
            externalDataSizeBytes = 340_197_376L,
            isCoreBundled = false,
            downloadUrl = "https://github.com/sudhindra62/REA_ClarityBoost-/releases/download/v1.0-models/gfpgan_v1.4_deterministic.onnx",
            externalDataDownloadUrl = "https://github.com/sudhindra62/REA_ClarityBoost-/releases/download/v1.0-models/gfpgan_v1.4_deterministic.onnx.data",
            requiredForFeatures = listOf("ai_face_restoration", "old_photo_restoration", "ai_beautify", "ai_auto_enhance"),
            license = "Apache-2.0",
            provenance = "Tencent ARC Lab GFPGAN Clean Official Export",
            inputTensorName = "input",
            outputTensorName = "output",
            inputTensorShape = listOf(1, 3, 512, 512),
            outputTensorShape = listOf(1, 3, 512, 512)
        ),
        "realesrgan_x4" to ModelDescriptor(
            id = "realesrgan_x4",
            displayName = "Real-ESRGAN x4 Plus",
            version = "0.2.5",
            primaryFileName = "realesrgan_x4.onnx",
            externalDataFileName = "realesrgan_x4.onnx.data",
            primarySha256 = "1FB6CB0D959E7FF9F89F05307EBF46FE58770A69D415DF6BDE7D4642B6D5A75C",
            externalDataSha256 = "E4D71FFA437370EC1256FD59C67CD317DD6D6BE875B1DBF838C8035459AD2444",
            primarySizeBytes = 2_111_143L,
            externalDataSizeBytes = 66_737_664L,
            isCoreBundled = false,
            downloadUrl = "https://github.com/sudhindra62/REA_ClarityBoost-/releases/download/v1.0-models/realesrgan_x4.onnx",
            externalDataDownloadUrl = "https://github.com/sudhindra62/REA_ClarityBoost-/releases/download/v1.0-models/realesrgan_x4.onnx.data",
            requiredForFeatures = listOf("ai_uhd_upscaling", "ai_auto_enhance"),
            license = "BSD-3-Clause",
            provenance = "Real-ESRGAN Official Release x4 Plus",
            inputTensorName = "input",
            outputTensorName = "output",
            inputTensorShape = listOf(1, 3, 256, 256),
            outputTensorShape = listOf(1, 3, 1024, 1024)
        ),
        "nafnet_gopro" to ModelDescriptor(
            id = "nafnet_gopro",
            displayName = "NAFNet GoPro Deblurrer",
            version = "1.0.0",
            primaryFileName = "nafnet_gopro_width32.onnx",
            externalDataFileName = null,
            primarySha256 = "F953E84B85F753776E9D8FB0768512CD0BD794B4814409BEF2E88CC4E07F11A5",
            externalDataSha256 = null,
            primarySizeBytes = 70_405_487L,
            externalDataSizeBytes = null,
            isCoreBundled = false,
            downloadUrl = "https://github.com/sudhindra62/REA_ClarityBoost-/releases/download/v1.0-models/nafnet_gopro_width32.onnx",
            requiredForFeatures = listOf("ai_deblur"),
            license = "Megvii Research NAFNet License",
            provenance = "Megvii Research NAFNet GoPro Width32 Deterministic",
            inputTensorName = "input",
            outputTensorName = "output",
            inputTensorShape = listOf(1, 3, 256, 256),
            outputTensorShape = listOf(1, 3, 256, 256)
        ),
        "face_landmarker" to ModelDescriptor(
            id = "face_landmarker",
            displayName = "MediaPipe Face Landmarker with Iris",
            version = "0.10.0",
            primaryFileName = "face_landmarker.task",
            externalDataFileName = null,
            primarySha256 = "C2932906CBE2877B70BE9F731DCB2BA1A6494F3C474D9578F128E6EB356BF809",
            externalDataSha256 = null,
            primarySizeBytes = 3_761_166L,
            externalDataSizeBytes = null,
            isCoreBundled = false,
            downloadUrl = "https://github.com/sudhindra62/REA_ClarityBoost-/releases/download/v1.0-models/face_landmarker.task",
            requiredForFeatures = listOf("ai_face_restoration", "ai_beautify"),
            license = "Apache-2.0",
            provenance = "Google MediaPipe Tasks Vision FaceLandmarker with Dense Iris v0.10",
            inputTensorName = "image",
            outputTensorName = "landmarks",
            inputTensorShape = listOf(1, 256, 256, 3),
            outputTensorShape = listOf(1, 478, 3)
        )
    )

    private val modelDir: File by lazy {
        File(context.filesDir, "models").apply { mkdirs() }
    }

    private val modelStates = ConcurrentHashMap<String, MutableStateFlow<ModelState>>()
    private val modelLocks = ConcurrentHashMap<String, Any>()
    private val activeLeases = ConcurrentHashMap<String, AtomicInteger>()

    init {
        catalog.keys.forEach { id ->
            modelStates[id] = MutableStateFlow(resolveInitialState(id))
        }
    }

    private fun getLockForModel(modelId: String): Any = modelLocks.getOrPut(modelId) { Any() }

    fun getModelDescriptor(modelId: String): ModelDescriptor? = catalog[modelId]

    fun getAllDescriptors(): List<ModelDescriptor> = catalog.values.toList()

    fun observeModelState(modelId: String): Flow<ModelState>? {
        return modelStates[modelId]?.asStateFlow()
    }

    fun getModelState(modelId: String): ModelState {
        val state = modelStates[modelId]?.value ?: resolveInitialState(modelId)
        val desc = catalog[modelId] ?: return state

        if (state is ModelState.Ready) {
            val p = state.model.primaryFile
            val d = state.model.externalDataFile

            // 1. Check file existence and size
            if (!p.exists() || p.length() != desc.primarySizeBytes ||
                (d != null && (!d.exists() || (desc.externalDataSizeBytes != null && d.length() != desc.externalDataSizeBytes)))) {
                val fresh = resolveInitialState(modelId)
                modelStates[modelId]?.value = fresh
                return fresh
            }

            // 2. Harden against same-size corruption: cryptographically verify SHA-256
            if (!verifyFileSha256(p, desc.primarySha256) ||
                (d != null && desc.externalDataSha256 != null && !verifyFileSha256(d, desc.externalDataSha256))) {
                Log.w(tag, "Same-size file corruption detected for model $modelId")
                if (desc.isCoreBundled) {
                    // Invalidate and delete corrupted files to trigger clean re-extraction
                    if (p.exists()) p.delete()
                    if (d != null && d.exists()) d.delete()
                    clearCachedMetadata(desc.primaryFileName)
                    if (desc.externalDataFileName != null) clearCachedMetadata(desc.externalDataFileName)
                    val fresh = ModelState.NotInstalled
                    modelStates[modelId]?.value = fresh
                    return fresh
                } else {
                    val corruptState = ModelState.Corrupted("SHA-256 hash mismatch on disk")
                    modelStates[modelId]?.value = corruptState
                    return corruptState
                }
            } else {
                // Hashes match: ensure metadata cache is up to date
                cacheFileMetadata(p, desc.primarySha256)
                if (d != null && desc.externalDataSha256 != null) {
                    cacheFileMetadata(d, desc.externalDataSha256)
                }
            }
        }
        return state
    }

    private fun resolveInitialState(modelId: String): ModelState {
        val desc = catalog[modelId] ?: return ModelState.NotInstalled
        val primaryFile = File(modelDir, desc.primaryFileName)
        val dataFile = desc.externalDataFileName?.let { File(modelDir, it) }

        if (!primaryFile.exists() || primaryFile.length() != desc.primarySizeBytes) {
            return if (!desc.isCoreBundled && desc.downloadUrl == null) {
                ModelState.SourceNotConfigured
            } else {
                ModelState.NotInstalled
            }
        }
        if (dataFile != null && (!dataFile.exists() || dataFile.length() != desc.externalDataSizeBytes)) {
            return if (!desc.isCoreBundled && (desc.downloadUrl == null || desc.externalDataDownloadUrl == null)) {
                ModelState.SourceNotConfigured
            } else {
                ModelState.NotInstalled
            }
        }

        // Verify cryptographic SHA-256 directly to guard against same-size timestamp tampering
        if (verifyFileSha256(primaryFile, desc.primarySha256) &&
            (dataFile == null || verifyFileSha256(dataFile, desc.externalDataSha256!!))) {
            cacheFileMetadata(primaryFile, desc.primarySha256)
            if (dataFile != null && desc.externalDataSha256 != null) {
                cacheFileMetadata(dataFile, desc.externalDataSha256)
            }
            return ModelState.Ready(ResolvedModel(modelId, primaryFile, dataFile, desc.primarySha256, desc.version))
        }

        if (desc.isCoreBundled) {
            // Corrupt file on disk: purge so it can be re-extracted cleanly
            if (primaryFile.exists()) primaryFile.delete()
            if (dataFile != null && dataFile.exists()) dataFile.delete()
            clearCachedMetadata(desc.primaryFileName)
            if (desc.externalDataFileName != null) clearCachedMetadata(desc.externalDataFileName)
            return ModelState.NotInstalled
        }

        return if (desc.downloadUrl == null || (dataFile != null && desc.externalDataDownloadUrl == null)) {
            ModelState.SourceNotConfigured
        } else {
            ModelState.Corrupted("Corrupted file on disk")
        }
    }

    fun isModelReady(modelId: String): Boolean {
        val state = getModelState(modelId)
        return state is ModelState.Ready
    }

    fun getResolvedModel(modelId: String): ResolvedModel? {
        val state = getModelState(modelId)
        if (state is ModelState.Ready) {
            return state.model
        }
        val desc = catalog[modelId] ?: return null
        val primaryFile = File(modelDir, desc.primaryFileName)
        val dataFile = desc.externalDataFileName?.let { File(modelDir, it) }

        if (primaryFile.exists() && primaryFile.length() == desc.primarySizeBytes &&
            (dataFile == null || (dataFile.exists() && dataFile.length() == desc.externalDataSizeBytes))) {
            val pValid = verifyFileSha256(primaryFile, desc.primarySha256)
            val dValid = dataFile == null || verifyFileSha256(dataFile, desc.externalDataSha256!!)
            if (pValid && dValid) {
                cacheFileMetadata(primaryFile, desc.primarySha256)
                if (dataFile != null && desc.externalDataSha256 != null) {
                    cacheFileMetadata(dataFile, desc.externalDataSha256)
                }
                val resolved = ResolvedModel(modelId, primaryFile, dataFile, desc.primarySha256, desc.version)
                modelStates.getOrPut(modelId) { MutableStateFlow(ModelState.Ready(resolved)) }.value = ModelState.Ready(resolved)
                return resolved
            } else if (desc.isCoreBundled) {
                if (primaryFile.exists()) primaryFile.delete()
                if (dataFile != null && dataFile.exists()) dataFile.delete()
                clearCachedMetadata(desc.primaryFileName)
                if (desc.externalDataFileName != null) clearCachedMetadata(desc.externalDataFileName)
            }
        }
        return null
    }

    @Deprecated(
        "Use ensureModelReady(modelId) suspend function instead to avoid main-thread blocking",
        ReplaceWith("ensureModelReady(modelId)")
    )
    fun getOrPrepareModelSync(modelId: String): ResolvedModel {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            throw IllegalStateException("getOrPrepareModelSync cannot be called on the main thread")
        }
        val existing = getResolvedModel(modelId)
        if (existing != null) return existing
        return runBlocking(Dispatchers.IO) {
            ensureModelReady(modelId)
        }
    }

    suspend fun ensureModelReady(
        modelId: String,
        onProgress: ((Float) -> Unit)? = null
    ): ResolvedModel = withContext(Dispatchers.IO) {
        val desc = catalog[modelId]
            ?: throw IllegalArgumentException("Unknown model id: $modelId")

        val stateFlow = modelStates.getOrPut(modelId) {
            MutableStateFlow(resolveInitialState(modelId))
        }

        synchronized(getLockForModel(modelId)) {
            val currentState = getModelState(modelId)
            if (currentState is ModelState.Ready) {
                return@withContext currentState.model
            }

            val primaryFile = File(modelDir, desc.primaryFileName)
            val dataFile = desc.externalDataFileName?.let { File(modelDir, it) }

            // 1. Check if files already exist on disk with valid cryptographic SHA-256
            if (primaryFile.exists() && primaryFile.length() == desc.primarySizeBytes &&
                verifyFileSha256(primaryFile, desc.primarySha256)) {
                if (dataFile == null || (dataFile.exists() && dataFile.length() == desc.externalDataSizeBytes && verifyFileSha256(dataFile, desc.externalDataSha256!!))) {
                    cacheFileMetadata(primaryFile, desc.primarySha256)
                    if (dataFile != null && desc.externalDataSha256 != null) cacheFileMetadata(dataFile, desc.externalDataSha256)
                    val resolved = ResolvedModel(modelId, primaryFile, dataFile, desc.primarySha256, desc.version)
                    stateFlow.value = ModelState.Ready(resolved)
                    onProgress?.invoke(1.0f)
                    Log.i(tag, "Model $modelId verified on disk and ready")
                    return@withContext resolved
                }
            }

            // 2. If bundled in APK assets, extract via ModelAssetManager
            if (desc.isCoreBundled) {
                stateFlow.value = ModelState.Verifying
                val resolved = try {
                    when (modelId) {
                        "gfpgan_v1.4" -> {
                            val prep = modelAssetManager.prepareGfpgan(forceReverify = true)
                            ResolvedModel(modelId, prep.modelFile, prep.externalDataFile, desc.primarySha256, desc.version)
                        }
                        "realesrgan_x4" -> {
                            val prep = modelAssetManager.prepareRealEsrgan(forceReverify = true)
                            ResolvedModel(modelId, prep.modelFile, prep.externalDataFile, desc.primarySha256, desc.version)
                        }
                        "nafnet_gopro" -> {
                            val f = modelAssetManager.prepareNafNet(forceReverify = true)
                            ResolvedModel(modelId, f, null, desc.primarySha256, desc.version)
                        }
                        else -> throw IllegalStateException("Bundled model extractor not found for $modelId")
                    }
                } catch (e: Exception) {
                    Log.w(tag, "Bundled asset extraction failed for $modelId: ${e.message}")
                    if (desc.downloadUrl == null) {
                        stateFlow.value = ModelState.Failed("Asset extraction failed: ${e.message}")
                        throw e
                    }
                    null
                }

                if (resolved != null) {
                    cacheFileMetadata(resolved.primaryFile, desc.primarySha256)
                    if (resolved.externalDataFile != null && desc.externalDataSha256 != null) {
                        cacheFileMetadata(resolved.externalDataFile, desc.externalDataSha256)
                    }
                    stateFlow.value = ModelState.Ready(resolved)
                    onProgress?.invoke(1.0f)
                    Log.i(tag, "Bundled model $modelId extracted and verified successfully")
                    return@withContext resolved
                }
            }

            // 3. Dynamic download check: find all artifacts needing download
            val artifactsToDownload = desc.artifacts.filter { artifact ->
                val targetFile = File(modelDir, artifact.fileName)
                !targetFile.exists() || targetFile.length() != artifact.expectedSizeBytes || !verifyFileSha256(targetFile, artifact.expectedSha256)
            }

            if (artifactsToDownload.isEmpty()) {
                val resolved = ResolvedModel(modelId, primaryFile, dataFile, desc.primarySha256, desc.version)
                stateFlow.value = ModelState.Ready(resolved)
                onProgress?.invoke(1.0f)
                return@withContext resolved
            }

            for (artifact in artifactsToDownload) {
                if (artifact.downloadUrl == null) {
                    stateFlow.value = ModelState.SourceNotConfigured
                    throw IllegalStateException("Model artifact source not configured for ${artifact.fileName}")
                }
            }

            // 4. Check disk space before downloading
            val requiredBytes = artifactsToDownload.sumOf { it.expectedSizeBytes }
            val availableBytes = getAvailableStorageBytes()
            if (availableBytes < requiredBytes + (100 * 1024 * 1024L)) {
                val msg = "Insufficient disk space: need ${requiredBytes / 1024 / 1024} MB, have ${availableBytes / 1024 / 1024} MB"
                stateFlow.value = ModelState.Failed(msg)
                throw IllegalStateException(msg)
            }

            // 5. Download model artifacts sequentially with resume and SHA-256 verification
            stateFlow.value = ModelState.Downloading(0.0f, 0L, requiredBytes)
            var totalDownloadedSoFar = 0L

            try {
                for (artifact in artifactsToDownload) {
                    val targetFile = File(modelDir, artifact.fileName)
                    val artifactUrl = artifact.downloadUrl!!

                    downloadWithResume(
                        url = artifactUrl,
                        destination = targetFile,
                        expectedSha256 = artifact.expectedSha256,
                        totalBytes = artifact.expectedSizeBytes,
                        onProgress = { _, currentDownloaded, _ ->
                            val currentTotal = totalDownloadedSoFar + currentDownloaded
                            val progress = if (requiredBytes > 0L) (currentTotal.toFloat() / requiredBytes.toFloat()).coerceIn(0.0f, 1.0f) else 1.0f
                            stateFlow.value = ModelState.Downloading(progress, currentTotal, requiredBytes)
                            onProgress?.invoke(progress)
                        }
                    )
                    totalDownloadedSoFar += artifact.expectedSizeBytes
                }
            } catch (e: CancellationException) {
                stateFlow.value = ModelState.Cancelled
                throw e
            } catch (e: Exception) {
                stateFlow.value = ModelState.Failed(e.message ?: "Download failed")
                throw e
            }

            val resolved = ResolvedModel(modelId, primaryFile, dataFile, desc.primarySha256, desc.version)
            stateFlow.value = ModelState.Ready(resolved)
            onProgress?.invoke(1.0f)
            return@withContext resolved
        }
    }

    fun downloadWithResume(
        url: String,
        destination: File,
        expectedSha256: String,
        totalBytes: Long,
        isCancelled: (() -> Boolean)? = null,
        onProgress: ((Float, Long, Long) -> Unit)? = null
    ): File {
        val tmpFile = File(modelDir, "${destination.name}.tmp")
        var downloadedBytes = if (tmpFile.exists()) tmpFile.length() else 0L

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 30000
            instanceFollowRedirects = true
            if (downloadedBytes > 0L) {
                setRequestProperty("Range", "bytes=$downloadedBytes-")
            }
        }

        val responseCode = try {
            conn.responseCode
        } catch (e: Exception) {
            conn.disconnect()
            throw IOException("Failed to connect to $url: ${e.message}", e)
        }

        var isAppend = false
        val effectiveTotal: Long

        when (responseCode) {
            HttpURLConnection.HTTP_PARTIAL -> { // 206 Partial Content
                val contentRange = conn.getHeaderField("Content-Range")
                var validRange = false
                if (contentRange != null && contentRange.startsWith("bytes ")) {
                    val spec = contentRange.substring(6).trim()
                    val parts = spec.split('/', limit = 2)
                    if (parts.size == 2) {
                        val totalPart = parts[1].toLongOrNull()
                        val rangeParts = parts[0].split('-', limit = 2)
                        if (rangeParts.size == 2 && totalPart != null) {
                            val startOffset = rangeParts[0].toLongOrNull()
                            val endOffset = rangeParts[1].toLongOrNull()
                            if (startOffset != null && endOffset != null &&
                                startOffset == downloadedBytes &&
                                endOffset < totalPart &&
                                totalPart == totalBytes) {
                                validRange = true
                            }
                        }
                    }
                }
                if (validRange) {
                    isAppend = true
                    effectiveTotal = totalBytes
                } else {
                    // Invalid Content-Range: disconnect connection, purge partial bytes, and restart fresh from byte 0
                    Log.w(tag, "Invalid Content-Range '$contentRange' for offset $downloadedBytes. Disconnecting and restarting fresh download from byte 0.")
                    conn.disconnect()
                    if (tmpFile.exists()) tmpFile.delete()
                    return downloadWithResume(
                        url = url,
                        destination = destination,
                        expectedSha256 = expectedSha256,
                        totalBytes = totalBytes,
                        isCancelled = isCancelled,
                        onProgress = onProgress
                    )
                }
            }
            HttpURLConnection.HTTP_OK -> { // 200: Server ignored Range header or fresh download
                isAppend = false
                downloadedBytes = 0L
                if (tmpFile.exists()) tmpFile.delete()
                effectiveTotal = conn.contentLengthLong.coerceAtLeast(totalBytes)
            }
            else -> {
                conn.disconnect()
                throw IOException("Server returned unexpected HTTP response code: $responseCode")
            }
        }

        try {
            val inputStream: InputStream = conn.inputStream
            FileOutputStream(tmpFile, isAppend).use { outputStream ->
                val buffer = ByteArray(32768)
                var bytesRead: Int
                while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                    outputStream.write(buffer, 0, bytesRead)
                    downloadedBytes += bytesRead
                    val progress = if (effectiveTotal > 0L) downloadedBytes.toFloat() / effectiveTotal.toFloat() else 0.5f
                    onProgress?.invoke(progress, downloadedBytes, effectiveTotal)
                    if (isCancelled?.invoke() == true || Thread.currentThread().isInterrupted) {
                        outputStream.flush()
                        throw CancellationException("Download cancelled for ${destination.name}")
                    }
                }
                outputStream.flush()
            }
        } finally {
            conn.disconnect()
        }

        // Verify exact file size
        if (tmpFile.length() < totalBytes) {
            // Keep tmpFile for resumption on next attempt
            throw IOException("Stream interrupted / truncated: expected $totalBytes bytes, received ${tmpFile.length()} bytes")
        }
        if (tmpFile.length() > totalBytes) {
            tmpFile.delete()
            throw IllegalStateException("Downloaded file exceeds expected size: expected $totalBytes, got ${tmpFile.length()}")
        }

        // Verify SHA-256 before atomic publication
        if (!verifyFileSha256(tmpFile, expectedSha256)) {
            tmpFile.delete()
            throw IllegalStateException("Downloaded model SHA-256 hash mismatch for ${destination.name}")
        }

        // Atomic rename / publication using .bak rollback pattern
        val bakFile = File(destination.parentFile, "${destination.name}.bak")
        val destExisted = destination.exists()
        if (destExisted) {
            if (bakFile.exists()) bakFile.delete()
            if (!destination.renameTo(bakFile)) {
                destination.copyTo(bakFile, overwrite = true)
                destination.delete()
            }
        }
        val published = tmpFile.renameTo(destination) || run {
            tmpFile.copyTo(destination, overwrite = true)
            tmpFile.delete()
            true
        }
        if (published && destination.exists() && destination.length() == totalBytes) {
            if (bakFile.exists()) bakFile.delete()
        } else {
            if (destExisted && bakFile.exists()) {
                bakFile.renameTo(destination)
            }
            throw IOException("Atomic publication failed for ${destination.name}")
        }

        cacheFileMetadata(destination, expectedSha256)
        Log.i(tag, "Model downloaded and verified successfully: ${destination.absolutePath}")
        return destination
    }

    fun getStagingDir(modelId: String, version: String): File {
        return File(modelDir, ".staging_${modelId}_v$version")
    }

    fun stageAndInstallPack(
        modelId: String,
        artifacts: List<ModelArtifact>,
        downloadProvider: (ModelArtifact, File) -> File
    ): Boolean = synchronized(getLockForModel(modelId)) {
        val desc = catalog[modelId] ?: return false

        // 1. Forbid replacement while active inference lease is held
        val leaseCount = getActiveLeaseCount(modelId)
        if (leaseCount > 0) {
            throw IllegalStateException("Cannot replace model $modelId while active inference leases are held (active leases: $leaseCount)")
        }

        // 2. Validate descriptor artifacts: ensure all declared artifacts are provided
        val declaredArtifactNames = desc.artifacts.map { it.fileName }.toSet()
        val providedArtifactNames = artifacts.map { it.fileName }.toSet()
        if (!providedArtifactNames.containsAll(declaredArtifactNames)) {
            val missing = declaredArtifactNames - providedArtifactNames
            throw IllegalArgumentException("Missing required model artifacts for $modelId: $missing")
        }

        val stagingDir = getStagingDir(modelId, desc.version)
        if (stagingDir.exists()) stagingDir.deleteRecursively()
        stagingDir.mkdirs()

        val backupDir = File(modelDir, ".backup_${modelId}_${System.currentTimeMillis()}")

        try {
            // 3. Stage all artifacts and verify size and SHA-256
            val stagedArtifacts = mutableListOf<Pair<File, ModelArtifact>>()
            for (art in artifacts) {
                val stagedFile = File(stagingDir, art.fileName)
                downloadProvider(art, stagedFile)
                if (!stagedFile.exists() || stagedFile.length() != art.expectedSizeBytes) {
                    throw IllegalStateException("Staged file ${art.fileName} size mismatch: expected ${art.expectedSizeBytes}, got ${stagedFile.length()}")
                }
                if (!verifyFileSha256(stagedFile, art.expectedSha256)) {
                    throw IllegalStateException("Staged file ${art.fileName} hash mismatch")
                }
                stagedArtifacts.add(stagedFile to art)
            }

            // 4. Backup existing installed files
            backupDir.mkdirs()
            val backedUpFiles = mutableListOf<Pair<File, File>>()
            for (art in artifacts) {
                val destFile = File(modelDir, art.fileName)
                if (destFile.exists()) {
                    val bak = File(backupDir, art.fileName)
                    if (!destFile.renameTo(bak)) {
                        destFile.copyTo(bak, overwrite = true)
                        destFile.delete()
                    }
                    backedUpFiles.add(destFile to bak)
                }
            }

            // 5. Atomic publish staged files to destination
            val publishedFiles = mutableListOf<File>()
            try {
                for ((stagedFile, art) in stagedArtifacts) {
                    val destFile = File(modelDir, art.fileName)
                    if (!stagedFile.renameTo(destFile)) {
                        stagedFile.copyTo(destFile, overwrite = true)
                        stagedFile.delete()
                    }
                    publishedFiles.add(destFile)
                }
                for (art in artifacts) {
                    val destFile = File(modelDir, art.fileName)
                    if (!destFile.exists() || destFile.length() != art.expectedSizeBytes) {
                        throw IllegalStateException("Destination artifact ${art.fileName} validation failed after move")
                    }
                    cacheFileMetadata(destFile, art.expectedSha256)
                }

                // Installation complete and verified: clean up backup and staging
                backupDir.deleteRecursively()
                stagingDir.deleteRecursively()

                val resolved = ResolvedModel(
                    modelId = modelId,
                    primaryFile = File(modelDir, desc.primaryFileName),
                    externalDataFile = desc.externalDataFileName?.let { File(modelDir, it) },
                    sha256 = desc.primarySha256,
                    version = desc.version
                )
                modelStates.getOrPut(modelId) { MutableStateFlow(ModelState.Ready(resolved)) }.value = ModelState.Ready(resolved)
                return true
            } catch (e: Exception) {
                // Rollback published files and restore from backup!
                Log.e(tag, "Installation of model $modelId failed, rolling back: ${e.message}")
                for (pub in publishedFiles) {
                    if (pub.exists()) pub.delete()
                }
                for ((dest, bak) in backedUpFiles) {
                    if (bak.exists()) {
                        bak.renameTo(dest)
                    }
                }
                throw e
            }
        } finally {
            if (backupDir.exists()) backupDir.deleteRecursively()
            if (stagingDir.exists()) stagingDir.deleteRecursively()
        }
    }

    fun acquireLease(modelId: String): ModelLease? = synchronized(getLockForModel(modelId)) {
        if (!isModelReady(modelId)) return null
        val desc = catalog[modelId] ?: return null
        activeLeases.getOrPut(modelId) { AtomicInteger(0) }.incrementAndGet()
        return ModelLease(modelId, desc.version) {
            releaseModelLease(modelId)
        }
    }

    fun acquireModelLease(modelId: String): Boolean {
        if (!isModelReady(modelId)) return false
        activeLeases.getOrPut(modelId) { AtomicInteger(0) }.incrementAndGet()
        return true
    }

    fun releaseModelLease(modelId: String) {
        activeLeases[modelId]?.let {
            val count = it.decrementAndGet()
            if (count < 0) it.set(0)
        }
    }

    fun getActiveLeaseCount(modelId: String): Int = activeLeases[modelId]?.get() ?: 0

    fun getAvailableStorageBytes(): Long {
        val stat = StatFs(context.filesDir.absolutePath)
        return stat.availableBlocksLong * stat.blockSizeLong
    }

    fun verifyModelIntegrity(modelId: String): Boolean {
        val desc = catalog[modelId] ?: return false
        val primaryFile = File(modelDir, desc.primaryFileName)
        val dataFile = desc.externalDataFileName?.let { File(modelDir, it) }

        if (!primaryFile.exists() || primaryFile.length() != desc.primarySizeBytes) return false
        if (!verifyFileSha256(primaryFile, desc.primarySha256)) return false

        if (dataFile != null) {
            if (!dataFile.exists() || dataFile.length() != desc.externalDataSizeBytes) return false
            if (!verifyFileSha256(dataFile, desc.externalDataSha256!!)) return false
        }
        return true
    }

    fun deleteOptionalModel(modelId: String): Boolean = synchronized(getLockForModel(modelId)) {
        val desc = catalog[modelId] ?: return false
        if (desc.isCoreBundled) {
            Log.w(tag, "Cannot delete core bundled model: $modelId")
            return false
        }

        if (getActiveLeaseCount(modelId) > 0) {
            Log.w(tag, "Cannot delete model $modelId: active inference lease is held")
            return false
        }

        val primary = File(modelDir, desc.primaryFileName)
        val data = desc.externalDataFileName?.let { File(modelDir, it) }

        var deleted = false
        if (primary.exists()) {
            deleted = primary.delete()
        }
        if (data != null && data.exists()) {
            data.delete()
        }

        clearCachedMetadata(desc.primaryFileName)
        if (desc.externalDataFileName != null) {
            clearCachedMetadata(desc.externalDataFileName)
        }

        modelStates[modelId]?.value = ModelState.NotInstalled
        Log.i(tag, "Deleted optional model pack $modelId: $deleted")
        return deleted
    }

    fun verifyFileSha256(file: File, expectedSha256: String): Boolean {
        if (!file.exists() || file.length() == 0L) return false
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(32768)
            var n: Int
            while (fis.read(buf).also { n = it } > 0) {
                digest.update(buf, 0, n)
            }
        }
        val actual = digest.digest().joinToString("") { "%02X".format(it.toInt() and 0xFF) }
        return actual.equals(expectedSha256, ignoreCase = true)
    }

    fun isHashCachedValid(file: File, expectedSha256: String): Boolean {
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val name = file.name
        val storedHash = prefs.getString("${name}_sha256", null)
        val storedLen = prefs.getLong("${name}_length", -1L)
        val storedMod = prefs.getLong("${name}_modified", -1L)

        return storedHash.equals(expectedSha256, ignoreCase = true) &&
                storedLen == file.length() &&
                storedMod == file.lastModified()
    }

    fun cacheFileMetadata(file: File, expectedSha256: String) {
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val name = file.name
        prefs.edit()
            .putString("${name}_sha256", expectedSha256)
            .putLong("${name}_length", file.length())
            .putLong("${name}_modified", file.lastModified())
            .apply()
    }

    private fun clearCachedMetadata(fileName: String) {
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs.edit()
            .remove("${fileName}_sha256")
            .remove("${fileName}_length")
            .remove("${fileName}_modified")
            .apply()
    }
}
