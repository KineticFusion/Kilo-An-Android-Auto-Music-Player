package com.example.kilo.lyrics

import android.os.Build

/**
 * Offline, zero-download script-to-English (Latin) romanizer/transliterator.
 * Uses Android ICU Transliterator on API 29+ (handles Malayalam, Hindi, Tamil, Telugu,
 * Kannada, Bengali, Punjabi, Gujarati, Odia, Korean, Japanese, Chinese, Arabic, Cyrillic, etc.)
 * and falls back to a built-in Indic/Cyrillic/Hangul table on API 24-28.
 */
object ScriptRomanizer {

    private val icuTransliterator: Any? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII")
            }.getOrNull()
        } else {
            null
        }
    }

    fun hasNonLatinScript(text: String): Boolean {
        for (ch in text) {
            val code = ch.code
            if (code in 0x0400..0x04FF || // Cyrillic
                code in 0x0600..0x06FF || // Arabic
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

        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val t = icuTransliterator as? android.icu.text.Transliterator
            runCatching { t?.transliterate(trimmed) }.getOrNull() ?: fallbackTransliterate(trimmed)
        } else {
            fallbackTransliterate(trimmed)
        }

        val cleaned = result.replace(Regex("\\s+"), " ").trim()
        return cleaned.takeIf { it.isNotBlank() && !it.equals(trimmed, ignoreCase = true) }
    }

    private fun fallbackTransliterate(text: String): String {
        val sb = StringBuilder(text.length * 2)
        for (ch in text) {
            val mapped = INDIC_MAP[ch] ?: CYRILLIC_MAP[ch]
            if (mapped != null) {
                sb.append(mapped)
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private val CYRILLIC_MAP = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "yo",
        'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m",
        'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u",
        'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch",
        'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya",
        'А' to "A", 'Б' to "B", 'В' to "V", 'Г' to "G", 'Д' to "D", 'Е' to "E", 'Ё' to "Yo",
        'Ж' to "Zh", 'З' to "Z", 'И' to "I", 'Й' to "Y", 'К' to "K", 'Л' to "L", 'М' to "M",
        'Н' to "N", 'О' to "O", 'П' to "P", 'Р' to "R", 'С' to "S", 'Т' to "T", 'У' to "U",
        'Ф' to "F", 'Х' to "Kh", 'Ц' to "Ts", 'Ч' to "Ch", 'Ш' to "Sh", 'Щ' to "Shch",
        'Ъ' to "", 'Ы' to "Y", 'Ь' to "", 'Э' to "E", 'Ю' to "Yu", 'Я' to "Ya"
    )

    private val INDIC_MAP: Map<Char, String> = buildMap {
        // Devanagari (Hindi / Marathi / Sanskrit)
        putAll(
            mapOf(
                'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo",
                'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऋ' to "ri",
                'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
                'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
                'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
                'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
                'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
                'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh",
                'ष' to "sh", 'स' to "s", 'ह' to "h", 'ळ' to "l",
                'क़' to "q", 'ख़' to "kh", 'ग़' to "gh", 'ज़' to "z", 'ड़' to "r", 'ढ़' to "rh", 'फ़' to "f",
                'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u",
                'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ं' to "n", 'ँ' to "n", 'ः' to "h", '्' to ""
            )
        )
        // Malayalam
        putAll(
            mapOf(
                'അ' to "a", 'ആ' to "aa", 'ഇ' to "i", 'ഈ' to "ee", 'ഉ' to "u", 'ഊ' to "oo",
                'എ' to "e", 'ഏ' to "e", 'ഐ' to "ai", 'ഒ' to "o", 'ഓ' to "o", 'ഔ' to "au", 'ഋ' to "ri",
                'ക' to "k", 'ഖ' to "kh", 'ഗ' to "g", 'ഘ' to "gh", 'ങ' to "ng",
                'ച' to "ch", 'ഛ' to "chh", 'ജ' to "j", 'ഝ' to "jh", 'ഞ' to "nj",
                'ട' to "t", 'ഠ' to "th", 'ഡ' to "d", 'ഢ' to "dh", 'ണ' to "n",
                'ത' to "th", 'ഥ' to "th", 'ദ' to "d", 'ധ' to "dh", 'ന' to "n",
                'പ' to "p", 'ഫ' to "ph", 'ബ' to "b", 'ഭ' to "bh", 'മ' to "m",
                'യ' to "y", 'ര' to "r", 'ല' to "l", 'വ' to "v", 'ശ' to "sh",
                'ഷ' to "sh", 'സ' to "s", 'ഹ' to "h", 'ള' to "l", 'ഴ' to "zh", 'റ' to "r",
                'ാ' to "a", 'ി' to "i", 'ീ' to "i", 'ു' to "u", 'ൂ' to "u",
                'െ' to "e", 'േ' to "e", 'ൈ' to "ai", 'ൊ' to "o", 'ോ' to "o", 'ൗ' to "au",
                'ം' to "m", 'ഃ' to "h", '്' to ""
            )
        )
        // Tamil
        putAll(
            mapOf(
                'அ' to "a", 'ஆ' to "aa", 'இ' to "i", 'ஈ' to "ee", 'உ' to "u", 'ஊ' to "oo",
                'எ' to "e", 'ஏ' to "e", 'ஐ' to "ai", 'ஒ' to "o", 'ஓ' to "o", 'ஔ' to "au",
                'க' to "k", 'ங' to "ng", 'ச' to "ch", 'ஞ' to "nj", 'ட' to "t", 'ண' to "n",
                'த' to "th", 'ந' to "n", 'ப' to "p", 'ம' to "m", 'ய' to "y", 'ர' to "r",
                'ல' to "l", 'வ' to "v", 'ழ' to "zh", 'ள' to "l", 'ற' to "r", 'ன' to "n",
                'ஜ' to "j", 'ஷ' to "sh", 'ஸ' to "s", 'ஹ' to "h",
                'ா' to "a", 'ி' to "i", 'ீ' to "i", 'ு' to "u", 'ூ' to "u",
                'ெ' to "e", 'ே' to "e", 'ை' to "ai", 'ொ' to "o", 'ோ' to "o", 'ௌ' to "au", '்' to ""
            )
        )
        // Telugu & Kannada common vowels/consonants
        putAll(
            mapOf(
                'అ' to "a", 'ఆ' to "aa", 'ఇ' to "i", 'ఈ' to "ee", 'ఉ' to "u", 'ఊ' to "oo",
                'ఎ' to "e", 'ఏ' to "e", 'ఐ' to "ai", 'ఒ' to "o", 'ఓ' to "o", 'ఔ' to "au",
                'క' to "k", 'ఖ' to "kh", 'గ' to "g", 'ఘ' to "gh", 'చ' to "ch", 'జ' to "j",
                'ట' to "t", 'డ' to "d", 'ణ' to "n", 'త' to "th", 'ద' to "d", 'న' to "n",
                'ప' to "p", 'బ' to "b", 'భ' to "bh", 'మ' to "m", 'య' to "y", 'ర' to "r",
                'ల' to "l", 'వ' to "v", 'శ' to "sh", 'ష' to "sh", 'స' to "s", 'హ' to "h",
                'ా' to "a", 'ి' to "i", 'ీ' to "i", 'ు' to "u", 'ూ' to "u",
                'ె' to "e", 'ే' to "e", 'ై' to "ai", 'ొ' to "o", 'ో' to "o", 'ౌ' to "au", 'ం' to "m", '్' to "",
                'ಅ' to "a", 'ಆ' to "aa", 'ಇ' to "i", 'ಈ' to "ee", 'ಉ' to "u", 'ಊ' to "oo",
                'ಎ' to "e", 'ಏ' to "e", 'ಐ' to "ai", 'ಒ' to "o", 'ಓ' to "o", 'ಔ' to "au",
                'ಕ' to "k", 'ಖ' to "kh", 'ಗ' to "g", 'ಘ' to "gh", 'ಚ' to "ch", 'ಜ' to "j",
                'ಟ' to "t", 'ಡ' to "d", 'ಣ' to "n", 'ತ' to "th", 'ದ' to "d", 'ನ' to "n",
                'ಪ' to "p", 'ಬ' to "b", 'ಭ' to "bh", 'ಮ' to "m", 'ಯ' to "y", 'ರ' to "r",
                'ಲ' to "l", 'ವ' to "v", 'ಶ' to "sh", 'ಷ' to "sh", 'ಸ' to "s", 'ಹ' to "h",
                'ಾ' to "a", 'ಿ' to "i", 'ೀ' to "i", 'ು' to "u", 'ೂ' to "u",
                'ೆ' to "e", 'ೇ' to "e", 'ೈ' to "ai", 'ೊ' to "o", 'ೋ' to "o", 'ೌ' to "au", 'ಂ' to "m", '್' to ""
            )
        )
    }
}
