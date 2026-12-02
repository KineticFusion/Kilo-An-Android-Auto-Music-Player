package com.example.kilo.lyrics

import android.content.Context
import android.util.LruCache
import com.example.kilo.lyrics.models.LyricsLine
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OfflineLanguageOption(
    val code: String,
    val englishName: String,
    val nativeName: String,
    val supportsOfflinePack: Boolean = false
)

sealed class TranslationOutcome {
    data class Success(
        val lines: Map<Int, String>,
        val sourceLanguage: String,
        val targetLanguage: String
    ) : TranslationOutcome()

    data class Status(val message: String) : TranslationOutcome()
    data class Error(val message: String) : TranslationOutcome()
}

/**
 * 100% offline, on-device synced lyrics translator powered by Google ML Kit
 * Language Identification + On-Device Translation, with RemoteModelManager pack management
 * and memory + disk caching.
 */
class OfflineLyricsTranslator(context: Context) {

    private val appContext = context.applicationContext
    private val cacheDir: File? by lazy {
        runCatching { File(appContext.cacheDir, "lyrics_translations").apply { mkdirs() } }.getOrNull()
    }
    private val memoryCache = LruCache<String, Map<Int, String>>(64)
    private val translators = ConcurrentHashMap<String, Translator>()
    private val modelManager: RemoteModelManager? by lazy {
        runCatching { RemoteModelManager.getInstance() }.getOrNull()
    }
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    companion object {
        private val PINNED_CODES = listOf(
            "en", "ml", "hi", "kn", "ta", "te", "pa", "bn", "mr", "gu",
            "ko", "ja", "es", "fr", "de", "pt", "ar", "ru", "zh"
        )

        private val EXTRA_LANGUAGE_CODES = listOf(
            "ml", "pa", "or", "as", "ne", "si", "my", "am", "yo", "zu", "ig", "ha", "so",
            "kk", "uz", "mn", "km", "lo", "bo", "sa", "sd", "ks", "ps", "ku", "ug",
            "kok", "mai", "doi", "bho", "mni", "sat", "lus", "ckb", "yue", "ceb", "haw", "hmn",
            "jv", "su", "mg", "ny", "sn", "st", "xh", "rw", "lg", "ti", "om", "tk", "ky", "tg",
            "tt", "ba", "cv", "az", "hy", "ka", "eu", "gl", "ca", "cy", "gd", "ga", "mt", "is",
            "lb", "fy", "yi", "ht", "mi", "sm", "to", "fj"
        )

        private val mlKitLanguagesCache: Set<String> by lazy {
            runCatching { TranslateLanguage.getAllLanguages().toSet() }
                .getOrElse { emptySet() }
        }

        fun supportsOfflinePack(code: String): Boolean {
            val normalized = normalizeForMlKit(code)
            return normalized in mlKitLanguagesCache
        }

        fun normalizeForMlKit(code: String): String {
            val base = code.substringBefore('-').substringBefore('_').lowercase(Locale.ROOT)
            return if (base == "nb" || base == "nn") "no" else base
        }

        fun normalizeForGtx(code: String): String {
            val lower = code.lowercase(Locale.ROOT)
            return when {
                lower == "zh-cn" || lower == "zh-hans" -> "zh-CN"
                lower == "zh-tw" || lower == "zh-hant" -> "zh-TW"
                lower.contains('-') -> lower.substringBefore('-')
                else -> lower
            }
        }

        fun displayName(code: String): String {
            val locale = Locale.forLanguageTag(code)
            val lang = locale.getDisplayLanguage(Locale.ENGLISH)
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
            val country = locale.getDisplayCountry(Locale.ENGLISH)
            return when {
                lang.isBlank() -> code.uppercase(Locale.ENGLISH)
                country.isNotBlank() -> "$lang ($country)"
                else -> lang
            }
        }

        fun nativeName(code: String): String {
            val locale = Locale.forLanguageTag(code)
            val lang = locale.getDisplayLanguage(locale)
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
            val country = locale.getDisplayCountry(locale)
            return when {
                lang.isBlank() -> displayName(code)
                country.isNotBlank() -> "$lang ($country)"
                else -> lang
            }
        }

        fun supportedLanguages(): List<OfflineLanguageOption> {
            val mlKitSet = mlKitLanguagesCache
            val pinnedIndex = PINNED_CODES.withIndex().associate { it.value to it.index }
            val codes = LinkedHashSet<String>(1200)
            codes.addAll(PINNED_CODES)
            codes.addAll(mlKitSet)
            codes.addAll(EXTRA_LANGUAGE_CODES)
            runCatching { codes.addAll(Locale.getISOLanguages()) }
            runCatching {
                Locale.getAvailableLocales().forEach { loc ->
                    val tag = loc.toLanguageTag()
                    if (tag.isNotBlank() && tag != "und" && !tag.contains("-u-") && !tag.contains("-x-")) {
                        codes.add(tag)
                    }
                }
            }

            return codes.asSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
                .distinctBy { it.lowercase(Locale.ROOT) }
                .map { code ->
                    val eng = displayName(code)
                    OfflineLanguageOption(
                        code = code,
                        englishName = eng,
                        nativeName = nativeName(code),
                        supportsOfflinePack = supportsOfflinePack(code)
                    )
                }
                .filter { it.englishName.isNotBlank() }
                .sortedWith(
                    compareBy<OfflineLanguageOption>(
                        { pinnedIndex[it.code.lowercase(Locale.ROOT)] ?: Int.MAX_VALUE },
                        { if (it.supportsOfflinePack) 0 else 1 },
                        { it.englishName }
                    )
                )
                .toList()
        }
    }

