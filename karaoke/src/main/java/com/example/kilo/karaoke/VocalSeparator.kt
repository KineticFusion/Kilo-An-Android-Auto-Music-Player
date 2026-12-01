package com.example.kilo.karaoke

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class KaraokeModelEngine(
    val id: String,
    val title: String,
    val subtitle: String,
    val fileName: String,
    val approxMb: Int,
    val primaryUrl: String,
    val minBytes: Long,
    val fallbackUrl: String = ""
) {
    DSP_ONLY(
        id = "dsp_only",
        title = "DSP Only",
        subtitle = "Instant Mid-Side + 200 Hz bass-preserving cut · 0 MB",
        fileName = "",
        approxMb = 0,
        primaryUrl = "",
        minBytes = 0L
    ),
    MDX_KARA_LITE(
        id = "mdx_kara_lite",
        title = "MDX-Net Lite",
        subtitle = "Fast AI vocal isolation · ~28 MB",
        fileName = "UVR_MDXNET_KARA.onnx",
        approxMb = 28,
        primaryUrl = "https://huggingface.co/notabilia/uvr5-models/resolve/main/UVR_MDXNET_KARA.onnx",
        minBytes = 20_000_000L
    ),
    MDX_KARA_2(
        id = "mdx_kara_2",
        title = "MDX-Net Kara 2 (Recommended)",
        subtitle = "Balanced studio vocal isolation · ~50 MB",
        fileName = "UVR_MDXNET_KARA_2.onnx",
        approxMb = 50,
        primaryUrl = "https://huggingface.co/notabilia/uvr5-models/resolve/main/UVR_MDXNET_KARA_2.onnx",
        minBytes = 40_000_000L,
        fallbackUrl = "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/UVR_MDXNET_KARA_2.onnx"
    ),
    MDX_INST_HQ3(
        id = "mdx_inst_hq3",
        title = "MDX-Net Studio HQ",
        subtitle = "Highest quality instrumental separation · ~64 MB",
        fileName = "UVR-MDX-NET-Inst_HQ_3.onnx",
        approxMb = 64,
        primaryUrl = "https://huggingface.co/notabilia/uvr5-models/resolve/main/UVR-MDX-NET-Inst_HQ_3.onnx",
        minBytes = 50_000_000L
    );

    companion object {
        fun fromId(id: String?): KaraokeModelEngine =
            entries.firstOrNull { it.id == id } ?: MDX_KARA_2
    }
}

enum class SeparationOverlap(val id: String, val label: String, val stepRatio: Float) {
    FAST_25("fast_25", "Fast 25% Overlap", 0.75f),
    SMOOTH_50("smooth_50", "Smooth 50% Overlap", 0.50f);

    companion object {
        fun fromId(id: String?): SeparationOverlap =
            entries.firstOrNull { it.id == id } ?: FAST_25
    }
}

/**
 * On-device vocal separator supporting selectable MDX-Net ONNX models with automatic
 * model download, atomic caching, 44.1 kHz stereo decode/resample, and mixed-radix STFT/iSTFT.
 */
class VocalSeparator(private val context: Context) {

    private var ortEnvironment: OrtEnvironment? = null
    private var mdxSession: OrtSession? = null
    private var loadedEngine: KaraokeModelEngine? = null
    private val activeSessionLock = Any()

