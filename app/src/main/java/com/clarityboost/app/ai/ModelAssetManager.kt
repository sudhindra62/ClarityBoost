package com.clarityboost.app.ai

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelAssetManager @Inject constructor(
    @ApplicationContext val context: Context
) {
    data class PreparedModel(
        val modelFile: File,
        val externalDataFile: File
    )

    private val tag = "ClarityBoostAI"
    private val prefsName = "model_integrity_cache"

    private val modelDir: File by lazy {
        File(context.filesDir, "models").apply { mkdirs() }
    }

    fun invalidateFile(fileName: String) {
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs.edit()
            .remove("${fileName}_sha256")
            .remove("${fileName}_length")
            .remove("${fileName}_modified")
            .apply()
    }

    @Synchronized
    fun prepareGfpgan(forceReverify: Boolean = false): PreparedModel {
        return prepareModel(
            modelAssetPath = "models/gfpgan_v1.4_deterministic.onnx",
            externalDataAssetPath = "models/gfpgan_v1.4_deterministic.onnx.data",
            expectedModelSha256 = "9ED7FDBC91CDF62D8389B38472CA5A9F71197E42D35795C4A01998725DD088AB",
            expectedExternalDataSha256 = "B36605EE150B4AA5C191CE6ED8036B0E63C57388E16C55E6D548E0BA4677225D",
            forceReverify = forceReverify
        )
    }

    @Synchronized
    fun prepareRealEsrgan(forceReverify: Boolean = false): PreparedModel {
        return prepareModel(
            modelAssetPath = "models/realesrgan_x4.onnx",
            externalDataAssetPath = "models/realesrgan_x4.onnx.data",
            expectedModelSha256 = "1FB6CB0D959E7FF9F89F05307EBF46FE58770A69D415DF6BDE7D4642B6D5A75C",
            expectedExternalDataSha256 = "E4D71FFA437370EC1256FD59C67CD317DD6D6BE875B1DBF838C8035459AD2444",
            forceReverify = forceReverify
        )
    }

    @Synchronized
    fun prepareNafNet(forceReverify: Boolean = false): File {
        val modelAssetPath = "models/nafnet_gopro_width32.onnx"
        val expectedSha256 = "F953E84B85F753776E9D8FB0768512CD0BD794B4814409BEF2E88CC4E07F11A5"
        val modelFile = File(modelDir, "nafnet_gopro_width32.onnx")
        Log.i(tag, "model resolved name=${modelFile.name} path=${modelFile.absolutePath}")
        copyAndVerify(modelAssetPath, modelFile, expectedSha256, forceReverify)
        Log.i(tag, "Model asset preparation complete model=${modelFile.absolutePath}")
        return modelFile
    }

    private fun prepareModel(
        modelAssetPath: String,
        externalDataAssetPath: String,
        expectedModelSha256: String,
        expectedExternalDataSha256: String,
        forceReverify: Boolean = false
    ): PreparedModel {
        val modelFile = File(modelDir, modelAssetPath.substringAfterLast('/'))
        val externalDataFile = File(modelDir, externalDataAssetPath.substringAfterLast('/'))

        Log.i(tag, "model resolved name=${modelFile.name} path=${modelFile.absolutePath}")
        Log.i(tag, "model resolved name=${externalDataFile.name} path=${externalDataFile.absolutePath}")

        copyAndVerify(modelAssetPath, modelFile, expectedModelSha256, forceReverify)
        copyAndVerify(externalDataAssetPath, externalDataFile, expectedExternalDataSha256, forceReverify)

        Log.i(tag, "Model asset preparation complete model=${modelFile.absolutePath} data=${externalDataFile.absolutePath}")
        return PreparedModel(modelFile, externalDataFile)
    }

    private fun copyAndVerify(
        assetPath: String,
        destination: File,
        expectedSha256: String,
        forceReverify: Boolean = false
    ) {
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val name = destination.name

        // Check if destination exists on disk
        if (destination.exists()) {
            // Compute full cryptographic SHA-256 to guard against same-size corruption with preserved timestamps
            val currentHash = sha256(destination)
            if (currentHash.equals(expectedSha256, ignoreCase = true)) {
                prefs.edit()
                    .putString("${name}_sha256", currentHash)
                    .putLong("${name}_length", destination.length())
                    .putLong("${name}_modified", destination.lastModified())
                    .apply()
                Log.i(tag, "Model asset hash reverified ${destination.name} sha256=$currentHash")
                return
            }
            Log.w(tag, "Model asset hash mismatch on disk for ${destination.name} (expected=$expectedSha256 actual=$currentHash); restoring immutable asset")
            destination.delete()
            invalidateFile(name)
        }

        // Extract fresh copy from APK assets if bundled
        try {
            context.assets.open(assetPath).use { input ->
                FileOutputStream(destination).use { output ->
                    input.copyTo(output)
                }
            }
        } catch (e: java.io.FileNotFoundException) {
            Log.i(tag, "Model asset $assetPath is not bundled in base APK (dynamic model pack architecture)")
            throw IllegalStateException("Model asset $assetPath is not installed. Please install the model pack via ModelPackManager.", e)
        }

        val copiedHash = sha256(destination)
        if (!copiedHash.equals(expectedSha256, ignoreCase = true)) {
            destination.delete()
            invalidateFile(name)
            throw IllegalStateException(
                "MODEL INTEGRITY FAILURE: ${destination.name} expected=$expectedSha256 actual=$copiedHash"
            )
        }

        prefs.edit()
            .putString("${name}_sha256", copiedHash)
            .putLong("${name}_length", destination.length())
            .putLong("${name}_modified", destination.lastModified())
            .apply()

        Log.i(tag, "Model asset copied and hash verified ${destination.name} sha256=$copiedHash")
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02X".format(it.toInt() and 0xFF) }
    }
}
