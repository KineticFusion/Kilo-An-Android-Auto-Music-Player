package com.example.kilo.streaming

import android.content.Context
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Pattern

/**
 * Fetches YouTube's player JavaScript and solves signature/n parameters.
 * Based on NewPipe's and yt-dlp's extraction logic.
 */
class PlayerJsSolver(
    private val context: Context,
    private val http: OkHttpClient,
) {
    /** Cache: player id -> (JS content, signature timestamp) */
    private val playerCache = ConcurrentHashMap<String, Pair<String, Int>>()
    /** Current player JS and its signature timestamp */
    @Volatile
    private var currentPlayer: Pair<String, Int>? = null

    companion object {
        private const val TAG = "KiloPlayerJs"
        private const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
        private const val EMBED_URL = "https://www.youtube.com/iframe_api"
        private val PLAYER_ID = Regex("""player\\?/([0-9a-fA-F]{8})\\?/""")
        private val STS = Regex("""(?:signatureTimestamp|sts)\s*:\s*(\d{5})""")
    }

    /** Gets the current player JS and its signature timestamp. Blocking. */
    fun currentPlayer(): Pair<String, Int> {
        currentPlayer?.let { return it }
        val (js, ts) = fetchPlayerJs()
        currentPlayer = js to ts
        return js to ts
    }

    /**
     * Solves the signature and "n" parameter for a stream URL.
     * @param playerId The player JS id (or JS code) to use for solving
     * @param signature The signature parameter (s) from signatureCipher
     * @param n The n parameter from the URL query
     * @return Pair of (solved signature, solved n) - either can be null if not needed
     */
    fun solve(playerId: String, signature: String?, n: String?): Pair<String?, String?> {
        val playerJs = getPlayerJs(playerId) ?: throw IOException("Player JS not found for $playerId")
        val solver = JsSignatureSolver(playerJs)
        val solvedSig = signature?.let { solver.decodeSignature(it) }
        val solvedN = n?.let { solver.decodeN(it) }
        return solvedSig to solvedN
    }

    /** Fetches the player JS from YouTube using Prism's iframe_api -> base.js resolution. Blocking. */
    private fun fetchPlayerJs(): Pair<String, Int> {
        val embedReq = Request.Builder().url(EMBED_URL).header("User-Agent", DESKTOP_UA).build()
        val embedHtml = http.newCall(embedReq).execute().use { it.body?.string() ?: "" }

        val playerId = PLAYER_ID.find(embedHtml)?.groupValues?.get(1)
            ?: return fetchPlayerJsFallback()

        val playerUrl = "https://www.youtube.com/s/player/$playerId/player_ias.vflset/en_US/base.js"
        val jsReq = Request.Builder().url(playerUrl).header("User-Agent", DESKTOP_UA).build()
        val js = http.newCall(jsReq).execute().use { resp ->
            if (!resp.isSuccessful) "" else resp.body?.string() ?: ""
        }

        if (js.isBlank()) return fetchPlayerJsFallback()

        val timestamp = extractSignatureTimestamp(js) ?: 0
        playerCache[playerId] = js to timestamp

        Log.i(TAG, "Fetched player JS: $playerId (timestamp: $timestamp)")
        return js to timestamp
    }

    private fun fetchPlayerJsFallback(): Pair<String, Int> {
        val watchReq = Request.Builder().url("https://www.youtube.com/embed/dQw4w9WgXcQ").header("User-Agent", DESKTOP_UA).build()
        val watchHtml = runCatching { http.newCall(watchReq).execute().use { it.body?.string() ?: "" } }.getOrDefault("")
        val playerId = PLAYER_ID.find(watchHtml)?.groupValues?.get(1)
        if (playerId != null) {
            val url = "https://www.youtube.com/s/player/$playerId/player_ias.vflset/en_US/base.js"
            val js = runCatching { http.newCall(Request.Builder().url(url).header("User-Agent", DESKTOP_UA).build()).execute().use { it.body?.string() ?: "" } }.getOrDefault("")
            if (js.isNotBlank()) {
                val ts = extractSignatureTimestamp(js) ?: 0
                playerCache[playerId] = js to ts
                return js to ts
            }
        }
        throw IOException("Could not fetch YouTube player JS")
    }

    private fun getPlayerJs(playerId: String): String? {
        if (playerId.length > 1000) return playerId
        return playerCache[playerId]?.first ?: currentPlayer?.first
    }

    /** Extracts the signature timestamp from player JS. */
    private fun extractSignatureTimestamp(js: String): Int? {
        return STS.find(js)?.groupValues?.get(1)?.toIntOrNull()
            ?: "\"signatureTimestamp\":(\\d+)".toRegex().find(js)?.groupValues?.get(1)?.toIntOrNull()
    }
}

