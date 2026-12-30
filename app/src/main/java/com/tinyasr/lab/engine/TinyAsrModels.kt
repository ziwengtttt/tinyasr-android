package com.tinyasr.lab.engine

data class WordToken(
    val text: String,
    val start: Float,
    val end: Float,
    val join: Boolean = false
)

sealed interface AsrEvent {
    data class Commit(val words: List<WordToken>) : AsrEvent
    data class Replace(val words: List<WordToken>) : AsrEvent
    data class Partial(val open: List<WordToken>, val tail: List<WordToken>) : AsrEvent
    data class Eou(val at: Float, val probability: Float) : AsrEvent
}

data class ContextBiasing(
    val title: String = "",
    val description: String = "",
    val caption: String = "",
    val score: Float = 1.5f
) {
    val isActive: Boolean
        get() = title.isNotBlank() || description.isNotBlank() || caption.isNotBlank()
}

data class EngineSettings(
    val beamWidth: Int = 4,
    val lowCpuMode: Boolean = false,
    val enableParagraphing: Boolean = true,
    val threadCount: Int = 0, // 0 = auto (big cores)
    val contextBiasing: ContextBiasing = ContextBiasing()
)

data class LidPrediction(
    val code: String,
    val displayName: String,
    val probability: Float
)

data class LidResult(
    val predictions: List<LidPrediction>,
    val totalAudioSec: Float,
    val speechAudioSec: Float,
    val inferenceMs: Long,
    val exactMode: Boolean,
    val restrictedToInstalled: Boolean
)

data class FileBenchmarkResult(
    val fileName: String,
    val languageCode: String,
    val detectedByLid: Boolean,
    val lidConfidence: Float?,
    val words: List<WordToken>,
    val formattedText: String,
    val audioDurationSec: Float,
    val decodeTimeSec: Float,
    val beamWidth: Int,
    val paragraphingEnabled: Boolean
) {
    val realtimeFactor: Float
        get() = if (decodeTimeSec > 0.001f) audioDurationSec / decodeTimeSec else 0f
}

data class ModelPack(
    val id: String,
    val fileName: String, // uncompressed filename e.g. "en-ru-uk.tzf"
    val displayName: String,
    val languages: List<String>,
    val downloadSizeMiB: Float,
    val hasEouHead: Boolean = false,
    val bundled: Boolean = false
) {
    val gzFileName: String get() = "$fileName.gz"
    val hfUrl: String
        get() = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/$gzFileName"
}

object ModelCatalog {
    const val VAD_FILE = "silero_vad.onnx"
    const val LID_FILE = "tinylid.bin"
    const val PARA_FILE = "tinypar.tpar"
    const val DEFAULT_PACK_ID = "zh"