    private var modelNFft: Int = DEFAULT_N_FFT
    private var modelHop: Int = DEFAULT_HOP
    private var modelDimF: Int = DEFAULT_DIM_F
    private var modelDimT: Int = DEFAULT_DIM_T
    private var modelCompensate: Float = 1.0f

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(MODEL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(MODEL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    companion object {
        private const val TAG = "VocalSeparator"
        private const val MODEL_DIR_NAME = "karaoke_models"
        private const val MODEL_TIMEOUT_SECONDS = 30L

        const val SAMPLE_RATE = 44100
        const val DEFAULT_N_FFT = 6144
        const val DEFAULT_HOP = 1024
        const val DEFAULT_DIM_F = 2048
        const val DEFAULT_DIM_T = 256
    }

    fun modelsDir(): File = File(context.filesDir, MODEL_DIR_NAME)

    fun modelFile(engine: KaraokeModelEngine = KaraokeModelEngine.MDX_KARA_2): File =
        File(modelsDir(), engine.fileName.ifBlank { "DSP_ONLY" })

    fun tempModelFile(engine: KaraokeModelEngine): File =
        File(modelsDir(), "${engine.fileName}.tmp")

    fun isModelCached(engine: KaraokeModelEngine = KaraokeModelEngine.MDX_KARA_2): Boolean {
        if (engine == KaraokeModelEngine.DSP_ONLY) return true
        val f = modelFile(engine)
        return f.exists() && f.length() >= engine.minBytes
    }

    fun cachedModelSizeMb(engine: KaraokeModelEngine): Float? {
        if (engine == KaraokeModelEngine.DSP_ONLY) return 0f
        val f = modelFile(engine)
        return if (f.exists() && f.length() >= engine.minBytes) {
            f.length() / (1024f * 1024f)
        } else {
            null
        }
    }

    fun cleanupLeftoverTemp(engine: KaraokeModelEngine? = null) {
        if (engine != null && engine != KaraokeModelEngine.DSP_ONLY) {
            val tmp = tempModelFile(engine)
            if (tmp.exists()) runCatching { tmp.delete() }
        } else {
            KaraokeModelEngine.entries.filter { it != KaraokeModelEngine.DSP_ONLY }.forEach { eng ->
                val tmp = tempModelFile(eng)
                if (tmp.exists()) runCatching { tmp.delete() }
            }
        }
    }

    fun closeSession() {
        synchronized(activeSessionLock) {
            runCatching { mdxSession?.close() }
            mdxSession = null
            loadedEngine = null
        }
    }

    fun clearCachedStems(stemsCacheDir: File?) {
        stemsCacheDir?.takeIf { it.exists() && it.isDirectory }?.listFiles()?.forEach { child ->
            if (child.name.endsWith("_instrumental.wav") || child.name.endsWith("_vocals.wav")) {
                runCatching { child.delete() }
            }
        }
    }

    fun deleteModelAndStems(engine: KaraokeModelEngine, stemsCacheDir: File? = null) {
        if (loadedEngine == engine) {
            closeSession()
        }
        if (engine != KaraokeModelEngine.DSP_ONLY) {
            cleanupLeftoverTemp(engine)
            val f = modelFile(engine)
            if (f.exists()) runCatching { f.delete() }
        }
        stemsCacheDir?.takeIf { it.exists() && it.isDirectory }?.listFiles()?.forEach { child ->
            runCatching { child.delete() }
        }
    }

    fun downloadModelWithProgress(
        engine: KaraokeModelEngine,
        onProgress: (percent: Int, downloadedMb: Float, totalMb: Float) -> Unit,
        onCallCreated: (okhttp3.Call?) -> Unit
    ): Result<Float> {
        if (engine == KaraokeModelEngine.DSP_ONLY) return Result.success(0f)
        val dir = modelsDir()
        if (!dir.exists()) dir.mkdirs()
        val targetFile = modelFile(engine)
        if (targetFile.exists() && targetFile.length() >= engine.minBytes) {
            return Result.success(targetFile.length() / (1024f * 1024f))
        }
        val tempFile = tempModelFile(engine)
        var lastError = "Download failed"
        val urls = listOfNotNull(
            engine.primaryUrl.takeIf { it.isNotBlank() },
            engine.fallbackUrl.takeIf { it.isNotBlank() }
        )
        for (url in urls) {
            try {
                if (tempFile.exists()) tempFile.delete()
                val req = Request.Builder().url(url).get().build()
                val call = httpClient.newCall(req)
                onCallCreated(call)
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        lastError = "HTTP ${resp.code}"
                        return@use
                    }
                    val body = resp.body ?: run {
                        lastError = "Empty response"
                        return@use
                    }
                    val totalBytes = body.contentLength()
                    val totalMb = if (totalBytes > 0L) totalBytes / (1024f * 1024f) else engine.approxMb.toFloat()
                    var downloadedBytes = 0L
                    var lastReportedPct = -1

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloadedBytes += read
                                val dlMb = downloadedBytes / (1024f * 1024f)
                                val pct = if (totalBytes > 0L) {
                                    ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                } else {
                                    ((dlMb / totalMb.coerceAtLeast(1f)) * 100f).toInt().coerceIn(0, 99)
                                }
                                if (pct != lastReportedPct) {
                                    lastReportedPct = pct
                                    onProgress(pct, dlMb, totalMb)
                                }
                            }
                            output.flush()
                        }
                    }

                    if (tempFile.exists() && tempFile.length() >= engine.minBytes) {
                        if (targetFile.exists()) targetFile.delete()
                        if (tempFile.renameTo(targetFile)) {
                            val finalMb = targetFile.length() / (1024f * 1024f)
                            onProgress(100, finalMb, finalMb)
                            return Result.success(finalMb)
                        } else {
                            lastError = "Could not save model file"
                        }
                    } else {
                        lastError = "Incomplete model download"
                    }
                }
            } catch (e: Exception) {
                lastError = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            } finally {
                onCallCreated(null)
                if (tempFile.exists()) runCatching { tempFile.delete() }
            }
        }
        return Result.failure(IllegalStateException(lastError))
    }

    suspend fun initialize(
        engine: KaraokeModelEngine = KaraokeModelEngine.MDX_KARA_2,
        onDownloadProgress: ((Float) -> Unit)? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (engine == KaraokeModelEngine.DSP_ONLY) return@withContext false
        if (mdxSession != null && loadedEngine == engine) return@withContext true
        try {
            if (loadedEngine != engine) {
                runCatching { mdxSession?.close() }
                mdxSession = null
                loadedEngine = null
            }

            val dir = modelsDir()
            if (!dir.exists()) dir.mkdirs()

            val targetFile = modelFile(engine)
            if (!targetFile.exists() || targetFile.length() < engine.minBytes) {
                val dl = downloadModelWithProgress(
                    engine = engine,
                    onProgress = { pct, _, _ -> onDownloadProgress?.invoke(pct / 100f) },
                    onCallCreated = {}
                )
                if (dl.isFailure) return@withContext false
            }

            val env = ortEnvironment ?: OrtEnvironment.getEnvironment().also { ortEnvironment = it }
            val session = createSessionSafely(env, targetFile) ?: return@withContext false
            synchronized(activeSessionLock) {
                if (mdxSession != null && loadedEngine == engine) {
                    runCatching { session.close() }
                } else {
                    runCatching { mdxSession?.close() }
                    mdxSession = session
                    loadedEngine = engine
                    inspectModelMetadata(session, engine)
                }
            }
            Log.i(TAG, "MDX-Net (${engine.id}) ready: nFft=$modelNFft hop=$modelHop dimF=$modelDimF dimT=$modelDimT comp=$modelCompensate")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize MDX-Net model (${engine.id})", e)
            runCatching { mdxSession?.close() }
            mdxSession = null
            loadedEngine = null
            false
        }
    }

    private fun createSessionSafely(env: OrtEnvironment, modelFile: File): OrtSession? {
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
        // Run on CPU XNNPACK; avoid addNnapi() to prevent vendor mtk-neuron_shim native SIGSEGV on teardown.
        val xnnpack = runCatching {
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(threads)
                setInterOpNumThreads(1)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                runCatching { addConfigEntry("session.use_xnnpack", "1") }
                runCatching { addConfigEntry("session.intra_op.allow_spinning", "1") }
            }
            env.createSession(modelFile.absolutePath, opts)
        }.getOrNull()
        if (xnnpack != null) return xnnpack

        return runCatching {
            val cpuOpts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(threads)
                setInterOpNumThreads(1)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            env.createSession(modelFile.absolutePath, cpuOpts)
        }.getOrNull()
    }

    private fun inspectModelMetadata(session: OrtSession, engine: KaraokeModelEngine) {
        modelNFft = if (engine == KaraokeModelEngine.MDX_INST_HQ3) 7680 else DEFAULT_N_FFT
        modelHop = DEFAULT_HOP
        modelDimF = if (engine == KaraokeModelEngine.MDX_INST_HQ3) 3072 else DEFAULT_DIM_F
        modelDimT = DEFAULT_DIM_T
        modelCompensate = 1.0f

        runCatching {
            val meta = session.metadata.customMetadata
            listOf("sep_meta", "model_config").forEach { jsonKey ->
                meta[jsonKey]?.takeIf { it.isNotBlank() }?.let { raw ->
                    runCatching {
                        val obj = JSONObject(raw)
                        if (obj.has("n_fft")) modelNFft = obj.optInt("n_fft", modelNFft).coerceAtLeast(1024)
                        if (obj.has("hop_length")) modelHop = obj.optInt("hop_length", modelHop).coerceAtLeast(256)
                        if (obj.has("dim_f")) modelDimF = obj.optInt("dim_f", modelDimF).coerceAtLeast(256)
                        if (obj.has("dim_t")) modelDimT = obj.optInt("dim_t", modelDimT).coerceAtLeast(64)
                        if (obj.has("compensate")) modelCompensate = obj.optDouble("compensate", 1.0).toFloat()
                    }
                }
            }
            meta["n_fft"]?.toIntOrNull()?.takeIf { it >= 1024 }?.let { modelNFft = it }
            meta["hop_length"]?.toIntOrNull()?.takeIf { it >= 256 }?.let { modelHop = it }
            meta["dim_f"]?.toIntOrNull()?.takeIf { it >= 256 }?.let { modelDimF = it }
            meta["dim_t"]?.toIntOrNull()?.takeIf { it >= 64 }?.let { modelDimT = it }
            meta["compensate"]?.toFloatOrNull()?.takeIf { it > 0f }?.let { modelCompensate = it }

            val inputInfo = session.inputInfo.values.firstOrNull()?.info as? TensorInfo
            val shape = inputInfo?.shape
            if (shape != null && shape.size == 4) {
                val f = shape[2].toInt()
                val t = shape[3].toInt()
                if (f > 0) modelDimF = f
                if (t > 0) modelDimT = t
                // Infer n_fft from dim_f if metadata omitted it
                if (!meta.containsKey("n_fft") && !meta.containsKey("sep_meta") && !meta.containsKey("model_config")) {
                    modelNFft = when {
                        modelDimF >= 3072 -> 7680
                        else -> 6144
                    }
                }
            }
        }
    }

    private val separationMutex = kotlinx.coroutines.sync.Mutex()

    suspend fun separateVocals(
        inputFile: File,
        outputDir: File,
        overlap: SeparationOverlap = SeparationOverlap.FAST_25,
        progressCallback: ((Float) -> Unit)? = null
    ): Pair<File, File>? = separationMutex.withLock {
        withContext(Dispatchers.IO) {
            val baseName = inputFile.nameWithoutExtension
            val vocalsFile = File(outputDir, "${baseName}_vocals.wav")
            val instFile = File(outputDir, "${baseName}_instrumental.wav")

            // Re-use cached stems immediately if present
            if (vocalsFile.exists() && vocalsFile.length() > 44L &&
                instFile.exists() && instFile.length() > 44L
            ) {
                Log.i(TAG, "Reusing existing cached stems for $baseName")
                return@withContext vocalsFile to instFile
            }

            val session = mdxSession ?: return@withContext null
            val env = ortEnvironment ?: return@withContext null
            val inputName = session.inputNames.firstOrNull() ?: return@withContext null

            try {
                if (!outputDir.exists()) outputDir.mkdirs()
                val extracted = extractAudioToFloatArray(inputFile) ?: return@withContext null
            val rawStereo = extracted.first
            val srcRate = extracted.second
            if (rawStereo.size < 4) return@withContext null

            val audio44k = if (srcRate != SAMPLE_RATE) {
                resampleStereo(rawStereo, srcRate, SAMPLE_RATE)
            } else {
                rawStereo
            }
            val totalFrames = audio44k.size / 2
            if (totalFrames < modelNFft) return@withContext null

            val nFft = modelNFft
            val hop = modelHop
            val dimF = modelDimF
            val dimT = modelDimT
            val freqBinsAll = nFft / 2 + 1
            val activeBins = min(dimF, freqBinsAll)

            val hannWindow = DoubleArray(nFft) { n ->
                0.5 - 0.5 * cos(2.0 * PI * n / nFft)
            }

            val padSamples = nFft / 2
            val paddedFrames = totalFrames + 2 * padSamples
            val totalStftFrames = ((paddedFrames - nFft) / hop) + 1
            val chunkStepFrames = (dimT * overlap.stepRatio).toInt().coerceIn(dimT / 4, dimT - 16)
            val fadeFrames = ((dimT - chunkStepFrames) / 2).coerceIn(8, 32)
            val numChunks = ceil(totalStftFrames.toDouble() / chunkStepFrames).toInt().coerceAtLeast(1)

            val instAccum = FloatArray(audio44k.size)
            val weightAccum = FloatArray(totalFrames)

            val tensorData = FloatArray(4 * dimF * dimT)
            val tensorShape = longArrayOf(1L, 4L, dimF.toLong(), dimT.toLong())
            val chPlaneSize = dimF * dimT

            val fftEngine = FastFft(nFft)
            val workers = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
            val fftPool = java.util.concurrent.Executors.newFixedThreadPool(workers) { r ->
                Thread(r, "KiloKaraokeFft").apply { isDaemon = true }
            }
            val workerRe = Array(workers) { DoubleArray(nFft) }
            val workerIm = Array(workers) { DoubleArray(nFft) }
            val accumLock = Any()

            try {
                for (chunkIdx in 0 until numChunks) {
                    coroutineContext.ensureActive()
                    val frameStart = chunkIdx * chunkStepFrames
                    tensorData.fill(0f)

                    // Parallel dual-channel packed Forward STFT: Z[n] = L[n] + i*R[n] (2x fewer FFTs across 4 cores)
                    fftPool.invokeAll((0 until workers).map { w ->
                        java.util.concurrent.Callable {
                            val re = workerRe[w]
                            val im = workerIm[w]
                            val tFrom = w * dimT / workers
                            val tTo = (w + 1) * dimT / workers
                            for (t in tFrom until tTo) {
                                val globalFrame = frameStart + t
                                val sampleCenterStart = globalFrame * hop - padSamples
                                for (n in 0 until nFft) {
                                    val sIdx = sampleCenterStart + n
                                    if (sIdx in 0 until totalFrames) {
                                        val hw = hannWindow[n]
                                        re[n] = audio44k[sIdx * 2].toDouble() * hw
                                        im[n] = audio44k[sIdx * 2 + 1].toDouble() * hw
                                    } else {
                                        re[n] = 0.0
                                        im[n] = 0.0
                                    }
                                }
                                fftEngine.transform(re, im, inverse = false)
                                tensorData[t] = re[0].toFloat()
                                tensorData[chPlaneSize + t] = 0f
                                tensorData[2 * chPlaneSize + t] = im[0].toFloat()
                                tensorData[3 * chPlaneSize + t] = 0f
                                for (f in 1 until activeBins) {
                                    val nf = nFft - f
                                    val outIdx = f * dimT + t
                                    tensorData[outIdx] = (0.5 * (re[f] + re[nf])).toFloat()
                                    tensorData[chPlaneSize + outIdx] = (0.5 * (im[f] - im[nf])).toFloat()
                                    tensorData[2 * chPlaneSize + outIdx] = (0.5 * (im[f] + im[nf])).toFloat()
                                    tensorData[3 * chPlaneSize + outIdx] = (-0.5 * (re[f] - re[nf])).toFloat()
                                }
                            }
                        }
                    }).forEach { it.get() }

                    val outArray: FloatArray = synchronized(activeSessionLock) {
                        val activeSess = mdxSession ?: return@withContext null
                        OnnxTensor.createTensor(
                            env,
                            FloatBuffer.wrap(tensorData),
                            tensorShape
                        ).use { inputTensor ->
                            activeSess.run(mapOf(inputName to inputTensor)).use { results ->
                                val outTensor = results[0] as OnnxTensor
                                val fb = outTensor.floatBuffer
                                FloatArray(fb.remaining()).also { fb.get(it) }
                            }
                        }
                    }

                    val comp = modelCompensate.toDouble()
                    // Parallel dual-channel packed Inverse iSTFT: Z[k] = L[k] + i*R[k]
                    fftPool.invokeAll((0 until workers).map { w ->
                        java.util.concurrent.Callable {
                            val re = workerRe[w]
                            val im = workerIm[w]
                            val tFrom = w * dimT / workers
                            val tTo = (w + 1) * dimT / workers
                            for (t in tFrom until tTo) {
                                val globalFrame = frameStart + t
                                val sampleCenterStart = globalFrame * hop - padSamples
                                if (sampleCenterStart >= totalFrames) break

                                val fadeIn = if (chunkIdx > 0 && t < fadeFrames) (t + 1) / fadeFrames.toFloat() else 1f
                                val fadeOut = if (chunkIdx < numChunks - 1 && t >= dimT - fadeFrames) (dimT - t) / fadeFrames.toFloat() else 1f
                                val chunkWeight = min(fadeIn, fadeOut)

                                re.fill(0.0)
                                im.fill(0.0)
                                for (f in 0 until activeBins) {
                                    val idx = f * dimT + t
                                    val lr = outArray[idx].toDouble() * comp
                                    val li = outArray[chPlaneSize + idx].toDouble() * comp
                                    val rr = outArray[2 * chPlaneSize + idx].toDouble() * comp
                                    val ri = outArray[3 * chPlaneSize + idx].toDouble() * comp
                                    re[f] = lr - ri
                                    im[f] = li + rr
                                    if (f > 0 && f < nFft / 2) {
                                        re[nFft - f] = lr + ri
                                        im[nFft - f] = rr - li
                                    }
                                }
                                fftEngine.transform(re, im, inverse = true)
                                synchronized(accumLock) {
                                    for (n in 0 until nFft) {
                                        val sIdx = sampleCenterStart + n
                                        if (sIdx in 0 until totalFrames) {
                                            val wHann = hannWindow[n] * chunkWeight
                                            instAccum[sIdx * 2] += (re[n] * wHann).toFloat()
                                            instAccum[sIdx * 2 + 1] += (im[n] * wHann).toFloat()
                                            weightAccum[sIdx] += (hannWindow[n] * wHann).toFloat()
                                        }
                                    }
                                }
                            }
                        }
                    }).forEach { it.get() }

                    progressCallback?.invoke(((chunkIdx + 1).toFloat() / numChunks.toFloat()).coerceIn(0f, 1f))
                }
            } finally {
                fftPool.shutdownNow()
            }

            for (s in 0 until totalFrames) {
                val norm = weightAccum[s].coerceAtLeast(1e-6f)
                val instL = (instAccum[s * 2] / norm).coerceIn(-1f, 1f)
                val instR = (instAccum[s * 2 + 1] / norm).coerceIn(-1f, 1f)
                instAccum[s * 2] = instL
                instAccum[s * 2 + 1] = instR
                audio44k[s * 2] = (audio44k[s * 2] - instL).coerceIn(-1f, 1f)
                audio44k[s * 2 + 1] = (audio44k[s * 2 + 1] - instR).coerceIn(-1f, 1f)
            }

            val baseName = inputFile.nameWithoutExtension
            val vocalsFile = File(outputDir, "${baseName}_vocals.wav")
            val instFile = File(outputDir, "${baseName}_instrumental.wav")

            saveWav(vocalsFile, audio44k, SAMPLE_RATE)
            saveWav(instFile, instAccum, SAMPLE_RATE)

            if (vocalsFile.exists() && vocalsFile.length() > 44L &&
                instFile.exists() && instFile.length() > 44L
            ) {
                vocalsFile to instFile
            } else {
                null
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            Log.e(TAG, "MDX-Net vocal separation failed", t)
            null
        }
    }
}

    /**
     * Mixed-radix FFT supporting N = 2^k, 3 * 2^k (6144), and 15 * 2^k (7680).
     */
    private fun fftMixedRadix(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        val n = re.size
        if (n % 5 == 0) {
            fftRadix5Outer(re, im, inverse)
            return
        }
        if (n % 3 == 0) {
            fftRadix3Outer(re, im, inverse)
            return
        }
        fftRadix2(re, im, inverse)
    }

    private fun fftRadix5Outer(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        val n = re.size
        val m = n / 5
        val subRe = Array(5) { DoubleArray(m) }
        val subIm = Array(5) { DoubleArray(m) }
        for (k in 0 until m) {
            val base = k * 5
            for (p in 0 until 5) {
                subRe[p][k] = re[base + p]
                subIm[p][k] = im[base + p]
            }
        }
        for (p in 0 until 5) {
            if (m % 3 == 0) fftRadix3Outer(subRe[p], subIm[p], inverse) else fftRadix2(subRe[p], subIm[p], inverse)
        }
        val sign = if (inverse) 1.0 else -1.0
        val w5Cos = DoubleArray(5) { j -> cos(sign * 2.0 * PI * j / 5.0) }
        val w5Sin = DoubleArray(5) { j -> sin(sign * 2.0 * PI * j / 5.0) }
        val tRe = DoubleArray(5)
        val tIm = DoubleArray(5)
        for (k in 0 until m) {
            for (p in 0 until 5) {
                val ang = sign * 2.0 * PI * p * k / n
                val c = cos(ang)
                val s = sin(ang)
                tRe[p] = subRe[p][k] * c - subIm[p][k] * s
                tIm[p] = subRe[p][k] * s + subIm[p][k] * c
            }
            for (j in 0 until 5) {
                var sumRe = 0.0
                var sumIm = 0.0
                for (p in 0 until 5) {
                    val idx = (j * p) % 5
                    val wc = w5Cos[idx]
                    val ws = w5Sin[idx]
                    sumRe += tRe[p] * wc - tIm[p] * ws
                    sumIm += tRe[p] * ws + tIm[p] * wc
                }
                re[k + j * m] = sumRe
                im[k + j * m] = sumIm
            }
        }
        if (inverse) {
            val inv5 = 1.0 / 5.0
            for (i in 0 until n) {
                re[i] *= inv5
                im[i] *= inv5
            }
        }
    }

    private fun fftRadix3Outer(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        val n = re.size
        val m = n / 3
        val r0 = DoubleArray(m); val i0 = DoubleArray(m)
        val r1 = DoubleArray(m); val i1 = DoubleArray(m)
        val r2 = DoubleArray(m); val i2 = DoubleArray(m)

        for (k in 0 until m) {
            val idx = k * 3
            r0[k] = re[idx]; i0[k] = im[idx]
            r1[k] = re[idx + 1]; i1[k] = im[idx + 1]
            r2[k] = re[idx + 2]; i2[k] = im[idx + 2]
        }

        fftRadix2(r0, i0, inverse)
        fftRadix2(r1, i1, inverse)
        fftRadix2(r2, i2, inverse)

        val sign = if (inverse) 1.0 else -1.0
        val w3Re = -0.5
        val w3Im = sign * (sqrt(3.0) * 0.5)
        val w3SqRe = -0.5
        val w3SqIm = -w3Im

        val baseAngle = sign * 2.0 * PI / n
        for (k in 0 until m) {
            val ang1 = baseAngle * k
            val c1 = cos(ang1); val s1 = sin(ang1)
            val ang2 = ang1 * 2.0
            val c2 = cos(ang2); val s2 = sin(ang2)

            val aRe = r0[k]; val aIm = i0[k]
            val bRe = r1[k] * c1 - i1[k] * s1
            val bIm = r1[k] * s1 + i1[k] * c1
            val cRe = r2[k] * c2 - i2[k] * s2
            val cIm = r2[k] * s2 + i2[k] * c2

            re[k] = aRe + bRe + cRe
            im[k] = aIm + bIm + cIm

            re[k + m] = aRe + (bRe * w3Re - bIm * w3Im) + (cRe * w3SqRe - cIm * w3SqIm)
            im[k + m] = aIm + (bRe * w3Im + bIm * w3Re) + (cRe * w3SqIm + cIm * w3SqRe)

            re[k + 2 * m] = aRe + (bRe * w3SqRe - bIm * w3SqIm) + (cRe * w3Re - cIm * w3Im)
            im[k + 2 * m] = aIm + (bRe * w3SqIm + bIm * w3SqRe) + (cRe * w3Im + cIm * w3Re)
        }

        if (inverse) {
            val inv3 = 1.0 / 3.0
            for (k in 0 until n) {
                re[k] *= inv3
                im[k] *= inv3
            }
        }
    }

    private fun fftRadix2(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        val n = re.size
        var j = 0
        for (i in 1 until n - 1) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val ang = 2.0 * PI / len * (if (inverse) 1.0 else -1.0)
            val wlenRe = cos(ang)
            val wlenIm = sin(ang)
            for (i in 0 until n step len) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until len / 2) {
                    val u = i + k
                    val v = i + k + len / 2
                    val tRe = wRe * re[v] - wIm * im[v]
                    val tIm = wRe * im[v] + wIm * re[v]
                    re[v] = re[u] - tRe
                    im[v] = im[u] - tIm
                    re[u] += tRe
                    im[u] += tIm
                    val nextWRe = wRe * wlenRe - wIm * wlenIm
                    wIm = wRe * wlenIm + wIm * wlenRe
                    wRe = nextWRe
                }
            }
            len = len shl 1
        }

        if (inverse) {
            val invN = 1.0 / n
            for (i in 0 until n) {
                re[i] *= invN
                im[i] *= invN
            }
        }
    }

    private fun resampleStereo(input: FloatArray, fromRate: Int, toRate: Int): FloatArray {
        if (fromRate == toRate) return input
        val inFrames = input.size / 2
        if (inFrames < 2) return input
        val ratio = toRate.toDouble() / fromRate.toDouble()
        val outFrames = (inFrames * ratio).toInt().coerceAtLeast(1)
        val output = FloatArray(outFrames * 2)
        for (f in 0 until outFrames) {
            val srcPos = f / ratio
            val idx = srcPos.toInt().coerceIn(0, inFrames - 2)
            val frac = (srcPos - idx).toFloat()
            val i0 = idx * 2
            val i1 = (idx + 1) * 2
            output[f * 2] = input[i0] * (1f - frac) + input[i1] * frac
            output[f * 2 + 1] = input[i0 + 1] * (1f - frac) + input[i1 + 1] * frac
        }
        return output
    }

    private fun extractAudioToFloatArray(inputFile: File): Pair<FloatArray, Int>? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(inputFile.absolutePath)
            var audioTrackIndex = -1
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME)
                if (mime != null && mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    break
                }
            }
            if (audioTrackIndex == -1) return null

            extractor.selectTrack(audioTrackIndex)
            val format = extractor.getTrackFormat(audioTrackIndex)
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val mimeType = format.getString(MediaFormat.KEY_MIME) ?: return null

            codec = MediaCodec.createDecoderByType(mimeType)
            codec.configure(format, null, null, 0)
            codec.start()

            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(0L)
            } else 0L
            val estimatedSamples = if (durationUs > 0L) {
                (((durationUs / 1_000_000.0) + 2.0) * sampleRate * channelCount)
                    .toInt()
                    .coerceIn(sampleRate * channelCount * 10, sampleRate * channelCount * 900)
            } else {
                sampleRate * channelCount * 30
            }
            var outputBuf = FloatArray(estimatedSamples)
            var pcmSize = 0
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10_000L)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)!!
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                if (outputIndex >= 0) {
                    val buf = codec.getOutputBuffer(outputIndex)
                    if (buf != null && bufferInfo.size > 0) {
                        buf.position(bufferInfo.offset)
                        buf.limit(bufferInfo.offset + bufferInfo.size)
                        buf.order(ByteOrder.LITTLE_ENDIAN)
                        val shortBuf = buf.asShortBuffer()
                        val rem = shortBuf.remaining()
                        if (pcmSize + rem > outputBuf.size) {
                            val step = sampleRate * channelCount * 30
                            outputBuf = outputBuf.copyOf(maxOf(outputBuf.size + step, pcmSize + rem))
                        }
                        while (shortBuf.hasRemaining()) {
                            outputBuf[pcmSize++] = shortBuf.get() / 32768.0f
                        }
                    }
                    codec.releaseOutputBuffer(outputIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = codec.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                }
            }

            if (channelCount == 1) {
                val stereo = FloatArray(pcmSize * 2)
                for (i in 0 until pcmSize) {
                    val s = outputBuf[i]
                    stereo[i * 2] = s
                    stereo[i * 2 + 1] = s
                }
                stereo to sampleRate
            } else if (channelCount > 2) {
                val frames = pcmSize / channelCount
                val stereo = FloatArray(frames * 2)
                for (f in 0 until frames) {
                    stereo[f * 2] = outputBuf[f * channelCount]
                    stereo[f * 2 + 1] = outputBuf[f * channelCount + 1]
                }
                stereo to sampleRate
            } else {
                (if (pcmSize == outputBuf.size) outputBuf else outputBuf.copyOf(pcmSize)) to sampleRate
            }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            Log.e(TAG, "Audio extraction failed", t)
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun saveWav(file: File, data: FloatArray, sampleRate: Int) {
        FileOutputStream(file).use { fos ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray())
                putInt(36 + data.size * 2)
                put("WAVE".toByteArray())
                put("fmt ".toByteArray())
                putInt(16)
                putShort(1)
                putShort(2)
                putInt(sampleRate)
                putInt(sampleRate * 4)
                putShort(4)
                putShort(16)
                put("data".toByteArray())
                putInt(data.size * 2)
            }
            fos.write(header.array())

            val chunkBuf = ByteBuffer.allocate(16 * 1024).order(ByteOrder.LITTLE_ENDIAN)
            for (sample in data) {
                if (chunkBuf.remaining() < 2) {
                    fos.write(chunkBuf.array(), 0, chunkBuf.position())
                    chunkBuf.clear()
                }
                val s = (sample * 32767f).coerceIn(-32768f, 32767f).toInt().toShort()
                chunkBuf.putShort(s)
            }
            if (chunkBuf.position() > 0) {
                fos.write(chunkBuf.array(), 0, chunkBuf.position())
            }
            fos.flush()
        }
    }

    fun release() {
        runCatching { mdxSession?.close() }
        mdxSession = null
        loadedEngine = null
        runCatching { ortEnvironment?.close() }
        ortEnvironment = null
    }
}

