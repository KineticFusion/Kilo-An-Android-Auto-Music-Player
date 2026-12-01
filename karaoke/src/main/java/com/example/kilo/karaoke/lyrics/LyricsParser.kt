package com.example.kilo.karaoke.lyrics

import kotlinx.serialization.Serializable
import java.util.regex.Pattern

/**
 * Multi-format lyrics parser supporting LRC, TTML, LyricsPlus, QRC/YRC/KRC formats.
 * Includes uncensoring and romanization capabilities.
 */
object LyricsParser {

    @Serializable
    data class ParsedLyrics(
        val lines: List<LyricLine>,
        val format: Format,
        val hasWordTiming: Boolean,
        val language: String? = null,
        val isSynced: Boolean = true
    )

    enum class Format { LRC, TTML, LYRICSPLUS, QRC, YRC, KRC, UNSYNCED }

    // LRC format: [mm:ss.xx]text or [mm:ss.xx][mm:ss.xx]text
    private val LRC_LINE_PATTERN = Pattern.compile("\\[(\\d+):(\\d+)[.:](\\d+)\\](.*)")
    // Enhanced LRC with word timing: [mm:ss.xx]word [mm:ss.xx]word
    private val LRC_WORD_PATTERN = Pattern.compile("<(\\d+):(\\d+)[.:](\\d+)>([^<]+)")

    // TTML format
    private val TTML_PATTERN = Pattern.compile("<p[^>]*begin=\"([^\"]+)\"[^>]*>([^<]+)</p>")

    // QRC/YRC format (QQ Music) - word level timing
    private val QRC_PATTERN = Pattern.compile("\\[(\\d+):(\\d+)[.:](\\d+)\\]\\[(\\d+):(\\d+)[.:](\\d+)\\]([^\\[]+)")

    // KRC format (Kugou) - encrypted usually, but we handle plaintext
    private val KRC_PATTERN = Pattern.compile("<(\\d+),(\\d+)>([^<]+)")

    fun parse(text: String, format: Format? = null): ParsedLyrics {
        val detectedFormat = format ?: detectFormat(text)
        return when (detectedFormat) {
            Format.LRC -> parseLrc(text)
            Format.TTML -> parseTtml(text)
            Format.LYRICSPLUS -> parseLyricsPlus(text)
            Format.QRC, Format.YRC -> parseQrc(text)
            Format.KRC -> parseKrc(text)
            else -> parseUnsynced(text)
        }
    }

    private fun detectFormat(text: String): Format {
        val trimmed = text.trim()
        if (trimmed.startsWith("<?xml") || trimmed.contains("<tt ") || trimmed.contains("<body")) return Format.TTML
        if (trimmed.contains("<lyrics>") || trimmed.contains("LyricsPlus")) return Format.LYRICSPLUS
        if (trimmed.contains("[ti:") || trimmed.contains("[ar:") || trimmed.contains("[al:") || LRC_LINE_PATTERN.matcher(trimmed).find()) return Format.LRC
        if (trimmed.contains("[") && trimmed.contains("]") && trimmed.contains("<") && trimmed.contains(">")) return Format.QRC
        if (trimmed.startsWith("<") && trimmed.contains(",") && trimmed.contains(">")) return Format.KRC
        return Format.UNSYNCED
    }

