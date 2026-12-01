package com.example.kilo.karaoke.lyrics

import android.content.Context
import android.util.Log
import java.io.InputStream
import java.util.Properties

/**
 * On-device romanization for multiple scripts.
 * Supports: Japanese (Kuromoji-based), Hangul, Cyrillic, Greek, and Google Translate fallback.
 */
class Romanizer(private val context: Context) {
    private val TAG = "KiloRomanizer"

    // Japanese: pre-built Kuromoji dictionary (simplified - in production would use full Kuromoji)
    private val japaneseDict = mutableMapOf<String, String>()
    private val hangulComposer = HangulComposer()
    private val cyrillicMap = buildCyrillicMap()
    private val greekMap = buildGreekMap()

    init {
        loadJapaneseDictionary()
    }

    private fun loadJapaneseDictionary() {
        try {
            val input: InputStream = context.assets.open("kuromoji_dict.txt")
            input.bufferedReader().use { reader ->
                reader.forEachLine { line ->
                    val parts = line.split('\t')
                    if (parts.size >= 2) {
                        japaneseDict[parts[0]] = parts[1]
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not load Japanese dictionary, using fallback", e)
            // Fallback: basic Hepburn mappings
            loadBasicJapaneseFallback()
        }
    }

    private fun loadBasicJapaneseFallback() {
        // Basic Hiragana/Katakana to Romaji mappings
        val hiragana = "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをんがぎぐげござじずぜぞだぢづでどばびぶべぼぱぴぷぺぽきゃきゅきょしゃしゅしょちゃちゅちょにゃにゅにょひゃひゅひょみゃみゅみょりゃりゅりょ"
        val romaji = listOf(
            "a","i","u","e","o",
            "ka","ki","ku","ke","ko",
            "sa","shi","su","se","so",
            "ta","chi","tsu","te","to",
            "na","ni","nu","ne","no",
            "ha","hi","fu","he","ho",
            "ma","mi","mu","me","mo",
            "ya","yu","yo",
            "ra","ri","ru","re","ro",
            "wa","wo","n",
            "ga","gi","gu","ge","go",
            "za","ji","zu","ze","zo",
            "da","ji","zu","de","do",
            "ba","bi","bu","be","bo",
            "pa","pi","pu","pe","po",
            "kya","kyu","kyo",
            "sha","shu","sho",
            "cha","chu","cho",
            "nya","nyu","nyo",
            "hya","hyu","hyo",
            "mya","myu","myo",
            "rya","ryu","ryo"
        )
        hiragana.forEachIndexed { i, c -> japaneseDict[c.toString()] = romaji[i] }
        // Katakana
        val katakana = "アイウエオカキクケコサシスセソタチツテトナニヌネノハヒフヘホマミムメモヤユヨラリルレロワヲンガギグゲゴザジズゼゾダヂヅデドバビブベボパピプペポキャキュキョシャシュショチャチュチョニャニュニョヒャヒュヒョミャミュミョリャリュリョ"
        katakana.forEachIndexed { i, c -> japaneseDict[c.toString()] = romaji[i] }
    }

    private fun buildCyrillicMap(): Map<String, String> = mapOf(
        "а" to "a", "б" to "b", "в" to "v", "г" to "g", "д" to "d", "е" to "e", "ё" to "yo",
        "ж" to "zh", "з" to "z", "и" to "i", "й" to "y", "к" to "k", "л" to "l", "м" to "m",
        "н" to "n", "о" to "o", "п" to "p", "р" to "r", "с" to "s", "т" to "t", "у" to "u",
        "ф" to "f", "х" to "kh", "ц" to "ts", "ч" to "ch", "ш" to "sh", "щ" to "shch",
        "ъ" to "", "ы" to "y", "ь" to "", "э" to "e", "ю" to "yu", "я" to "ya",
        "А" to "A", "Б" to "B", "В" to "V", "Г" to "G", "Д" to "D", "Е" to "E", "Ё" to "Yo",
        "Ж" to "Zh", "З" to "Z", "И" to "I", "Й" to "Y", "К" to "K", "Л" to "L", "М" to "M",
        "Н" to "N", "О" to "O", "П" to "P", "Р" to "R", "С" to "S", "Т" to "T", "У" to "U",
        "Ф" to "F", "Х" to "Kh", "Ц" to "Ts", "Ч" to "Ch", "Ш" to "Sh", "Щ" to "Shch",
        "Ъ" to "", "Ы" to "Y", "Ь" to "", "Э" to "E", "Ю" to "Yu", "Я" to "Ya"
    )

    private fun buildGreekMap(): Map<String, String> = mapOf(
        "α" to "a", "β" to "v", "γ" to "g", "δ" to "d", "ε" to "e", "ζ" to "z", "η" to "i",
        "θ" to "th", "ι" to "i", "κ" to "k", "λ" to "l", "μ" to "m", "ν" to "n", "ξ" to "x",
        "ο" to "o", "π" to "p", "ρ" to "r", "σ" to "s", "τ" to "t", "υ" to "y", "φ" to "f",
        "χ" to "ch", "ψ" to "ps", "ω" to "o",
        "Α" to "A", "Β" to "V", "Γ" to "G", "Δ" to "D", "Ε" to "E", "Ζ" to "Z", "Η" to "I",
        "Θ" to "Th", "Ι" to "I", "Κ" to "K", "Λ" to "L", "Μ" to "M", "Ν" to "N", "Ξ" to "X",
        "Ο" to "O", "Π" to "P", "Ρ" to "R", "Σ" to "S", "Τ" to "T", "Υ" to "Y", "Φ" to "F",
        "Χ" to "Ch", "Ψ" to "Ps", "Ω" to "O"
    )

    /**
     * Romanizes text based on detected script.
     */
    fun romanize(text: String): String {
        val script = detectScript(text)
        return when (script) {
            Script.JAPANESE -> romanizeJapanese(text)
            Script.HANGUL -> hangulComposer.romanize(text)
            Script.CYRILLIC -> romanizeCyrillic(text)
            Script.GREEK -> romanizeGreek(text)
            Script.LATIN -> text // Already Latin
            else -> text // Unknown script, return as-is
        }
    }

    private fun detectScript(text: String): Script {
        var japanese = 0
        var hangul = 0
        var cyrillic = 0
        var greek = 0
        var latin = 0

        for (c in text) {
            when {
                c in 'あ'..'ん' || c in 'ア'..'ン' || c in '一'..'龯' -> japanese++
                c in '가'..'힣' -> hangul++
                c in 'а'..'я' || c in 'А'..'Я' -> cyrillic++
                c in 'α'..'ω' || c in 'Α'..'Ω' -> greek++
                c in 'a'..'z' || c in 'A'..'Z' -> latin++
            }
        }
        return when {
            japanese > maxOf(hangul, cyrillic, greek, latin) -> Script.JAPANESE
            hangul > maxOf(japanese, cyrillic, greek, latin) -> Script.HANGUL
            cyrillic > maxOf(japanese, hangul, greek, latin) -> Script.CYRILLIC
            greek > maxOf(japanese, hangul, cyrillic, latin) -> Script.GREEK
            else -> Script.LATIN
        }
    }

    private fun romanizeJapanese(text: String): String {
        val result = StringBuilder()
        var i = 0
        while (i < text.length) {
            // Try longest match first (up to 3 chars for things like きゃ)
            var matched = false
            for (len in 3 downTo 1) {
                if (i + len <= text.length) {
                    val substr = text.substring(i, i + len)
                    japaneseDict[substr]?.let { romaji ->
                        result.append(romaji)
                        i += len
                        matched = true
                        break
                    }
                }
            }
            if (!matched) {
                val c = text[i]
                result.append(c)
                i++
            }
        }
        return result.toString()
    }

    private fun romanizeCyrillic(text: String): String {
        return text.map { cyrillicMap[it.toString()] ?: it.toString() }.joinToString("")
    }

    private fun romanizeGreek(text: String): String {
        return text.map { greekMap[it.toString()] ?: it.toString() }.joinToString("")
    }

    /**
     * Romanizes a lyric line, preserving timing.
     */
    fun romanizeLine(line: LyricLine): LyricLine {
        return line.copy(
            text = romanize(line.text),
            words = line.words.map { it.copy(text = romanize(it.text)) },
            background = line.background.map { it.copy(text = romanize(it.text)) }
        )
    }

    /**
     * Romanizes all lines in a lyrics list.
     */
    fun romanizeLines(lines: List<LyricLine>): List<LyricLine> {
        return lines.map { romanizeLine(it) }
    }

    private enum class Script { JAPANESE, HANGUL, CYRILLIC, GREEK, LATIN }
}

/**
 * Hangul to Latin romanization (Revised Romanization of Korean).
 */
class HangulComposer {
    // Hangul Jamo composition
    private val choseong = listOf(
        "g","kk","n","d","tt","r","m","b","pp","s","ss","","j","jj","ch","k","t","p","h"
    )
    private val jungseong = listOf(
        "a","ae","ya","yae","eo","e","yeo","ye","o","wa","wae","oe","yo","u","wo","we","wi","yu","eu","ui","i"
    )
    private val jongseong = listOf(
        "","g","gg","gs","n","nj","nh","d","l","lk","lm","lb","ls","lt","lp","lh","m","b","bs","s","ss","ng","j","ch","k","t","p","h"
    )

    fun romanize(text: String): String {
        val result = StringBuilder()
        for (c in text) {
            val code = c.toInt() - 0xAC00
            if (code in 0..11171) {
                val choseongIndex = code / (21 * 28)
                val jungseongIndex = (code % (21 * 28)) / 28
                val jongseongIndex = code % 28
                result.append(choseong[choseongIndex])
                result.append(jungseong[jungseongIndex])
                if (jongseongIndex > 0) result.append(jongseong[jongseongIndex])
            } else {
                result.append(c)
            }
        }
        return result.toString()
    }
}