class FastFft(val n: Int) {
    init { require(n >= 2 && n and (n - 1) == 0) { "FFT size must be a power of two" } }

    private val levels = java.lang.Integer.numberOfTrailingZeros(n)
    private val half = n / 2
    private val cosT = DoubleArray(half) { cos(2.0 * PI * it / n) }
    private val sinT = DoubleArray(half) { sin(2.0 * PI * it / n) }
    private val rev = IntArray(n) { java.lang.Integer.reverse(it) ushr (32 - levels) }

    fun transform(re: DoubleArray, im: DoubleArray, inverse: Boolean = false) {
        for (i in 0 until n) {
            val j = rev[i]
            if (j > i) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        val sign = if (inverse) 1.0 else -1.0
        var quarter = 1
        if (levels % 2 == 1) {
            var i = 0
            while (i < n) {
                val r = re[i + 1]; val m = im[i + 1]
                re[i + 1] = re[i] - r; im[i + 1] = im[i] - m
                re[i] += r; im[i] += m
                i += 2
            }
            quarter = 2
        }
        while (quarter * 4 <= n) {
            val size = quarter * 4
            val step = n / size
            var i = 0
            while (i < n) {
                for (k in 0 until quarter) {
                    val a = i + k; val b = a + quarter; val c = b + quarter; val d = c + quarter
                    val k1 = k * step
                    val c1 = cosT[k1]; val s1 = sign * sinT[k1]
                    val k2 = 2 * k1
                    val c2 = cosT[k2]; val s2 = sign * sinT[k2]
                    val k3 = 3 * k1
                    val c3: Double; val s3: Double
                    if (k3 < half) { c3 = cosT[k3]; s3 = sign * sinT[k3] } else { c3 = -cosT[k3 - half]; s3 = -sign * sinT[k3 - half] }
                    val t0r = re[a]; val t0i = im[a]
                    val t1r = re[c] * c1 - im[c] * s1; val t1i = re[c] * s1 + im[c] * c1
                    val t2r = re[b] * c2 - im[b] * s2; val t2i = re[b] * s2 + im[b] * c2
                    val t3r = re[d] * c3 - im[d] * s3; val t3i = re[d] * s3 + im[d] * c3
                    val ar = t0r + t2r; val ai = t0i + t2i
                    val br = t0r - t2r; val bi = t0i - t2i
                    val cr = t1r + t3r; val ci = t1i + t3i
                    val dr = -sign * (t1i - t3i); val di = sign * (t1r - t3r)
                    re[a] = ar + cr; im[a] = ai + ci
                    re[b] = br + dr; im[b] = bi + di
                    re[c] = ar - cr; im[c] = ai - ci
                    re[d] = br - dr; im[d] = bi - di
                }
                i += size
            }
            quarter = size
        }
        if (inverse) { val s = 1.0 / n; for (i in 0 until n) { re[i] *= s; im[i] *= s } }
    }
}