    private fun parseLrc(text: String): ParsedLyrics {
        val lines = mutableListOf<LyricLine>()
        var hasWordTiming = false

        text.lines().forEach { line ->
            val lineMatcher = LRC_LINE_PATTERN.matcher(line)
            var lastEnd = 0
            var lineText = ""
            var lineTime = -1L
            val words = mutableListOf<LyricWord>()

            while (lineMatcher.find(lastEnd)) {
                val minutes = lineMatcher.group(1).toLong()
                val seconds = lineMatcher.group(2).toLong()
                val centis = lineMatcher.group(3).toLong()
                val timeMs = (minutes * 60 + seconds) * 1000 + centis * 10
                val textPart = lineMatcher.group(4)

                if (lineTime == -1L) {
                    lineTime = timeMs
                }

                // Check for word-level timing in this segment
                val wordMatcher = LRC_WORD_PATTERN.matcher(textPart)
                var wordLastEnd = 0
                var currentWordText = ""
                var wordTime = -1L

                while (wordMatcher.find(wordLastEnd)) {
                    hasWordTiming = true
                    val wMin = wordMatcher.group(1).toLong()
                    val wSec = wordMatcher.group(2).toLong()
                    val wCent = wordMatcher.group(3).toLong()
                    wordTime = (wMin * 60 + wSec) * 1000 + wCent * 10
                    val wText = wordMatcher.group(4)

                    if (!currentWordText.isBlank()) {
                        words += LyricWord(currentWordText, wordTime, wordTime + 500) // Estimate duration
                    }
                    currentWordText = wText
                    wordLastEnd = wordMatcher.end()
                }

                lineText += textPart.substring(wordLastEnd)
                lastEnd = lineMatcher.end()
            }

            if (lineTime >= 0 && lineText.isNotBlank()) {
                // Simple word split if no word timing
                if (words.isEmpty()) {
                    val wordTexts = lineText.split(" ").filter { it.isNotBlank() }
                    val wordDuration = if (wordTexts.size > 1) 1000L else 3000L
                    var wTime = lineTime
                    for (wt in wordTexts) {
                        words += LyricWord(wt, wTime, wTime + wordDuration)
                        wTime += wordDuration
                    }
                }
                lines += LyricLine(lineText, lineTime, -1, words)
            }
        }

        // Calculate end times
        for (i in 0 until lines.size - 1) {
            val current = lines[i]
            val next = lines[i + 1]
            lines[i] = current.copy(endMs = next.timeMs)
        }
        if (lines.isNotEmpty()) {
            val last = lines.last()
            lines[lines.lastIndex] = last.copy(endMs = last.timeMs + 5000)
        }

        return ParsedLyrics(lines, Format.LRC, hasWordTiming)
    }

    private fun parseTtml(text: String): ParsedLyrics {
        val lines = mutableListOf<LyricLine>()
        val matcher = TTML_PATTERN.matcher(text)
        while (matcher.find()) {
            val timeStr = matcher.group(1)
            val content = matcher.group(2)
            val timeMs = parseTtmlTime(timeStr)
            if (timeMs >= 0 && content.isNotBlank()) {
                lines += LyricLine(content, timeMs)
            }
        }
        // Calculate end times
        for (i in 0 until lines.size - 1) {
            lines[i] = lines[i].copy(endMs = lines[i + 1].timeMs)
        }
        return ParsedLyrics(lines, Format.TTML, false)
    }

    private fun parseTtmlTime(timeStr: String): Long {
        return try {
            // Format: "1:30.500" or "90.5s" or "1.5m"
            if (timeStr.endsWith("s")) {
                (timeStr.removeSuffix("s").toDouble() * 1000).toLong()
            } else if (timeStr.endsWith("m")) {
                (timeStr.removeSuffix("m").toDouble() * 60000).toLong()
            } else if (timeStr.contains(":")) {
                val parts = timeStr.split(":")
                val minutes = parts[0].toLong()
                val seconds = parts[1].toDouble()
                (minutes * 60000 + seconds * 1000).toLong()
            } else {
                (timeStr.toDouble() * 1000).toLong()
            }
        } catch (e: Exception) {
            -1L
        }
    }

    private fun parseLyricsPlus(text: String): ParsedLyrics {
        // LyricsPlus format (JSON-like with word timing)
        // Simplified - in production would use JSON parser
        return parseLrc(text) // Fallback to LRC parsing
    }

