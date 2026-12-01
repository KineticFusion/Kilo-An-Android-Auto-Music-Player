package com.example.kilo.karaoke

import android.content.Context
import android.util.Log
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Downloads and caches MDX-Net ONNX models used by OwnVocalRemover from HuggingFace.
 */
class OwnVocalRemoverModelManager(context: Context) {
    private val modelsDir = File(context.applicationContext.filesDir, "models/ownvocalremover")

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun modelFile(engine: KaraokeModelEngine): File {
        val name = when (engine) {
            KaraokeModelEngine.MDX_KARA_LITE -> "default.onnx"
            KaraokeModelEngine.MDX_KARA_2 -> "karaoke.onnx"
            KaraokeModelEngine.MDX_INST_HQ3 -> "best.onnx"
            KaraokeModelEngine.DSP_ONLY -> "karaoke.onnx"
        }
        return File(modelsDir, name)
    }

    fun isReady(engine: KaraokeModelEngine): Boolean {
        val f = modelFile(engine)
        return f.isFile && f.length() > MIN_MODEL_BYTES
    }

    fun sizeMb(engine: KaraokeModelEngine): Float? {
        val f = modelFile(engine)
        return if (f.isFile && f.length() > MIN_MODEL_BYTES) f.length() / (1024f * 1024f) else null
    }

    fun cleanupTemp(engine: KaraokeModelEngine) {
        val f = modelFile(engine)
        File(f.parentFile, "${f.name}.part").delete()
    }

    fun delete(engine: KaraokeModelEngine) {
        cleanupTemp(engine)
        modelFile(engine).delete()
    }

    fun downloadModel(
        engine: KaraokeModelEngine,
        onProgress: (percent: Int, downloadedMb: Float, totalMb: Float) -> Unit = { _, _, _ -> },
        onCallCreated: (Call?) -> Unit = {}
    ): Result<Float> = runCatching {
        val target = modelFile(engine)
        if (isReady(engine)) {
            val mb = target.length() / (1024f * 1024f)
            onProgress(100, mb, mb)
            return@runCatching mb
        }
        modelsDir.mkdirs()
        val partFile = File(modelsDir, "${target.name}.part")
        partFile.delete()

        val url = "$HF_BASE/${target.name}"
        val call = http.newCall(Request.Builder().url(url).build())
        onCallCreated(call)
        call.execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Model download failed (HTTP ${response.code})")
            }
            val body = response.body ?: throw IOException("Empty response body")
            val totalBytes = body.contentLength().takeIf { it > 0L } ?: (engine.approxMb * 1_048_576L)
            val totalMb = totalBytes / (1024f * 1024f)
            partFile.outputStream().use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastPct = -1
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        out.write(buf, 0, read)
                        downloaded += read
                        val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99)
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(pct, downloaded / (1024f * 1024f), totalMb)
                        }
                    }
                }
            }
        }
        if (partFile.length() <= MIN_MODEL_BYTES) {
            partFile.delete()
            throw IOException("Downloaded model is incomplete")
        }
        target.delete()
        if (!partFile.renameTo(target)) {
            partFile.copyTo(target, overwrite = true)
            partFile.delete()
        }
        val mb = target.length() / (1024f * 1024f)
        onProgress(100, mb, mb)
        Log.i(TAG, "Installed OwnVocalRemover ${target.name} (${"%.1f".format(mb)} MB)")
        mb
    }

    companion object {
        private const val TAG = "KiloOvrModel"
        private const val MIN_MODEL_BYTES = 5_000_000L
        private const val HF_BASE = "https://huggingface.co/ModernMube/HTDemucs_onnx/resolve/main"
    }
}