    val packs: List<ModelPack> = listOf(
        ModelPack(
            id = "en-ru-uk",
            fileName = "en-ru-uk.tzf",
            displayName = "English, Russian, Ukrainian",
            languages = listOf("en", "ru", "uk"),
            downloadSizeMiB = 31.9f,
            hasEouHead = true
        ),
        ModelPack(
            id = "en-es-it-pt",
            fileName = "en-es-it-pt.tzf",
            displayName = "Spanish, Italian, Portuguese",
            languages = listOf("es", "it", "pt"),
            downloadSizeMiB = 30.7f,
            hasEouHead = true
        ),
        ModelPack(
            id = "fr-de",
            fileName = "fr-de.tzf",
            displayName = "French, German",
            languages = listOf("fr", "de"),
            downloadSizeMiB = 30.8f
        ),
        ModelPack(
            id = "zh",
            fileName = "zh.tzf",
            displayName = "中文（简体与繁体）",
            languages = listOf("zh-Hans", "zh-Hant"),
            downloadSizeMiB = 35.5f,
            bundled = true
        ),
        ModelPack(
            id = "ja",
            fileName = "ja.tzf",
            displayName = "Japanese (Kanji, Hiragana, Katakana)",
            languages = listOf("ja", "ja-Hira", "ja-Kana"),
            downloadSizeMiB = 37.0f
        ),
        ModelPack(
            id = "ko",
            fileName = "ko.tzf",
            displayName = "Korean",
            languages = listOf("ko"),
            downloadSizeMiB = 36.0f
        ),
        ModelPack(
            id = "ar",
            fileName = "ar.tzf",
            displayName = "Arabic (MSA + 11 Dialects)",
            languages = listOf(
                "ar", "ar-EG", "ar-Levantine", "ar-Gulf", "ar-IQ", "ar-MA",
                "ar-DZ", "ar-TN", "ar-LY", "ar-SD", "ar-YE", "ar-MR"
            ),
            downloadSizeMiB = 29.8f
        ),
        ModelPack(
            id = "hi-mr-ur",
            fileName = "hi-mr-ur.tzf",
            displayName = "Hindi, Marathi, Urdu",
            languages = listOf("hi", "hi-Deva", "mr", "mr-Deva", "ur"),
            downloadSizeMiB = 30.4f
        ),
        ModelPack(
            id = "id-ms",
            fileName = "id-ms.tzf",
            displayName = "Indonesian, Malay",
            languages = listOf("id", "ms"),
            downloadSizeMiB = 29.9f
        ),
        ModelPack(
            id = "tr-az",
            fileName = "tr-az.tzf",
            displayName = "Turkish, Azerbaijani",
            languages = listOf("tr", "az"),
            downloadSizeMiB = 29.9f
        ),
        ModelPack(
            id = "vi",
            fileName = "vi.tzf",
            displayName = "Vietnamese",
            languages = listOf("vi"),
            downloadSizeMiB = 35.1f
        ),
        ModelPack(
            id = "fa",
            fileName = "fa.tzf",
            displayName = "Persian",
            languages = listOf("fa"),
            downloadSizeMiB = 34.2f
        ),
        ModelPack(
            id = "pl-cs-sk",
            fileName = "pl-cs-sk.tzf",
            displayName = "Polish, Czech, Slovak",
            languages = listOf("pl", "cs", "sk"),
            downloadSizeMiB = 30.3f
        ),
        ModelPack(
            id = "nl-sv-no-da-is-af",
            fileName = "nl-sv-no-da-is-af.tzf",
            displayName = "Dutch, Nordic & Afrikaans",
            languages = listOf("nl", "sv", "no-Bokmål", "no-Nynorsk", "da", "is", "af"),
            downloadSizeMiB = 36.5f
        ),
        ModelPack(
            id = "bg-sr-hr-bs-sl-mk",
            fileName = "bg-sr-hr-bs-sl-mk.tzf",
            displayName = "South Slavic (BG, SR, HR, BS, SL, MK)",
            languages = listOf("bg", "sr", "sr_latn", "hr", "bs", "sl", "mk"),
            downloadSizeMiB = 35.1f
        ),
        ModelPack(
            id = "ta-te-kn-ml",
            fileName = "ta-te-kn-ml.tzf",
            displayName = "Dravidian (Tamil, Telugu, Kannada, Malayalam)",
            languages = listOf("ta", "te", "kn", "ml"),
            downloadSizeMiB = 37.0f
        ),
        ModelPack(
            id = "gu-bn-pa-si-or-as",
            fileName = "gu-bn-pa-si-or-as.tzf",
            displayName = "Indic (GU, BN, PA, SI, OR, AS)",
            languages = listOf("gu", "bn", "pa", "si", "or", "as"),
            downloadSizeMiB = 36.5f
        ),
        ModelPack(
            id = "bn",
            fileName = "bn.tzf",
            displayName = "Bengali (Dedicated)",
            languages = listOf("bn"),
            downloadSizeMiB = 34.2f
        ),
        ModelPack(
            id = "yue",
            fileName = "yue.tzf",
            displayName = "Cantonese",
            languages = listOf("yue"),
            downloadSizeMiB = 37.9f
        ),
        ModelPack(
            id = "th-lo",
            fileName = "th-lo.tzf",
            displayName = "Thai, Lao",
            languages = listOf("th", "lo"),
            downloadSizeMiB = 35.1f
        ),
        ModelPack(
            id = "uz",
            fileName = "uz.tzf",
            displayName = "Uzbek (Latin, Mixed, Cyrillic)",
            languages = listOf("uz-Latn", "uz-Latin-Russian", "uz-Cyrl"),
            downloadSizeMiB = 32.6f
        ),
        ModelPack(
            id = "hu-fi-et",
            fileName = "hu-fi-et.tzf",
            displayName = "Hungarian, Finnish, Estonian",
            languages = listOf("hu", "fi", "et"),
            downloadSizeMiB = 36.0f
        ),
        ModelPack(
            id = "ro-sq",
            fileName = "ro-sq.tzf",
            displayName = "Romanian, Albanian",
            languages = listOf("ro", "sq"),
            downloadSizeMiB = 35.1f
        ),
        ModelPack(
            id = "he",
            fileName = "he.tzf",
            displayName = "Hebrew",
            languages = listOf("he"),
            downloadSizeMiB = 36.0f
        ),
        ModelPack(
            id = "el",
            fileName = "el.tzf",
            displayName = "Greek",
            languages = listOf("el"),
            downloadSizeMiB = 34.2f
        ),
        ModelPack(
            id = "kk-ky",
            fileName = "kk-ky.tzf",
            displayName = "Kazakh, Kyrgyz",
            languages = listOf("kk", "ky"),
            downloadSizeMiB = 36.0f
        ),
        ModelPack(
            id = "ka-hy",
            fileName = "ka-hy.tzf",
            displayName = "Georgian, Armenian",
            languages = listOf("ka", "hy"),
            downloadSizeMiB = 35.1f
        ),
        ModelPack(
            id = "lt-lv",
            fileName = "lt-lv.tzf",
            displayName = "Lithuanian, Latvian",
            languages = listOf("lt", "lv"),
            downloadSizeMiB = 35.1f
        ),
        ModelPack(
            id = "ku",
            fileName = "ku.tzf",
            displayName = "Kurdish (Kurmanji & Sorani)",
            languages = listOf("ku-Kurmanji", "ku-Sorani"),
            downloadSizeMiB = 35.1f
        ),
        ModelPack(
            id = "my",
            fileName = "my.tzf",
            displayName = "Burmese",
            languages = listOf("my"),
            downloadSizeMiB = 34.2f
        ),
        ModelPack(
            id = "en-km",
            fileName = "en-km.tzf",
            displayName = "Khmer",
            languages = listOf("km"),
            downloadSizeMiB = 28.7f
        ),
        ModelPack(
            id = "am",
            fileName = "am.tzf",
            displayName = "Amharic",
            languages = listOf("am"),
            downloadSizeMiB = 35.0f
        ),
        ModelPack(
            id = "be",
            fileName = "be.tzf",
            displayName = "Belarusian",
            languages = listOf("be"),
            downloadSizeMiB = 35.1f
        ),
        ModelPack(
            id = "tt-ba",
            fileName = "tt-ba.tzf",
            displayName = "Tatar, Bashkir",
            languages = listOf("tt", "ba"),
            downloadSizeMiB = 36.0f
        ),
        ModelPack(
            id = "mn",
            fileName = "mn.tzf",
            displayName = "Mongolian",
            languages = listOf("mn"),
            downloadSizeMiB = 35.0f
        ),
        ModelPack(
            id = "tg",
            fileName = "tg.tzf",
            displayName = "Tajik",
            languages = listOf("tg"),
            downloadSizeMiB = 35.0f
        ),
        ModelPack(
            id = "tk",
            fileName = "tk.tzf",
            displayName = "Turkmen",
            languages = listOf("tk"),
            downloadSizeMiB = 35.1f
        )
    )