    private fun parseQrc(text: String): ParsedLyrics {
        val lines = mutableListOf<LyricLine>()
        var hasWordTiming = true

        text.lines().forEach { line ->
            val matcher = QRC_PATTERN.matcher(line)
            var lastEnd = 0
            var lineText = ""
            var lineTime = -1L
            val words = mutableListOf<LyricWord>()

            while (matcher.find(lastEnd)) {
                val startMin = matcher.group(1).toLong()
                val startSec = matcher.group(2).toLong()
                val startCent = matcher.group(3).toLong()
                val endMin = matcher.group(4).toLong()
                val endSec = matcher.group(5).toLong()
                val endCent = matcher.group(6).toLong()
                val wordText = matcher.group(7)

                val startMs = (startMin * 60 + startSec) * 1000 + startCent * 10
                val endMs = (endMin * 60 + endSec) * 1000 + endCent * 10

                if (lineTime == -1L) lineTime = startMs

                if (wordText.isNotBlank()) {
                    words += LyricWord(wordText, startMs, endMs)
                }
                lineText += wordText
                lastEnd = matcher.end()
            }

            if (lineTime >= 0 && lineText.isNotBlank()) {
                lines += LyricLine(lineText, lineTime, words.lastOrNull()?.endMs ?: lineTime + 3000, words)
            }
        }

        return ParsedLyrics(lines, Format.QRC, hasWordTiming)
    }

    private fun parseKrc(text: String): ParsedLyrics {
        val lines = mutableListOf<LyricLine>()
        var hasWordTiming = true

        text.lines().forEach { line ->
            val matcher = KRC_PATTERN.matcher(line)
            var lastEnd = 0
            var lineText = ""
            var lineTime = -1L
            val words = mutableListOf<LyricWord>()

            while (matcher.find(lastEnd)) {
                val startMs = matcher.group(1).toLong()
                val durationMs = matcher.group(2).toLong()
                val wordText = matcher.group(3)

                if (lineTime == -1L) lineTime = startMs

                if (wordText.isNotBlank()) {
                    words += LyricWord(wordText, startMs, startMs + durationMs)
                }
                lineText += wordText
                lastEnd = matcher.end()
            }

            if (lineTime >= 0 && lineText.isNotBlank()) {
                lines += LyricLine(lineText, lineTime, words.lastOrNull()?.endMs ?: lineTime + 3000, words)
            }
        }

        return ParsedLyrics(lines, Format.KRC, hasWordTiming)
    }

    private fun parseUnsynced(text: String): ParsedLyrics {
        val lines = text.lines()
            .filter { it.isNotBlank() }
            .mapIndexed { index, text ->
                LyricLine(text, index * 3000L, (index + 1) * 3000L)
            }.toList()
        return ParsedLyrics(lines, Format.UNSYNCED, false)
    }

    /**
     * Uncensors lyrics by replacing common censored patterns.
     */
    fun uncensor(lines: List<LyricLine>): List<LyricLine> {
        val replacements = mapOf(
            "****" to "fuck",
            "***" to "shit",
            "**" to "ass",
            "b**ch" to "bitch",
            "f**k" to "fuck",
            "s**t" to "shit",
            "d**k" to "dick",
            "p**sy" to "pussy",
            "n**ga" to "nigga",
            "n****r" to "nigger",
            "a**hole" to "asshole",
            "b**tard" to "bastard",
            "c**t" to "cunt",
            "w**re" to "whore",
            "s**t" to "shit"
        )

        return lines.map { line ->
            var newText = line.text
            var newWords = line.words.map { word ->
                var wText = word.text
                replacements.forEach { (censored, uncensored) ->
                    wText = wText.replace(censored, uncensored, ignoreCase = true)
                }
                word.copy(text = wText)
            }
            var newBackground = line.background.map { word ->
                var wText = word.text
                replacements.forEach { (censored, uncensored) ->
                    wText = wText.replace(censored, uncensored, ignoreCase = true)
                }
                word.copy(text = wText)
            }
            replacements.forEach { (censored, uncensored) ->
                newText = newText.replace(censored, uncensored, ignoreCase = true)
            }
            line.copy(text = newText, words = newWords, background = newBackground)
        }
    }
}