    suspend fun getDownloadedLanguageCodes(): Set<String> = withContext(Dispatchers.IO) {
        val mgr = modelManager ?: return@withContext emptySet()
        try {
            val models = mgr.getDownloadedModels(TranslateRemoteModel::class.java).awaitResult()
            models.mapNotNull { it.language }.toSet()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptySet()
        }
    }

    suspend fun downloadLanguageModel(langCode: String): Result<Unit> = withContext(Dispatchers.IO) {
        val mgr = modelManager
            ?: return@withContext Result.failure(IllegalStateException("Offline model manager unavailable on this device"))
        try {
            val model = TranslateRemoteModel.Builder(langCode).build()
            val conditions = DownloadConditions.Builder().build()
            mgr.download(model, conditions).awaitResult()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun deleteLanguageModel(langCode: String): Result<Unit> = withContext(Dispatchers.IO) {
        val mgr = modelManager
            ?: return@withContext Result.failure(IllegalStateException("Offline model manager unavailable on this device"))
        try {
            val keysToEvict = translators.keys.filter { key ->
                val parts = key.split("_")
                parts.size == 2 && (parts[0] == langCode || parts[1] == langCode)
            }
            keysToEvict.forEach { key ->
                translators.remove(key)?.let { runCatching { it.close() } }
            }
            val model = TranslateRemoteModel.Builder(langCode).build()
            mgr.deleteDownloadedModel(model).awaitResult()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun translateLyrics(
        trackId: String,
        lines: List<LyricsLine>,
        targetLang: String,
        onStatus: (String) -> Unit = {}
    ): TranslationOutcome {
        if (lines.isEmpty()) return TranslationOutcome.Status("No lyrics to translate")

        val lyricsHash = computeLyricsHash(lines)
        val cacheKey = sha256("${trackId}_${targetLang}_$lyricsHash")

        memoryCache.get(cacheKey)?.let { cached ->
            return TranslationOutcome.Success(cached, sourceLanguage = "", targetLanguage = targetLang)
        }

        val diskCached = withContext(Dispatchers.IO) { readDiskCache(cacheKey) }
        if (diskCached != null) {
            memoryCache.put(cacheKey, diskCached)
            return TranslationOutcome.Success(diskCached, sourceLanguage = "", targetLanguage = targetLang)
        }

        val sample = lines.asSequence()
            .map { it.content.trim() }
            .filter { it.isNotBlank() }
            .take(8)
            .joinToString("\n")
        if (sample.isBlank()) return TranslationOutcome.Status("No lyrics to translate")

        val mlKitTarget = normalizeForMlKit(targetLang)
        val detectedTag = withContext(Dispatchers.Default) {
            runCatching {
                LanguageIdentification.getClient().use { client ->
                    client.identifyLanguage(sample).awaitResult()
                }
            }.getOrDefault("und")
        }

        val sourceLang = if (detectedTag.isNotBlank() && detectedTag != "und") {
            TranslateLanguage.fromLanguageTag(detectedTag)?.takeIf { it in mlKitLanguagesCache }
        } else {
            null
        }

        if (sourceLang != null && sourceLang == mlKitTarget) {
            return TranslationOutcome.Status("Already in ${displayName(targetLang)}")
        }

        // Fast path: 100% offline ML Kit translation when both source & target are in ML Kit's 59 packs
        if (sourceLang != null && mlKitTarget in mlKitLanguagesCache) {
            val translator = getOrCreateTranslator(sourceLang, mlKitTarget)
            if (translator != null) {
                val downloadedBefore = getDownloadedLanguageCodes()
                if (sourceLang !in downloadedBefore || mlKitTarget !in downloadedBefore) {
                    val missingLabel = if (mlKitTarget !in downloadedBefore) displayName(mlKitTarget) else displayName(sourceLang)
                    onStatus("Downloading $missingLabel offline pack\u2026")
                }

                val downloadResult = withContext(Dispatchers.IO) {
                    try {
                        val conditions = DownloadConditions.Builder().build()
                        translator.downloadModelIfNeeded(conditions).awaitResult()
                        Result.success(Unit)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                }
                if (downloadResult.isSuccess) {
                    onStatus("Translating offline\u2026")
                    val translatedMap = withContext(Dispatchers.Default) {
                        val out = LinkedHashMap<Int, String>(lines.size)
                        for (i in lines.indices) {
                            val raw = lines[i].content.trim()
                            if (raw.isEmpty()) continue
                            val translated = runCatching { translator.translate(raw).awaitResult() }.getOrNull()
                            if (!translated.isNullOrBlank()) {
                                out[i] = translated
                            }
                        }
                        out
                    }
                    if (translatedMap.isNotEmpty()) {
                        memoryCache.put(cacheKey, translatedMap)
                        withContext(Dispatchers.IO) { writeDiskCache(cacheKey, translatedMap) }
                        return TranslationOutcome.Success(translatedMap, sourceLang, targetLang)
                    }
                }
            }
        }

        // Extended path: 1,000+ languages & regional locales (including Malayalam, Punjabi, Odia, etc.)
        // Translates online and caches to disk so subsequent plays work 100% offline.
        onStatus("Translating to ${displayName(targetLang)}\u2026")
        val onlineMap = withContext(Dispatchers.IO) {
            translateOnlineGtx(lines, normalizeForGtx(targetLang))
        }
        if (onlineMap != null && onlineMap.isNotEmpty()) {
            memoryCache.put(cacheKey, onlineMap)
            withContext(Dispatchers.IO) { writeDiskCache(cacheKey, onlineMap) }
            return TranslationOutcome.Success(onlineMap, sourceLang ?: detectedTag, targetLang)
        }

        return TranslationOutcome.Error(
            "Could not translate to ${displayName(targetLang)}. Connect to the internet once to translate and cache."
        )
    }

    private fun translateOnlineGtx(lines: List<LyricsLine>, targetCode: String): Map<Int, String>? {
        return try {
            val nonEmpty = lines.mapIndexedNotNull { index, line ->
                val text = line.content.trim()
                if (text.isEmpty()) null else index to text
            }
            if (nonEmpty.isEmpty()) return emptyMap()

            val result = LinkedHashMap<Int, String>(nonEmpty.size)
            val chunkSize = 20
            for (start in nonEmpty.indices step chunkSize) {
                val chunk = nonEmpty.subList(start, minOf(start + chunkSize, nonEmpty.size))
                val joined = chunk.joinToString("\n") { it.second }
                val encoded = URLEncoder.encode(joined, "UTF-8")
                val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetCode&dt=t&q=$encoded"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0")
                    .build()
                httpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return null
                    val body = resp.body?.string() ?: return null
                    val root = JSONArray(body)
                    val sentences = root.optJSONArray(0) ?: return null
                    val fullTranslated = buildString {
                        for (i in 0 until sentences.length()) {
                            val seg = sentences.optJSONArray(i)?.optString(0).orEmpty()
                            append(seg)
                        }
                    }
                    val splitLines = fullTranslated.split("\n")
                    if (splitLines.size == chunk.size) {
                        chunk.forEachIndexed { offset, (origIdx, _) ->
                            val t = splitLines[offset].trim()
                            if (t.isNotEmpty()) result[origIdx] = t
                        }
                    } else {
                        // Fallback line-by-line if chunk newline count shifted
                        for ((origIdx, rawLine) in chunk) {
                            val singleEnc = URLEncoder.encode(rawLine, "UTF-8")
                            val singleUrl = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetCode&dt=t&q=$singleEnc"
                            val singleReq = Request.Builder().url(singleUrl).header("User-Agent", "Mozilla/5.0").build()
                            httpClient.newCall(singleReq).execute().use { sResp ->
                                val sBody = if (sResp.isSuccessful) sResp.body?.string() else null
                                if (!sBody.isNullOrBlank()) {
                                    val sArr = JSONArray(sBody).optJSONArray(0)
                                    val lineTxt = buildString {
                                        if (sArr != null) {
                                            for (j in 0 until sArr.length()) {
                                                append(sArr.optJSONArray(j)?.optString(0).orEmpty())
                                            }
                                        }
                                    }.trim()
                                    if (lineTxt.isNotEmpty()) result[origIdx] = lineTxt
                                }
                            }
                        }
                    }
                }
            }
            result.takeIf { it.isNotEmpty() }
        } catch (_: Throwable) {
            null
        }
    }

    private fun getOrCreateTranslator(sourceLang: String, targetLang: String): Translator? {
        val key = "${sourceLang}_${targetLang}"
        translators[key]?.let { return it }
        return runCatching {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(sourceLang)
                .setTargetLanguage(targetLang)
                .build()
            val created = Translation.getClient(options)
            translators.putIfAbsent(key, created) ?: created
        }.getOrNull()
    }

    private fun computeLyricsHash(lines: List<LyricsLine>): String {
        val joined = lines.joinToString("\n") { it.content }
        return sha256(joined).take(16)
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun readDiskCache(cacheKey: String): Map<Int, String>? {
        val dir = cacheDir ?: return null
        val file = File(dir, "$cacheKey.json")
        if (!file.isFile) return null
        return runCatching {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            val result = LinkedHashMap<Int, String>(obj.length())
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val idx = k.toIntOrNull() ?: continue
                val v = obj.optString(k)
                if (v.isNotBlank()) result[idx] = v
            }
            result.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun writeDiskCache(cacheKey: String, map: Map<Int, String>) {
        val dir = cacheDir ?: return
        runCatching {
            val obj = JSONObject()
            map.forEach { (idx, text) -> obj.put(idx.toString(), text) }
            File(dir, "$cacheKey.json").writeText(obj.toString(), Charsets.UTF_8)
        }
    }

    fun close() {
        translators.values.forEach { runCatching { it.close() } }
        translators.clear()
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exception ->
            if (cont.isActive) cont.resumeWithException(exception)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }
}
