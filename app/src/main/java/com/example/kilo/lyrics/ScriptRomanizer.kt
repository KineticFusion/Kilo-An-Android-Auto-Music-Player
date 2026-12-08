package com.example.kilo.lyrics

import android.os.Build
import java.text.Normalizer

/**
 * Accurate offline script-to-English (Latin) romanizer/transliterator for lyrics.
 *
 * Handles:
 * - Korean (Hangul -> Revised Romanization with Jamo decomposition & liaison)
 * - Japanese (Hiragana/Katakana -> Modified Hepburn with digraphs, sokuon, & long vowels)
 * - Indic abugidas (Hindi/Devanagari, Malayalam, Tamil, Telugu, Kannada, Bengali, Gujarati, Punjabi)
 *   with proper virama/matra/inherent-'a' syllable parsing and natural English phonetics
 * - Cyrillic & Greek phonetic tables
 * - Arabic, Chinese, Thai via ICU Any-Latin + phonetic diacritic preservation (API 29+)
 */
object ScriptRomanizer {

    private val icuAnyLatin: Any? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                android.icu.text.Transliterator.getInstance("Any-Latin")
            }.getOrNull()
        } else {
            null
        }
    }

    fun hasNonLatinScript(text: String): Boolean {
        for (ch in text) {
            val code = ch.code
            if (code in 0x0370..0x03FF || // Greek
                code in 0x0400..0x04FF || // Cyrillic
                code in 0x0600..0x06FF || // Arabic / Persian / Urdu
                code in 0x0900..0x0D7F || // Indic (Devanagari, Bengali, Gurmukhi, Gujarati, Odia, Tamil, Telugu, Kannada, Malayalam)
                code in 0x0E00..0x0E7F || // Thai
                code in 0x1100..0x11FF || // Hangul Jamo
                code in 0x3040..0x30FF || // Hiragana & Katakana
                code in 0x4E00..0x9FFF || // CJK Unified Ideographs
                code in 0xAC00..0xD7AF    // Hangul Syllables
            ) {
                return true
            }
        }
        return false
    }

    fun romanize(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || !hasNonLatinScript(trimmed)) return null

        val hasKana = trimmed.any { it.code in 0x3040..0x30FF }
        val sb = StringBuilder(trimmed.length * 2)
        var i = 0
        while (i < trimmed.length) {
            val ch = trimmed[i]
            val code = ch.code
            when {
                // 1. Korean Hangul syllables
                code in 0xAC00..0xD7AF -> {
                    val end = collectSpan(trimmed, i) { it.code in 0xAC00..0xD7AF }
                    sb.append(romanizeHangulRun(trimmed.substring(i, end)))
                    i = end
                }
                // 2. Japanese Hiragana & Katakana (Modified Hepburn)
                code in 0x3040..0x30FF -> {
                    val end = collectSpan(trimmed, i) { it.code in 0x3040..0x30FF }
                    sb.append(romanizeKanaRun(trimmed.substring(i, end)))
                    i = end
                }
                // 3. Indic scripts (Devanagari, Bengali, Gurmukhi, Gujarati, Tamil, Telugu, Kannada, Malayalam)
                code in 0x0900..0x0D7F -> {
                    val end = collectSpan(trimmed, i) { it.code in 0x0900..0x0D7F }
                    sb.append(romanizeIndicWord(trimmed.substring(i, end)))
                    i = end
                }
                // 4. Cyrillic
                code in 0x0400..0x04FF -> {
                    val prev = if (i > 0) trimmed[i - 1] else ' '
                    sb.append(romanizeCyrillicChar(ch, prev))
                    i++
                }
                // 5. Greek
                code in 0x0370..0x03FF -> {
                    sb.append(GREEK_MAP[ch] ?: ch.toString())
                    i++
                }
                // 6. Kanji inside Japanese text: don't mis-transliterate as Chinese Pinyin
                code in 0x4E00..0x9FFF && hasKana -> {
                    sb.append(ch)
                    i++
                }
                // 7. Arabic / Chinese / Thai / other non-Latin spans via ICU + phonetic normalization
                code in 0x0600..0x06FF || code in 0x0E00..0x0E7F || code in 0x4E00..0x9FFF -> {
                    val end = collectSpan(trimmed, i) { c ->
                        c.code in 0x0600..0x06FF || c.code in 0x0E00..0x0E7F || c.code in 0x4E00..0x9FFF
                    }
                    sb.append(transliterateWithIcuPhonetic(trimmed.substring(i, end)))
                    i = end
                }
                else -> {
                    sb.append(ch)
                    i++
                }
            }
        }

        val cleaned = sb.toString()
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.takeIf { it.isNotBlank() && !it.equals(trimmed, ignoreCase = true) }
    }

    private inline fun collectSpan(text: String, start: Int, predicate: (Char) -> Boolean): Int {
        var idx = start
        while (idx < text.length && predicate(text[idx])) idx++
        return idx
    }

    // -------------------------------------------------------------------------
    // 1. Korean Revised Romanization (with Jamo decomposition & liaison)
    // -------------------------------------------------------------------------

    private val HANGUL_INITIAL = arrayOf(
        "g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss",
        "", "j", "jj", "ch", "k", "t", "p", "h"
    )
    private val HANGUL_MEDIAL = arrayOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae",
        "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i"
    )
    private val HANGUL_FINAL = arrayOf(
        "", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "p", "l", "l",
        "p", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "h"
    )
    // Liaison consonant when final Jamo precedes an initial 'ㅇ' (index 11)
    private val HANGUL_LIAISON = arrayOf(
        "", "g", "kk", "gs", "n", "nj", "nh", "d", "r", "rg", "rm", "rb", "rs", "rt",
        "rp", "rh", "m", "b", "bs", "s", "ss", "", "j", "ch", "k", "t", "p", "h"
    )

    private fun romanizeHangulRun(run: String): String {
        val count = run.length
        val initials = IntArray(count)
        val medials = IntArray(count)
        val finals = IntArray(count)
        for (i in 0 until count) {
            val s = run[i].code - 0xAC00
            initials[i] = s / (21 * 28)
            medials[i] = (s % (21 * 28)) / 28
            finals[i] = s % 28
        }

        val out = StringBuilder(count * 3)
        for (i in 0 until count) {
            var initIdx = initials[i]
            val medIdx = medials[i]
            var finIdx = finals[i]

            // Liaison from previous syllable's final Jamo into current silent 'ㅇ' (11)
            var carried = ""
            if (i > 0 && initIdx == 11 && finals[i - 1] != 0 && finals[i - 1] != 21) {
                // Previous final was already cleared if liaison applies; handle on previous step
            }

            // Emit initial (or liaison carried from previous final)
            if (i > 0 && initIdx == 11 && finals[i - 1] != 0 && finals[i - 1] != 21 && finals[i - 1] != 27) {
                carried = HANGUL_LIAISON[finals[i - 1]]
                // Special palatalization: ㄷ/ㅌ + 이 -> j/ch
                if (medIdx == 20 && finals[i - 1] == 7) carried = "j"
                if (medIdx == 20 && finals[i - 1] == 25) carried = "ch"
            }

            out.append(if (carried.isNotEmpty()) carried else HANGUL_INITIAL[initIdx])
            out.append(HANGUL_MEDIAL[medIdx])

            // Check if final will be carried to next syllable's silent 'ㅇ'
            val nextHasSilentInitial = (i + 1 < count) && initials[i + 1] == 11
            val willCarry = nextHasSilentInitial && finIdx != 0 && finIdx != 21 && finIdx != 27
            if (!willCarry && finIdx != 0) {
                // Assimilation before nasal ㄴ/ㅁ
                val nextInit = if (i + 1 < count) initials[i + 1] else -1
                val finStr = when {
                    finIdx in listOf(1, 2, 3, 24) && (nextInit == 2 || nextInit == 6) -> "ng"
                    finIdx in listOf(17, 18, 26) && (nextInit == 2 || nextInit == 6) -> "m"
                    finIdx in listOf(7, 19, 20, 22, 23, 25) && (nextInit == 2 || nextInit == 6) -> "n"
                    finIdx == 4 && nextInit == 5 -> "l"
                    finIdx == 27 && nextInit == 11 -> "" // silent ㅎ before vowel
                    else -> HANGUL_FINAL[finIdx]
                }
                out.append(finStr)
            }
        }
        return out.toString()
    }

    // -------------------------------------------------------------------------
    // 2. Japanese Modified Hepburn (Hiragana & Katakana)
    // -------------------------------------------------------------------------

    private fun romanizeKanaRun(run: String): String {
        // Normalize Katakana (0x30A1..0x30F6) to Hiragana (0x3041..0x3096) for unified lookup
        val norm = StringBuilder(run.length)
        for (ch in run) {
            val c = ch.code
            if (c in 0x30A1..0x30F6) {
                norm.append((c - 0x60).toChar())
            } else {
                norm.append(ch)
            }
        }
        val s = norm.toString()
        val out = StringBuilder(s.length * 2)
        var i = 0
        var lastVowel = '\u0000'
        while (i < s.length) {
            val ch = s[i]
            // Sokuon (small tsu っ) -> double next consonant
            if (ch == 'っ') {
                val nextRom = peekKanaRomaji(s, i + 1)
                if (nextRom != null && nextRom.isNotEmpty()) {
                    val first = nextRom[0]
                    if (first in "bcdfghjklmnpqrstvwxyz") {
                        out.append(if (nextRom.startsWith("ch")) 't' else first)
                    }
                }
                i++
                continue
            }
            // Chouonpu (ー) -> lengthen previous vowel
            if (ch == 'ー') {
                if (lastVowel != '\u0000') out.append(lastVowel)
                i++
                continue
            }
            // Syllabic n (ん)
            if (ch == 'ん') {
                val nextRom = peekKanaRomaji(s, i + 1)
                when {
                    nextRom != null && nextRom[0] in "bmp" -> out.append('m')
                    nextRom != null && nextRom[0] in "aiueoy" -> out.append("n'")
                    else -> out.append('n')
                }
                lastVowel = '\u0000'
                i++
                continue
            }

            // Try 2-char digraph first
            val pair = if (i + 1 < s.length) s.substring(i, i + 2) else null
            val pairRom = if (pair != null) KANA_DIGRAPHS[pair] else null
            if (pairRom != null) {
                out.append(pairRom)
                lastVowel = pairRom.lastOrNull { it in "aiueo" } ?: '\u0000'
                i += 2
                continue
            }

            val singleRom = KANA_BASE[ch]
            if (singleRom != null) {
                out.append(singleRom)
                lastVowel = singleRom.lastOrNull { it in "aiueo" } ?: '\u0000'
            } else {
                out.append(ch)
                lastVowel = '\u0000'
            }
            i++
        }
        return out.toString()
    }

    private fun peekKanaRomaji(s: String, index: Int): String? {
        if (index >= s.length) return null
        if (index + 1 < s.length) {
            KANA_DIGRAPHS[s.substring(index, index + 2)]?.let { return it }
        }
        return KANA_BASE[s[index]]
    }

    // -------------------------------------------------------------------------
    // 3. Indic Abugida Syllable Engine
    // -------------------------------------------------------------------------

    private fun romanizeIndicWord(word: String): String {
        val sb = StringBuilder(word.length * 2)
        // North Indian scripts drop inherent 'a' on a bare final consonant (schwa deletion)
        val firstCode = word[0].code
        val dropFinalSchwa = firstCode in 0x0900..0x097F || // Devanagari (Hindi/Marathi)
            firstCode in 0x0980..0x09FF || // Bengali
            firstCode in 0x0A00..0x0A7F || // Gurmukhi (Punjabi)
            firstCode in 0x0A80..0x0AFF    // Gujarati

        var i = 0
        while (i < word.length) {
            val ch = word[i]
            // Check 3-char conjuncts (e.g. क्ष / ക്ഷ)
            if (i + 2 < word.length) {
                val tri = word.substring(i, i + 3)
                val triBase = INDIC_CONJUNCTS[tri]
                if (triBase != null) {
                    i += 3
                    i = appendIndicSyllableTail(word, i, triBase, sb, dropFinalSchwa)
                    continue
                }
            }

            val baseConsonant = INDIC_CONSONANTS[ch]
            if (baseConsonant != null) {
                i++
                // Handle nukta (़ 0x093C) modifying Hindi consonants (क़->q, ख़->kh, ग़->gh, ज़->z, ड़->r, फ़->f)
                val resolvedBase = if (i < word.length && word[i] == '\u093C') {
                    i++
                    DEVANAGARI_NUKTA[ch] ?: baseConsonant
                } else {
                    baseConsonant
                }
                i = appendIndicSyllableTail(word, i, resolvedBase, sb, dropFinalSchwa)
                continue
            }

            // Independent vowel, chillu, or modifier
            val direct = INDIC_VOWELS_AND_SIGNS[ch]
            if (direct != null) {
                sb.append(direct)
            } else {
                sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    private fun appendIndicSyllableTail(
        word: String,
        nextIdx: Int,
        consonantSound: String,
        sb: StringBuilder,
        dropFinalSchwa: Boolean
    ): Int {
        var i = nextIdx
        sb.append(consonantSound)
        if (i < word.length) {
            val next = word[i]
            if (isIndicVirama(next)) {
                // Virama suppresses inherent 'a'
                return i + 1
            }
            val matra = INDIC_MATRAS[next]
            if (matra != null) {
                sb.append(matra)
                return i + 1
            }
        }
        // Inherent 'a': keep unless word-final in North Indian schwa-deleting scripts
        val isWordEnd = i >= word.length || word[i] in setOf('।', '॥', '्')
        if (!(dropFinalSchwa && isWordEnd && sb.length > consonantSound.length)) {
            sb.append('a')
        }
        return i
    }

    private fun isIndicVirama(ch: Char): Boolean = when (ch.code) {
        0x094D, // Devanagari
        0x09CD, // Bengali
        0x0A4D, // Gurmukhi
        0x0ACD, // Gujarati
        0x0B4D, // Odia
        0x0BCD, // Tamil
        0x0C4D, // Telugu
        0x0CCD, // Kannada
        0x0D4D  // Malayalam
        -> true
        else -> false
    }

    // -------------------------------------------------------------------------
    // 4. ICU + Phonetic Diacritic Normalizer (Arabic, Chinese, Thai)
    // -------------------------------------------------------------------------

    private fun transliterateWithIcuPhonetic(segment: String): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return segment
        val t = icuAnyLatin as? android.icu.text.Transliterator ?: return segment
        val latin = runCatching { t.transliterate(segment) }.getOrNull() ?: return segment
        return normalizePhoneticDiacritics(latin)
    }

    private fun normalizePhoneticDiacritics(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                'š', 'ṣ', 'ś' -> sb.append("sh")
                'Š', 'Ṣ', 'Ś' -> sb.append("Sh")
                'č', 'ć' -> sb.append("ch")
                'Č', 'Ć' -> sb.append("Ch")
                'ž', 'ẓ' -> sb.append("zh")
                'Ž', 'Ẓ' -> sb.append("Zh")
                'ḵ', 'ḫ' -> sb.append("kh")
                'Ḵ', 'Ḫ' -> sb.append("Kh")
                'ġ' -> sb.append("gh")
                'Ġ' -> sb.append("Gh")
                'ḏ' -> sb.append("dh")
                'Ḏ' -> sb.append("Dh")
                'ṯ' -> sb.append("th")
                'Ṯ' -> sb.append("Th")
                'ǧ' -> sb.append("j")
                'Ǧ' -> sb.append("J")
                'ñ' -> sb.append("ny")
                'Ñ' -> sb.append("Ny")
                'ā' -> sb.append("aa")
                'ī' -> sb.append("ee")
                'ū' -> sb.append("oo")
                'ʻ', 'ʼ', 'ʾ', 'ʿ', '\'' -> {} // strip glottal/ain apostrophe noise
                else -> sb.append(ch)
            }
        }
        val nfd = Normalizer.normalize(sb.toString(), Normalizer.Form.NFD)
        return nfd.replace(Regex("\\p{M}+"), "")
    }

    // -------------------------------------------------------------------------
    // 5. Cyrillic & Greek
    // -------------------------------------------------------------------------

    private fun romanizeCyrillicChar(ch: Char, prev: Char): String {
        if (ch == 'е' || ch == 'Е') {
            val isStartOrVowel = prev.isWhitespace() || prev in "аеёиоуыэюяАЕЁИОУЫЭЮЯъьЪЬ"
            return if (isStartOrVowel) {
                if (ch == 'Е') "Ye" else "ye"
            } else {
                if (ch == 'Е') "E" else "e"
            }
        }
        return CYRILLIC_MAP[ch] ?: ch.toString()
    }

    private val CYRILLIC_MAP = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'ё' to "yo",
        'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m",
        'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u",
        'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch",
        'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya",
        'А' to "A", 'Б' to "B", 'В' to "V", 'Г' to "G", 'Д' to "D", 'Ё' to "Yo",
        'Ж' to "Zh", 'З' to "Z", 'И' to "I", 'Й' to "Y", 'К' to "K", 'Л' to "L", 'М' to "M",
        'Н' to "N", 'О' to "O", 'П' to "P", 'Р' to "R", 'С' to "S", 'Т' to "T", 'У' to "U",
        'Ф' to "F", 'Х' to "Kh", 'Ц' to "Ts", 'Ч' to "Ch", 'Ш' to "Sh", 'Щ' to "Shch",
        'Ъ' to "", 'Ы' to "Y", 'Ь' to "", 'Э' to "E", 'Ю' to "Yu", 'Я' to "Ya"
    )

    private val GREEK_MAP = mapOf(
        'α' to "a", 'ά' to "a", 'β' to "v", 'γ' to "g", 'δ' to "d", 'ε' to "e", 'έ' to "e",
        'ζ' to "z", 'η' to "i", 'ή' to "i", 'θ' to "th", 'ι' to "i", 'ί' to "i", 'κ' to "k",
        'λ' to "l", 'μ' to "m", 'ν' to "n", 'ξ' to "x", 'ο' to "o", 'ό' to "o", 'π' to "p",
        'ρ' to "r", 'σ' to "s", 'ς' to "s", 'τ' to "t", 'υ' to "y", 'ύ' to "y", 'φ' to "f",
        'χ' to "ch", 'ψ' to "ps", 'ω' to "o", 'ώ' to "o",
        'Α' to "A", 'Β' to "V", 'Γ' to "G", 'Δ' to "D", 'Ε' to "E", 'Ζ' to "Z", 'Η' to "I",
        'Θ' to "Th", 'Ι' to "I", 'Κ' to "K", 'Λ' to "L", 'Μ' to "M", 'Ν' to "N", 'Ξ' to "X",
        'Ο' to "O", 'Π' to "P", 'Ρ' to "R", 'Σ' to "S", 'Τ' to "T", 'Υ' to "Y", 'Φ' to "F",
        'Χ' to "Ch", 'Ψ' to "Ps", 'Ω' to "O"
    )

    private val KANA_DIGRAPHS = mapOf(
        "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo",
        "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
        "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho",
        "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo",
        "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho",
        "ぢゃ" to "ja", "ぢゅ" to "ju", "ぢょ" to "jo",
        "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo",
        "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo",
        "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo",
        "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo",
        "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo",
        "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo",
        "ふぁ" to "fa", "ふぃ" to "fi", "ふぇ" to "fe", "ふぉ" to "fo",
        "てぃ" to "ti", "でぃ" to "di", "とぅ" to "tu", "どぅ" to "du",
        "うぃ" to "wi", "うぇ" to "we", "うぉ" to "wo",
        "ゔぁ" to "va", "ゔぃ" to "vi", "ゔぇ" to "ve", "ゔぉ" to "vo",
        "しぇ" to "she", "じぇ" to "je", "ちぇ" to "che", "つぁ" to "tsa"
    )

    private val KANA_BASE = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ゃ' to "ya", 'ゅ' to "yu", 'ょ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "wa", 'を' to "o", 'ゔ' to "vu"
    )

    private val INDIC_CONJUNCTS = mapOf(
        "क्ष" to "ksh", "त्र" to "tr", "ज्ञ" to "gy", "श्र" to "shr",
        "ക്ഷ" to "ksh", "ന്റ" to "ndr", "റ്റ" to "tt", "ച്ച" to "cch", "ഞ്ഞ" to "nj", "ങ്ങ" to "ng"
    )

    private val DEVANAGARI_NUKTA = mapOf(
        'क' to "q", 'ख' to "kh", 'ग' to "gh", 'ज' to "z", 'ड' to "r", 'ढ' to "rh", 'फ' to "f", 'य' to "y"
    )

    private val INDIC_CONSONANTS: Map<Char, String> = mapOf(
        // Devanagari
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh",
        'ष' to "sh", 'स' to "s", 'ह' to "h", 'ळ' to "l",
        'क़' to "q", 'ख़' to "kh", 'ग़' to "gh", 'ज़' to "z", 'ड़' to "r", 'ढ़' to "rh", 'फ़' to "f",
        // Malayalam
        'ക' to "k", 'ഖ' to "kh", 'ഗ' to "g", 'ഘ' to "gh", 'ങ' to "ng",
        'ച' to "ch", 'ഛ' to "chh", 'ജ' to "j", 'ഝ' to "jh", 'ഞ' to "nj",
        'ട' to "t", 'ഠ' to "th", 'ഡ' to "d", 'ഢ' to "dh", 'ണ' to "n",
        'ത' to "th", 'ഥ' to "th", 'ദ' to "d", 'ധ' to "dh", 'ന' to "n",
        'പ' to "p", 'ഫ' to "ph", 'ബ' to "b", 'ഭ' to "bh", 'മ' to "m",
        'യ' to "y", 'ര' to "r", 'ല' to "l", 'വ' to "v", 'ശ' to "sh",
        'ഷ' to "sh", 'സ' to "s", 'ഹ' to "h", 'ള' to "l", 'ഴ' to "zh", 'റ' to "r",
        // Tamil
        'க' to "k", 'ங' to "ng", 'ச' to "ch", 'ஞ' to "nj", 'ட' to "t", 'ண' to "n",
        'த' to "th", 'ந' to "n", 'ப' to "p", 'ம' to "m", 'ய' to "y", 'ர' to "r",
        'ல' to "l", 'வ' to "v", 'ழ' to "zh", 'ள' to "l", 'ற' to "r", 'ன' to "n",
        'ஜ' to "j", 'ஷ' to "sh", 'ஸ' to "s", 'ஹ' to "h",
        // Telugu
        'క' to "k", 'ఖ' to "kh", 'గ' to "g", 'ఘ' to "gh", 'చ' to "ch", 'జ' to "j",
        'ట' to "t", 'డ' to "d", 'ణ' to "n", 'త' to "th", 'ద' to "d", 'న' to "n",
        'ప' to "p", 'బ' to "b", 'భ' to "bh", 'మ' to "m", 'య' to "y", 'ర' to "r",
        'ల' to "l", 'వ' to "v", 'శ' to "sh", 'ష' to "sh", 'స' to "s", 'హ' to "h",
        // Kannada
        'ಕ' to "k", 'ಖ' to "kh", 'ಗ' to "g", 'ಘ' to "gh", 'ಚ' to "ch", 'ಜ' to "j",
        'ಟ' to "t", 'ಡ' to "d", 'ಣ' to "n", 'ತ' to "th", 'ದ' to "d", 'ನ' to "n",
        'ಪ' to "p", 'ಬ' to "b", 'ಭ' to "bh", 'ಮ' to "m", 'ಯ' to "y", 'ರ' to "r",
        'ಲ' to "l", 'ವ' to "v", 'ಶ' to "sh", 'ಷ' to "sh", 'ಸ' to "s", 'ಹ' to "h",
        // Bengali
        'ক' to "k", 'খ' to "kh", 'গ' to "g", 'ঘ' to "gh", 'ঙ' to "ng",
        'চ' to "ch", 'ছ' to "chh", 'জ' to "j", 'ঝ' to "jh", 'ট' to "t", 'ঠ' to "th",
        'ড' to "d", 'ঢ' to "dh", 'ণ' to "n", 'ত' to "t", 'থ' to "th", 'দ' to "d",
        'ধ' to "dh", 'ন' to "n", 'প' to "p", 'ফ' to "ph", 'ব' to "b", 'ভ' to "bh",
        'ম' to "m", 'য' to "y", 'র' to "r", 'ল' to "l", 'শ' to "sh", 'ষ' to "sh",
        'স' to "s", 'হ' to "h", 'ড়' to "r", 'ঢ়' to "rh", 'য়' to "y",
        // Gujarati
        'ક' to "k", 'ખ' to "kh", 'ગ' to "g", 'ઘ' to "gh", 'ચ' to "ch", 'છ' to "chh",
        'જ' to "j", 'ઝ' to "jh", 'ટ' to "t", 'ઠ' to "th", 'ડ' to "d", 'ઢ' to "dh",
        'ણ' to "n", 'ત' to "t", 'થ' to "th", 'દ' to "d", 'ધ' to "dh", 'ન' to "n",
        'પ' to "p", 'ફ' to "ph", 'બ' to "b", 'ભ' to "bh", 'મ' to "m", 'ય' to "y",
        'ર' to "r", 'લ' to "l", 'વ' to "v", 'શ' to "sh", 'ષ' to "sh", 'સ' to "s", 'હ' to "h",
        // Gurmukhi (Punjabi)
        'ਕ' to "k", 'ਖ' to "kh", 'ਗ' to "g", 'ਘ' to "gh", 'ਚ' to "ch", 'ਛ' to "chh",
        'ਜ' to "j", 'ਝ' to "jh", 'ਟ' to "t", 'ਠ' to "th", 'ਡ' to "d", 'ਢ' to "dh",
        'ਣ' to "n", 'ਤ' to "t", 'ਥ' to "th", 'ਦ' to "d", 'ਧ' to "dh", 'ਨ' to "n",
        'ਪ' to "p", 'ਫ' to "ph", 'ਬ' to "b", 'ਭ' to "bh", 'ਮ' to "m", 'ਯ' to "y",
        'ਰ' to "r", 'ਲ' to "l", 'ਵ' to "v", 'ਸ' to "s", 'ਹ' to "h"
    )

    private val INDIC_MATRAS: Map<Char, String> = mapOf(
        // Devanagari
        'ा' to "aa", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo", 'ृ' to "ri",
        'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au",
        // Malayalam
        'ാ' to "aa", 'ി' to "i", 'ീ' to "ee", 'ു' to "u", 'ൂ' to "oo", 'ൃ' to "ri",
        'െ' to "e", 'േ' to "e", 'ൈ' to "ai", 'ൊ' to "o", 'ോ' to "o", 'ൗ' to "au", 'ൌ' to "au",
        // Tamil
        'ா' to "aa", 'ி' to "i", 'ீ' to "ee", 'ு' to "u", 'ூ' to "oo",
        'ெ' to "e", 'ே' to "e", 'ை' to "ai", 'ொ' to "o", 'ோ' to "o", 'ௌ' to "au",
        // Telugu
        'ా' to "aa", 'ి' to "i", 'ీ' to "ee", 'ు' to "u", 'ూ' to "oo",
        'ె' to "e", 'ే' to "e", 'ై' to "ai", 'ొ' to "o", 'ో' to "o", 'ౌ' to "au",
        // Kannada
        'ಾ' to "aa", 'ಿ' to "i", 'ೀ' to "ee", 'ು' to "u", 'ೂ' to "oo",
        'ೆ' to "e", 'ೇ' to "e", 'ೈ' to "ai", 'ೊ' to "o", 'ೋ' to "o", 'ೌ' to "au",
        // Bengali
        'া' to "aa", 'ি' to "i", 'ী' to "ee", 'ু' to "u", 'ূ' to "oo",
        'ে' to "e", 'ৈ' to "oi", 'ো' to "o", 'ৌ' to "ou",
        // Gujarati
        'ા' to "aa", 'િ' to "i", 'ી' to "ee", 'ુ' to "u", 'ૂ' to "oo",
        'ે' to "e", 'ૈ' to "ai", 'ો' to "o", 'ૌ' to "au",
        // Gurmukhi
        'ਾ' to "aa", 'ਿ' to "i", 'ੀ' to "ee", 'ੁ' to "u", 'ੂ' to "oo",
        'ੇ' to "e", 'ੈ' to "ai", 'ੋ' to "o", 'ੌ' to "au"
    )

    private val INDIC_VOWELS_AND_SIGNS: Map<Char, String> = mapOf(
        // Devanagari
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo",
        'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऋ' to "ri",
        'ं' to "n", 'ँ' to "n", 'ः' to "h", '।'.toChar() to ".", '॥'.toChar() to ".",
        // Malayalam + chillu
        'അ' to "a", 'ആ' to "aa", 'ഇ' to "i", 'ഈ' to "ee", 'ഉ' to "u", 'ഊ' to "oo",
        'എ' to "e", 'ഏ' to "e", 'ഐ' to "ai", 'ഒ' to "o", 'ഓ' to "o", 'ഔ' to "au", 'ഋ' to "ri",
        'ം' to "m", 'ഃ' to "h", 'ൺ' to "n", 'ൻ' to "n", 'ർ' to "r", 'ൽ' to "l", 'ൾ' to "l", 'ൿ' to "k",
        // Tamil
        'அ' to "a", 'ஆ' to "aa", 'இ' to "i", 'ஈ' to "ee", 'உ' to "u", 'ஊ' to "oo",
        'எ' to "e", 'ஏ' to "e", 'ஐ' to "ai", 'ஒ' to "o", 'ஓ' to "o", 'ஔ' to "au", 'ஃ' to "h",
        // Telugu
        'అ' to "a", 'ఆ' to "aa", 'ఇ' to "i", 'ఈ' to "ee", 'ఉ' to "u", 'ఊ' to "oo",
        'ఎ' to "e", 'ఏ' to "e", 'ఐ' to "ai", 'ఒ' to "o", 'ఓ' to "o", 'ఔ' to "au", 'ం' to "m",
        // Kannada
        'ಅ' to "a", 'ಆ' to "aa", 'ಇ' to "i", 'ಈ' to "ee", 'ಉ' to "u", 'ಊ' to "oo",
        'ಎ' to "e", 'ಏ' to "e", 'ಐ' to "ai", 'ಒ' to "o", 'ಓ' to "o", 'ಔ' to "au", 'ಂ' to "m",
        // Bengali
        'অ' to "o", 'আ' to "aa", 'ই' to "i", 'ঈ' to "ee", 'উ' to "u", 'ঊ' to "oo",
        'এ' to "e", 'ঐ' to "oi", 'ও' to "o", 'ঔ' to "ou", 'ং' to "ng", 'ঁ' to "n",
        // Gujarati
        'અ' to "a", 'આ' to "aa", 'ઇ' to "i", 'ઈ' to "ee", 'ઉ' to "u", 'ઊ' to "oo",
        'એ' to "e", 'ઐ' to "ai", 'ઓ' to "o", 'ઔ' to "au", 'ં' to "n",
        // Gurmukhi
        'ਅ' to "a", 'ਆ' to "aa", 'ਇ' to "i", 'ਈ' to "ee", 'ਉ' to "u", 'ਊ' to "oo",
        'ਏ' to "e", 'ਐ' to "ai", 'ਓ' to "o", 'ਔ' to "au", 'ਂ' to "n", 'ੰ' to "n"
    )
}
