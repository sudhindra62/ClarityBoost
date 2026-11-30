package com.clarityboost.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.clarityboost.app.ai.landmarks.FaceMeshLandmarkProvider
import com.clarityboost.app.analytics.AnalyticsManager
import com.clarityboost.app.data.enhancement.DeviceCapabilityManager
import com.clarityboost.app.data.enhancement.EnhancementAlgorithms
import com.clarityboost.app.data.enhancement.EnhancementQualitySelector
import com.clarityboost.app.data.enhancement.LocalImageEnhancer
import com.clarityboost.app.data.enhancement.ProcessingThrottler
import com.clarityboost.app.data.enhancement.SceneAnalyzer
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.utils.MediaStoreSaver
import com.google.firebase.analytics.FirebaseAnalytics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.android.OpenCVLoader
import java.io.File
import java.io.FileOutputStream

/**
 * WP3J Full On-Device Acceptance & Visual Quality Experiment Runner.
 *
 * Executes all 13 runnable enhancement modes, Natural AI Clarity profiles (LIGHT/NATURAL/STRONG),
 * True Hair-Aware Matting, Smart Eraser, MediaStore gallery export (Pictures/ClarityBoost),
 * and cancellation cleanup via the production 9-handler EnhancementStageExecutor on emulator-5554.
 */
@RunWith(AndroidJUnit4::class)
class WP3JFullAcceptanceAndExperimentsTest {

    private val tag = "ClarityBoostWP3J"
    private lateinit var context: Context
    private lateinit var deviceCapability: DeviceCapabilityManager
    private lateinit var sceneAnalyzer: SceneAnalyzer
    private lateinit var throttler: ProcessingThrottler
    private lateinit var qualitySelector: EnhancementQualitySelector
    private lateinit var landmarkProvider: FaceMeshLandmarkProvider
    private lateinit var localImageEnhancer: LocalImageEnhancer
    private lateinit var outputDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val openCvLoaded = try {
            System.loadLibrary("opencv_java4")
            true
        } catch (_: Throwable) {
            OpenCVLoader.initDebug()
        }
        assertTrue("OpenCV must initialize cleanly", openCvLoaded)

        outputDir = File(context.getExternalFilesDir(null), "wp3j_outputs").apply { mkdirs() }

        deviceCapability = DeviceCapabilityManager(context, AnalyticsManager(FirebaseAnalytics.getInstance(context)))
        sceneAnalyzer = SceneAnalyzer(context, deviceCapability)
        throttler = ProcessingThrottler(context)
        qualitySelector = EnhancementQualitySelector(context, throttler)

        val modelAssetManager = ModelAssetManager(context)
        val modelPackManager = ModelPackManager(context, modelAssetManager)
        landmarkProvider = FaceMeshLandmarkProvider(context, modelPackManager)
        landmarkProvider.initialize()

        val ortFaceRestorer = OrtFaceRestorer(modelAssetManager)
        val ortUpscaler = OrtUpscaler(modelAssetManager)
        val ortDeblurrer = OrtDeblurrer(modelAssetManager)
        val adaptiveUpscaler = AdaptiveUpscaler(context, ortUpscaler)

        val stageExecutor = EnhancementStageExecutor(
            sceneAnalyzer = sceneAnalyzer,
            algorithms = EnhancementAlgorithms,
            ortUpscaler = ortUpscaler,
            ortFaceRestorer = ortFaceRestorer,
            ortDeblurrer = ortDeblurrer,
            eyeIrisHandler = EyeIrisRefinementStageHandler(landmarkProvider),
            teethHandler = TeethRefinementStageHandler(landmarkProvider),
            portraitRelightHandler = PortraitRelightStageHandler(landmarkProvider),
            adaptiveUpscaler = adaptiveUpscaler
        )