    private val languageNames = mapOf(
        "en" to "English", "ru" to "Russian", "uk" to "Ukrainian",
        "es" to "Spanish", "it" to "Italian", "pt" to "Portuguese",
        "fr" to "French", "de" to "German",
        "zh" to "中文", "zh-Hans" to "中文（简体）", "zh-Hant" to "中文（繁体）",
        "ja" to "Japanese", "ja-Hira" to "Japanese (Hiragana)", "ja-Kana" to "Japanese (Katakana)",
        "ko" to "Korean", "yue" to "粤语",
        "ar" to "Arabic (MSA)", "ar-EG" to "Arabic (Egyptian)", "ar-Levantine" to "Arabic (Levantine)",
        "ar-Gulf" to "Arabic (Gulf)", "ar-IQ" to "Arabic (Iraqi)", "ar-MA" to "Arabic (Moroccan)",
        "ar-DZ" to "Arabic (Algerian)", "ar-TN" to "Arabic (Tunisian)", "ar-LY" to "Arabic (Libyan)",
        "ar-SD" to "Arabic (Sudanese)", "ar-YE" to "Arabic (Yemeni)", "ar-MR" to "Arabic (Mauritanian)",
        "hi" to "Hindi", "hi-Deva" to "Hindi (Devanagari)", "mr" to "Marathi", "mr-Deva" to "Marathi (Devanagari)", "ur" to "Urdu",
        "id" to "Indonesian", "ms" to "Malay", "tr" to "Turkish", "az" to "Azerbaijani",
        "vi" to "Vietnamese", "fa" to "Persian",
        "pl" to "Polish", "cs" to "Czech", "sk" to "Slovak",
        "nl" to "Dutch", "sv" to "Swedish", "no" to "Norwegian",
        "no-Bokmål" to "Norwegian (Bokmål)", "no-Nynorsk" to "Norwegian (Nynorsk)",
        "nb" to "Norwegian (Bokmål)", "nn" to "Norwegian (Nynorsk)",
        "da" to "Danish", "is" to "Icelandic", "af" to "Afrikaans",
        "bg" to "Bulgarian", "sr" to "Serbian (Cyrillic)", "sr_latn" to "Serbian (Latin)",
        "hr" to "Croatian", "bs" to "Bosnian", "sl" to "Slovenian", "mk" to "Macedonian",
        "ta" to "Tamil", "te" to "Telugu", "kn" to "Kannada", "ml" to "Malayalam",
        "gu" to "Gujarati", "bn" to "Bengali", "pa" to "Punjabi", "si" to "Sinhala",
        "or" to "Odia", "as" to "Assamese",
        "th" to "Thai", "lo" to "Lao", "my" to "Burmese", "km" to "Khmer",
        "uz" to "Uzbek", "uz-Latn" to "Uzbek (Latin)", "uz-Latin-Russian" to "Uzbek (Mixed)", "uz-Cyrl" to "Uzbek (Cyrillic)",
        "hu" to "Hungarian", "fi" to "Finnish", "et" to "Estonian",
        "ro" to "Romanian", "sq" to "Albanian", "he" to "Hebrew", "el" to "Greek",
        "kk" to "Kazakh", "ky" to "Kyrgyz", "ka" to "Georgian", "hy" to "Armenian",
        "lt" to "Lithuanian", "lv" to "Latvian",
        "ku" to "Kurdish", "ku-Kurmanji" to "Kurdish (Kurmanji)", "ku-Sorani" to "Kurdish (Sorani)",
        "am" to "Amharic", "be" to "Belarusian", "tt" to "Tatar", "ba" to "Bashkir",
        "mn" to "Mongolian", "tg" to "Tajik", "tk" to "Turkmen",
        "nospeech" to "No Speech", "other" to "Other"
    )

    fun languageName(code: String): String {
        languageNames[code]?.let { return it }
        val base = code.substringBefore('-').substringBefore('_')
        return languageNames[base]?.let { "$it ($code)" } ?: code.uppercase()
    }

    fun packForLanguage(langCode: String, installedIds: Set<String>): ModelPack? {
        val exact = packs.firstOrNull { pack ->
            pack.id in installedIds && pack.languages.any { it.equals(langCode, ignoreCase = true) }
        }
        if (exact != null) return exact
        val base = langCode.substringBefore('-').substringBefore('_')
        return packs.firstOrNull { pack ->
            pack.id in installedIds && pack.languages.any {
                it.substringBefore('-').substringBefore('_').equals(base, ignoreCase = true)
            }
        }
    }

    fun anyPackForLanguage(langCode: String): ModelPack? {
        val exact = packs.firstOrNull { pack ->
            pack.languages.any { it.equals(langCode, ignoreCase = true) }
        }
        if (exact != null) return exact
        val base = langCode.substringBefore('-').substringBefore('_')
        return packs.firstOrNull { pack ->
            pack.languages.any {
                it.substringBefore('-').substringBefore('_').equals(base, ignoreCase = true)
            }
        }
    }
}