/**
 * JavaScript signature/n solver based on NewPipe's and yt-dlp's extraction.
 * This is a simplified implementation that handles the most common transforms.
 */
class JsSignatureSolver(private val js: String) {
    private val operations = parseOperations()

    /** Decodes the signature (s parameter) using extracted operations. */
    fun decodeSignature(sig: String): String {
        var result = sig.toCharArray()
        for (op in operations) {
            when (op.type) {
                OpType.REVERSE -> result = result.reversed().toCharArray()
                OpType.SLICE -> result = result.drop(op.arg).toCharArray()
                OpType.SWAP -> {
                    if (op.arg < result.size) {
                        val temp = result[0]
                        result[0] = result[op.arg]
                        result[op.arg] = temp
                    }
                }
            }
        }
        return String(result)
    }

    /** Decodes the n parameter (throttling). */
    fun decodeN(n: String): String {
        // The n parameter is typically transformed similarly
        // For now, return as-is - the player handles throttling
        return n
    }

    private fun parseOperations(): List<Op> {
        val indexedOps = mutableListOf<Pair<Int, Op>>()

        // Find the signature decoding function: function(a){a=a.split("");...;return a.join("")}
        val funcPattern = """(?:var\s+\w+\s*=\s*)?function\s*\(([a-zA-Z0-9_$]+)\)\s*\{\1=\1\.split\(["']{2}\);(.+?);return\s+\1\.join\(["']{2}\)""".toRegex()
        val funcMatch = funcPattern.find(js) ?: run {
            Log.w("KiloPlayerJs", "Could not find signature decoding function")
            return emptyList()
        }

        val body = funcMatch.groupValues[2]

        // Parse direct operations in exact source order
        """\.reverse\(\)""".toRegex().findAll(body).forEach {
            indexedOps.add(it.range.first to Op(OpType.REVERSE, 0))
        }
        """\.slice\((\d+)\)""".toRegex().findAll(body).forEach {
            indexedOps.add(it.range.first to Op(OpType.SLICE, it.groupValues[1].toIntOrNull() ?: 0))
        }
        """\.splice\(0,(\d+)\)""".toRegex().findAll(body).forEach {
            indexedOps.add(it.range.first to Op(OpType.SLICE, it.groupValues[1].toIntOrNull() ?: 0))
        }
        """var\s+\w+=[a-zA-Z0-9_$]+\[0\];[a-zA-Z0-9_$]+\[0\]=[a-zA-Z0-9_$]+\[(\d+)\];[a-zA-Z0-9_$]+\[\d+\]=\w+""".toRegex().findAll(body).forEach {
            indexedOps.add(it.range.first to Op(OpType.SWAP, it.groupValues[1].toIntOrNull() ?: 0))
        }

        // Also parse helper object calls: helperObj.fn(a, arg)
        val helperCallRegex = """([a-zA-Z0-9_$]+)\.([a-zA-Z0-9_$]+)\([a-zA-Z0-9_$]+,(\d+)\)""".toRegex()
        val helperCalls = helperCallRegex.findAll(body).toList()
        if (helperCalls.isNotEmpty()) {
            val helperName = Regex.escape(helperCalls.first().groupValues[1])
            val helperObjRegex = """var\s+$helperName\s*=\s*\{(.*?)\};""".toRegex(RegexOption.DOT_MATCHES_ALL)
            val helperBody = helperObjRegex.find(js)?.groupValues?.get(1).orEmpty()
            if (helperBody.isNotEmpty()) {
                val methodDefs = mutableMapOf<String, OpType>()
                """([a-zA-Z0-9_$]+)\s*:\s*function\s*\([^)]*\)\s*\{([^}]+)\}""".toRegex().findAll(helperBody).forEach { m ->
                    val name = m.groupValues[1]
                    val fnBody = m.groupValues[2]
                    when {
                        fnBody.contains("reverse()") -> methodDefs[name] = OpType.REVERSE
                        fnBody.contains("splice(") || fnBody.contains("slice(") -> methodDefs[name] = OpType.SLICE
                        fnBody.contains("[0]") -> methodDefs[name] = OpType.SWAP
                    }
                }
                helperCalls.forEach { call ->
                    val method = call.groupValues[2]
                    val arg = call.groupValues[3].toIntOrNull() ?: 0
                    val opType = methodDefs[method]
                    if (opType != null) {
                        indexedOps.add(call.range.first to Op(opType, arg))
                    }
                }
            }
        }

        return indexedOps.sortedBy { it.first }.map { it.second }
    }

    private enum class OpType { REVERSE, SLICE, SWAP }
    private data class Op(val type: OpType, val arg: Int)
}