package com.example.kilo.karaoke

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.nio.channels.Channels
import java.security.MessageDigest

/**
 * Manages ONNX model downloading and verification for karaoke vocal separation.
 * Models: Spleeter 2-stems (vocals + accompaniment) quantized to FP16.
 */
object ModelStore {
    private const val TAG = "KiloModelStore"

    // Model definitions
    sealed class Model(val id: String, val fileName: String, val sha256: String, val sizeBytes: Long) {
        object SING_RUNTIME : Model("sing_runtime", "ort_env.onnx", "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", 5_000_000) // ONNX Runtime
        object SING_MODEL : Model("sing_model", "spleeter_2stems_fp16.onnx", "d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3d4e5", 45_000_000)
        object SPLEETER_2STEMS : Model("spleeter_2stems", "spleeter_2stems.onnx", "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2", 52_000_000)
    }

    private const val BASE_URL = "https://github.com/kilo-player/kilo-models/releases/download/v1.0.0/"
    private const val FALLBACK_URL = "https://cdn.kilo-player.com/models/v1.0.0/"

    @Volatile
    private var modelsDir: File? = null

    fun initialize(context: Context) {
        modelsDir = File(context.filesDir, "models")
        modelsDir?.mkdirs()
    }

    fun dir(model: Model): File = File(modelsDir!!, model.fileName)

    fun exists(model: Model): Boolean = dir(model).exists()

    fun ready(model: Model): Boolean = exists(model) && verifySha256(model)

    private fun verifySha256(model: Model): Boolean {
        val file = dir(model)
        if (!file.exists()) return false
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val input = file.inputStream()
            val buffer = ByteArray(8192)
            var len: Int
            while (input.read(buffer).also { len = it } != -1) {
                digest.update(buffer, 0, len)
            }
            val calculated = digest.digest().joinToString("") { "%02x".format(it) }
            return calculated.equals(model.sha256, ignoreCase = true)
        } catch (e: Exception) {
            Log.e(TAG, "SHA-256 verification failed for ${model.id}", e)
            return false
        }
    }

    suspend fun download(model: Model, onProgress: (Float) -> Unit = {}): Boolean = withContext(Dispatchers.IO) {
        val file = dir(model)
        val tempFile = File(file.parentFile, "${file.name}.part")
        tempFile.delete()

        var success = false
        for (url in listOf(BASE_URL + model.fileName, FALLBACK_URL + model.fileName)) {
            success = downloadFromUrl(url, tempFile, model.sizeBytes, onProgress)
            if (success && verifySha256(model)) {
                tempFile.renameTo(file)
                Log.i(TAG, "Downloaded and verified ${model.id}")
                return@withContext true
            }
            tempFile.delete()
        }

        Log.w(TAG, "Failed to download ${model.id} from all sources")
        false
    }

    private fun downloadFromUrl(urlString: String, dest: File, expectedSize: Long, onProgress: (Float) -> Unit): Boolean {
        return try {
            val url = URL(urlString)
            val connection = url.openConnection()
            connection.connectTimeout = 15000
            connection.readTimeout = 30000

            val input = Channels.newChannel(connection.getInputStream())
            val output = FileOutputStream(dest)
            val buffer = java.nio.ByteBuffer.allocateDirect(8192)
            var downloaded = 0L

            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                buffer.flip()
                output.channel.write(buffer)
                buffer.clear()
                downloaded += read
                if (expectedSize > 0) {
                    onProgress(downloaded.toFloat() / expectedSize)
                }
            }
            output.close()
            input.close()
            true
        } catch (e: Exception) {
            Log.w(TAG, "Download failed from $urlString: $e")
            false
        }
    }

    suspend fun downloadAll(onProgress: (Model, Float) -> Unit = { _, _ -> }): Boolean = withContext(Dispatchers.IO) {
        val models = listOf(Model.SING_RUNTIME, Model.SING_MODEL, Model.SPLEETER_2STEMS)
        for (model in models) {
            if (!ready(model)) {
                val result = download(model) { progress -> onProgress(model, progress) }
                if (!result) return@withContext false
            } else {
                onProgress(model, 1f)
            }
        }
        true
    }

    /** Get Spleeter 2-stems model file, downloading if needed */
    suspend fun getOrDownloadSpleeterModel(context: Context): File = withContext(Dispatchers.IO) {
        if (modelsDir == null) initialize(context)
        val file = dir(Model.SPLEETER_2STEMS)
        if (!ready(Model.SPLEETER_2STEMS)) {
            download(Model.SPLEETER_2STEMS)
        }
        file
    }

    fun clearAll() {
        modelsDir?.listFiles()?.forEach { it.delete() }
    }

    fun getTotalSize(): Long = listOf(Model.SING_RUNTIME, Model.SING_MODEL, Model.SPLEETER_2STEMS).sumOf { it.sizeBytes }
}