        localImageEnhancer = LocalImageEnhancer(
            context = context,
            sceneAnalyzer = sceneAnalyzer,
            algorithms = EnhancementAlgorithms,
            ortUpscaler = ortUpscaler,
            ortFaceRestorer = ortFaceRestorer,
            throttler = throttler,
            qualitySelector = qualitySelector,
            deviceCapabilityManager = deviceCapability,
            stageExecutor = stageExecutor,
            ortDeblurrer = ortDeblurrer
        )
    }

    @After
    fun tearDown() {
        landmarkProvider.close()
    }

    private fun stageInputUri(fileName: String): Uri {
        val cacheDir = File(context.cacheDir, "pictures").apply { mkdirs() }
        val dst = File(cacheDir, fileName)
        val src = File("/data/local/tmp", fileName)
        assertTrue("Test input missing at ${src.absolutePath}", src.exists() && src.length() > 0L)
        src.copyTo(dst, overwrite = true)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dst)
    }

    private fun loadBitmap(fileName: String): Bitmap {
        val src = File("/data/local/tmp", fileName)
        assertTrue("Test input missing at ${src.absolutePath}", src.exists() && src.length() > 0L)
        return BitmapFactory.decodeFile(src.absolutePath)
            ?: throw IllegalStateException("Failed to decode $fileName")
    }

    private fun savePng(bitmap: Bitmap, outName: String): File {
        val outFile = File(outputDir, outName)
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        Log.i(tag, "SAVED_ARTIFACT name=$outName bytes=${outFile.length()} dims=${bitmap.width}x${bitmap.height}")
        return outFile
    }

    private fun runModeBatch(modes: List<EnhancementType>, labelsToRun: List<String> = listOf("TEST_01", "TEST_02")) = runBlocking {
        val allInputs = mapOf(
            "TEST_01" to stageInputUri("TEST_01_Male_Low_Quality_Input.png"),
            "TEST_02" to stageInputUri("TEST_02_Male_Low_Quality_Input.jpeg")
        )
        for (label in labelsToRun) {
            val inputUri = allInputs.getValue(label)
            for (mode in modes) {
                val jobId = "wp3j_${label}_${mode.featureId}"
                val t0 = System.currentTimeMillis()
                val res = localImageEnhancer.enhance(
                    inputUri = inputUri,
                    type = mode,
                    jobId = jobId,
                    featureId = mode.featureId
                )
                val dt = System.currentTimeMillis() - t0
                assertTrue("Mode ${mode.featureId} on $label must succeed: ${res.exceptionOrNull()}", res.isSuccess)
                val file = res.getOrThrow()
                assertTrue("Output missing for $jobId", file.exists() && file.length() > 0L)

                val decoded = BitmapFactory.decodeFile(file.absolutePath)
                assertNotNull("Output must decode cleanly for $jobId", decoded)
                val exported = savePng(decoded!!, "${label}_${mode.featureId}.png")
                decoded.recycle()
                Log.i(tag, "EXPERIMENT_PASS label=$label feature=${mode.featureId} durationMs=$dt out=${exported.name}")
            }
        }
    }

    @Test
    fun test01a_algorithmicModes_test01And02() {
        runModeBatch(
            listOf(
                EnhancementType.DENOISE,
                EnhancementType.SCRATCH_REMOVAL,
                EnhancementType.BACKGROUND_ENHANCE,
                EnhancementType.COLOR_CORRECTION,
                EnhancementType.LOW_LIGHT,
                EnhancementType.JPEG_ARTIFACT,
                EnhancementType.SHARPEN
            )
        )
    }

    @Test
    fun test01b_neuralPortraitAndAuto_test01And02() {
        runModeBatch(
            listOf(
                EnhancementType.AUTO,
                EnhancementType.FACE_RESTORE,
                EnhancementType.OLD_PHOTO,
                EnhancementType.AI_BEAUTIFY
            )
        )
    }

    @Test
    fun test01c_deblurNafnet_test01And02() {
        runModeBatch(listOf(EnhancementType.DEBLUR))
    }

    @Test
    fun test01d_upscale_test01() {
        runModeBatch(listOf(EnhancementType.UPSCALE), listOf("TEST_01"))
    }

    @Test
    fun test01e_upscale_test02() {
        runModeBatch(listOf(EnhancementType.UPSCALE), listOf("TEST_02"))
    }

    @Test
    fun test02_naturalClarityProfiles_matting_and_smartEraser() = runBlocking {
        val inputs = listOf(
            "TEST_01" to loadBitmap("TEST_01_Male_Low_Quality_Input.png"),
            "TEST_02" to loadBitmap("TEST_02_Male_Low_Quality_Input.jpeg")
        )
        val config = qualitySelector.selectConfig()
        val deviceProfile = deviceCapability.getProfile()
        val clarityHandler = NaturalClarityStageHandler(EnhancementAlgorithms)
        val mattingHandler = BackgroundDefocusStageHandler()
        val eraserHandler = ScratchInpaintStageHandler()

        for ((label, bmp) in inputs) {
            val analysis = sceneAnalyzer.analyze(bmp)
            for (profile in NaturalClarityProfile.values()) {
                val ctx = StageExecutionContext(
                    planId = "wp3j_nc_${label}_${profile.id}",
                    featureId = "ai_auto_enhance",
                    currentBitmap = bmp,
                    originalSourceBitmap = bmp,
                    sceneAnalysis = analysis,
                    config = config,
                    profile = deviceProfile,
                    onProgress = null,
                    isCancelled = { false },
                    currentStage = EnhancementStage(
                        stageId = EnhancementStageId.NATURAL_CLARITY,
                        parameters = mapOf("profile" to profile)
                    )
                )
                val out = clarityHandler.execute(ctx)
                savePng(out, "${label}_natural_clarity_${profile.id}.png")
                if (out !== bmp) out.recycle()
            }

            val mattingCtx = StageExecutionContext(
                planId = "wp3j_matte_$label",
                featureId = "background_enhance",
                currentBitmap = bmp,
                originalSourceBitmap = bmp,
                sceneAnalysis = analysis,
                config = config,
                profile = deviceProfile,
                onProgress = null,
                isCancelled = { false },
                currentStage = EnhancementStage(EnhancementStageId.BACKGROUND_DEFOCUS)
            )
            val defocusOut = mattingHandler.execute(mattingCtx)
            savePng(defocusOut, "${label}_matting_defocus.png")
            val matteAlpha = mattingCtx.extraParameters["matting_alpha_matte"] as? Bitmap
            assertNotNull("Alpha matte must be produced for $label", matteAlpha)
            savePng(matteAlpha!!, "${label}_matting_alpha.png")
            val cutout = mattingCtx.extraParameters["matting_subject_cutout"] as? Bitmap
            assertNotNull("Subject cutout must be produced for $label", cutout)
            savePng(cutout!!, "${label}_matting_cutout.png")

            val manualMask = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
            Canvas(manualMask).drawCircle(40f, 40f, 24f, Paint().apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            })
            val eraserCtx = StageExecutionContext(
                planId = "wp3j_eraser_$label",
                featureId = "scratch_removal",
                currentBitmap = bmp,
                originalSourceBitmap = bmp,
                sceneAnalysis = analysis,
                config = config,
                profile = deviceProfile,
                onProgress = null,
                isCancelled = { false },
                currentStage = EnhancementStage(
                    stageId = EnhancementStageId.SCRATCH_INPAINT,
                    parameters = mapOf("manual_mask" to manualMask)
                )
            )
            val erasedOut = eraserHandler.execute(eraserCtx)
            savePng(erasedOut, "${label}_smart_eraser_manual.png")
            manualMask.recycle()
        }
    }

    @Test
    fun test03_mediaStoreGalleryExport_colorizeTruthfulness_and_cancellation() = runBlocking {
        assertEquals(
            "ai_colorization must remain non-runnable PLANNED_PHASE6",
            FeatureCapabilityStatus.PLANNED_PHASE6,
            EnhancementRegistry.FEATURES["ai_colorization"]?.status
        )

        val test01Uri = stageInputUri("TEST_01_Male_Low_Quality_Input.png")
        val enhanceRes = localImageEnhancer.enhance(
            inputUri = test01Uri,
            type = EnhancementType.AUTO,
            jobId = "wp3j_mediastore_01",
            featureId = "ai_auto_enhance"
        )
        assertTrue(enhanceRes.isSuccess)
        val cachedFile = enhanceRes.getOrThrow()

        val saver = MediaStoreSaver(context)
        val displayName = "WP3J_TEST_01_Gallery_${System.currentTimeMillis()}.png"
        val saveRes = saver.saveImageToGallery(cachedFile, displayName)
        assertTrue("MediaStoreSaver failed: ${saveRes.exceptionOrNull()}", saveRes.isSuccess)
        val galleryUri = saveRes.getOrThrow()

        val cursor = context.contentResolver.query(
            galleryUri,
            arrayOf(MediaStore.MediaColumns.IS_PENDING, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DISPLAY_NAME),
            null,
            null,
            null
        )
        assertNotNull("MediaStore query must return cursor", cursor)
        cursor!!.use {
            assertTrue("Gallery entry must exist", it.moveToFirst())
            val pendingIdx = it.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
            if (pendingIdx >= 0) {
                assertEquals("IS_PENDING must be cleared (0)", 0, it.getInt(pendingIdx))
            }
            val relIdx = it.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
            if (relIdx >= 0) {
                assertTrue(it.getString(relIdx).contains("Pictures/ClarityBoost"))
            }
        }
        val decodedGallery = context.contentResolver.openInputStream(galleryUri)?.use { BitmapFactory.decodeStream(it) }
        assertNotNull("Published Gallery URI must decode back cleanly", decodedGallery)
        assertTrue(decodedGallery!!.width > 0 && decodedGallery.height > 0)
        decodedGallery.recycle()

        // Cancellation cleanup check
        val cancelJobId = "wp3j_cancel_${System.currentTimeMillis()}"
        var cancelledAsExpected = false
        try {
            val cancelRes = localImageEnhancer.enhance(
                inputUri = test01Uri,
                type = EnhancementType.AUTO,
                jobId = cancelJobId,
                featureId = "ai_auto_enhance",
                isCancelled = { true }
            )
            cancelledAsExpected = cancelRes.isFailure && cancelRes.exceptionOrNull() is CancellationException
        } catch (_: CancellationException) {
            cancelledAsExpected = true
        }
        assertTrue("Cancelled run must fail or throw CancellationException", cancelledAsExpected)
        val leakedFile = File(context.cacheDir, "enhanced/$cancelJobId.png")
        assertFalse("Cancelled run must not leave enhanced cache file", leakedFile.exists())
    }
}
