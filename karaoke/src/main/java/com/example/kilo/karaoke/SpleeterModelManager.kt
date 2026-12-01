package com.example.kilo.karaoke

import android.content.Context
import android.util.Log
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Downloads, SHA-256 verifies, and unpacks the Spleeter 2-stems FP16 ONNX bundle
 * (vocals.fp16.onnx + accompaniment.fp16.onnx) into filesDir/models/spleeter-2stems.
 */
class SpleeterModelManager(context: Context) {
    private val modelsRoot = File(context.applicationContext.filesDir, "models")
    val modelDir: File = File(modelsRoot, MODEL_ID)

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun isReady(): Boolean =
        File(modelDir, READY_MARKER).isFile &&
            vocalsModelFile().isFile &&
            accompanimentModelFile().isFile

    fun vocalsModelFile(): File = File(modelDir, "vocals.fp16.onnx")
    fun accompanimentModelFile(): File = File(modelDir, "accompaniment.fp16.onnx")

    fun sizeMb(): Float? {
        if (!isReady()) return null
        val bytes = modelDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return if (bytes > 0L) bytes / (1024f * 1024f) else null
    }

    fun cleanupTemp() {
        File(modelsRoot, "$ZIP_NAME.part").delete()
    }

    fun delete() {
        cleanupTemp()
        modelDir.deleteRecursively()
    }

    fun downloadAndInstall(
        onProgress: (percent: Int, downloadedMb: Float, totalMb: Float) -> Unit = { _, _, _ -> },
        onCallCreated: (Call?) -> Unit = {}
    ): Result<Float> = runCatching {
        if (isReady()) {
            val mb = sizeMb() ?: (UNPACKED_BYTES / (1024f * 1024f))
            onProgress(100, mb, mb)
            return@runCatching mb
        }
        modelsRoot.mkdirs()
        val partFile = File(modelsRoot, "$ZIP_NAME.part")
        partFile.delete()

        val request = Request.Builder().url(DOWNLOAD_URL).build()
        val call = http.newCall(request)
        onCallCreated(call)
        call.execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Model download failed (HTTP ${response.code})")
            }
            val body = response.body ?: throw IOException("Empty model response body")
            val totalBytes = body.contentLength().takeIf { it > 0L } ?: ZIP_BYTES
            val totalMb = totalBytes / (1024f * 1024f)
            val digest = MessageDigest.getInstance("SHA-256")
            partFile.outputStream().use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        out.write(buf, 0, read)
                        digest.update(buf, 0, read)
                        downloaded += read
                        val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99)
                        if (pct != lastPercent) {
                            lastPercent = pct
                            onProgress(pct, downloaded / (1024f * 1024f), totalMb)
                        }
                    }
                }
            }
            val sha = digest.digest().joinToString("") { "%02x".format(it) }
            if (!sha.equals(ZIP_SHA256, ignoreCase = true)) {
                partFile.delete()
                throw IOException("Downloaded model failed integrity check")
            }
        }

        unpackZip(partFile)
        val installedMb = sizeMb() ?: (UNPACKED_BYTES / (1024f * 1024f))
        onProgress(100, installedMb, installedMb)
        Log.i(TAG, "Installed Spleeter 2-stems FP16 model (${"%.1f".format(installedMb)} MB)")
        installedMb
    }

    private fun unpackZip(zipFile: File) {
        modelDir.deleteRecursively()
        modelDir.mkdirs()
        ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = File(entry.name).name
                if (entry.isDirectory || name.isBlank()) continue
                File(modelDir, name).outputStream().use { out -> zip.copyTo(out) }
            }
        }
        zipFile.delete()
        File(modelDir, READY_MARKER).writeText(ZIP_SHA256)
    }

    companion object {
        private const val TAG = "KiloSpleeterModel"
        private const val MODEL_ID = "spleeter-2stems"
        private const val ZIP_NAME = "sing-spleeter-2stems-fp16.zip"
        private const val ZIP_SHA256 = "58d3320c8161d28d70e28b0cb10d05ff5c15a5c806a3581fb720a52c41cfccb1"
        private const val ZIP_BYTES = 36_366_462L
        private const val UNPACKED_BYTES = 39_362_285L
        private const val DOWNLOAD_URL = "https://github.com/Yigder/Prism/releases/download/models-v1/$ZIP_NAME"
        private const val READY_MARKER = ".ready"
    }
}
