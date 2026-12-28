package com.wa.beastclient.data.media

import java.util.Locale

/**
 * A language voice messages can be written down in. Names are shown in the picker, WhatsApp-style:
 * the language's own name with the English one under it.
 *
 * @property modelFile the [TranscriptFile] that knows this language
 * @property modelCode what that model calls it
 */
data class TranscriptLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val modelFile: String,
    val modelCode: String = code
) {
    /** The language as it's heard: Traditional and Simplified Chinese are written differently but sound the same. */
    val spokenCode: String get() = if (code.startsWith("ku-")) code else code.substringBefore('-')
}

/** A file from tinyasr's model collection. It's downloaded packed, and [size] and [sha256] are of the packed file. */
data class TranscriptFile(val name: String, val size: Long, val sha256: String) {
    // One exact version, so a file can't change under us.
    val url: String
        get() = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/" +
            "7a22af6ecb5b28aab96afb92be6b528b079a4d7d/models/$name.gz"
}

/** What tinyasr (GPL-3.0-or-later) can transcribe, and the files each language needs. */
object TranscriptCatalog {
    const val AUTO = "auto"

    /** Tells speech from silence. */
    val VAD = TranscriptFile("silero_vad.onnx", 1_936_861L, "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13")

    /** Adds paragraphs to long messages. */
    val PARAGRAPHS = TranscriptFile("tinypar.tpar", 714_826L, "cc84c450dd4e4fd84932e09f1e4154cced22ce2026a2e949d26ceeca072a4d50")

    /** Tells which language is spoken. */
    val LANGUAGE_DETECTOR = TranscriptFile("tinylid.bin", 3_877_996L, "40237963d6012b31ac8a62a3efe887f0a1a1a07ed6dd99bf0b3e48b739029876")

    val MODELS: List<TranscriptFile> = listOf(
        TranscriptFile("am.tzf", 36_730_123L, "51a75b6df8bdc1b1d220015c5a9849499dfe63b8e1c59b7e9d4fa5777f6bb827"),
        TranscriptFile("ar.tzf", 31_288_180L, "ab77dcb6a17fd2b4b0d0ecf1534f6b1147ab28dbabcd6e5a4c4340bdd5eeb4e3"),
        TranscriptFile("be.tzf", 36_771_925L, "550c75a2e67f7d9a8f9a294a30d174ea3d4e6823035ce7905581f034c406f744"),
        TranscriptFile("bg-sr-hr-bs-sl-mk.tzf", 36_792_910L, "5a0818f88129b4ca15a6e5684901329a056661d9b8b8025d69ac8bb242d9d189"),
        TranscriptFile("bn.tzf", 35_834_382L, "acf676cdf33b97072f83224a5af7af105f1a4d86d7e448b6a4afc5d387cba791"),
        TranscriptFile("el.tzf", 35_845_004L, "d3f8672c1908d2bcc34c92ee33b32ea89deea0c0e94559b923d5b4a7f3cc2361"),
        TranscriptFile("en-es-it-pt.tzf", 32_201_841L, "7f2dcfcf16abd076769291aff538afa48ae08697c1ec69b90c7b9896f28b2e20"),
        TranscriptFile("en-km.tzf", 30_127_841L, "3c967ecf85208ef859f8610084df306b844f01a82f072aeda1413f960774d590"),
        TranscriptFile("en-ru-uk.tzf", 33_400_935L, "5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53"),
        TranscriptFile("fa.tzf", 35_815_690L, "88dce8f9af55e337f325834222808017fe5764a35e5a8ac52375b4779808e71f"),
        TranscriptFile("fr-de.tzf", 32_274_593L, "bad824503ae2250abab9004e36e863746e540209e01200a2294314e185a6b226"),
        TranscriptFile("gu-bn-pa-si-or-as.tzf", 38_290_793L, "5199fb8981ed019731d7baa1b078043607814b9c10ee76f0ef741a4583d9c83d"),
        TranscriptFile("he.tzf", 37_799_563L, "dcda824d137c690816796803af6dfccaab82beb3a1d9387e446803b12aa2d365"),
        TranscriptFile("hi-mr-ur.tzf", 31_845_582L, "e3e961db0dfb0fc7508b70015280a1e7aae97d5a458840ca08b7d475e59a94ed"),
        TranscriptFile("hu-fi-et.tzf", 37_774_766L, "1a9748a89206e1dd0d34111d36e9c26e6ce81118da9258287601adcaaebca353"),
        TranscriptFile("id-ms.tzf", 31_307_736L, "5f4dc3a9a59b4ffbac3dfcef3cbd487c1859cb3967f38c1400e7a85230ae7eac"),
        TranscriptFile("ja.tzf", 38_764_152L, "a45ae9ceefd835f445129186d305162ee40a2c7603b2c8bd762e4a51cbb303d7"),
        TranscriptFile("ka-hy.tzf", 36_813_389L, "28977ea8f4dae34968e1bc8f717dc8c34773fdbad97e5991c4fa369e22e5d73b"),
        TranscriptFile("kk-ky.tzf", 37_766_858L, "9af0bc3bb49824d7c5e02a9f81118b19d5d8984af75479a8ab18e8e0ccc7bd12"),
        TranscriptFile("ko.tzf", 37_771_646L, "90628502ceb88b0d06f7d47a0d01f2a2c5be7ff5df940050c8a58837396a24f0"),
        TranscriptFile("ku.tzf", 36_787_158L, "142e1985f19571e75761fecd7d40d27d67f6c21090e4245cdebbb28205b08ae8"),
        TranscriptFile("lt-lv.tzf", 36_807_639L, "908d833e27a77289c20ff114b9567e45836d33eb7b79af037df649906b7d6991"),
        TranscriptFile("mn.tzf", 36_715_471L, "4ad0c074a4996f2e7de27a96504b5967fb53dc218b1c701c7c7b34d87f50f295"),
        TranscriptFile("my.tzf", 35_838_550L, "d0deec7b8c745e5f66424c3b98e745d300b0c5f881372a040216dfcbdffda7ce"),
        TranscriptFile("nl-sv-no-da-is-af.tzf", 38_278_216L, "f3953e13b986071c11fc333ae6d9ca973fc0a67e9364fb5203e4ac7082e8d234"),
        TranscriptFile("pl-cs-sk.tzf", 31_813_763L, "66ecf9a7b787e9dc77e8b1eb56357e38f309101ea8c531825b34961f8da891fd"),
        TranscriptFile("ro-sq.tzf", 36_809_390L, "3ded1e7a2330cf38ebabbf1521d90f91ab6f3c32fbf01be009910fc190546d91"),
        TranscriptFile("ta-te-kn-ml.tzf", 38_749_394L, "650a602c38c3472f0edc7aed79419fa059dc1b8887dc2e49e2333503add04853"),
        TranscriptFile("tg.tzf", 36_742_394L, "362f72d70df36b7c7dfeb78b440165d2c3035468dcb39eed0997aa371ebe2f69"),
        TranscriptFile("th-lo.tzf", 36_804_870L, "0293cfe94a3a344c308365e348570427d6436f7bcc737da961d69eedc4c2b7d8"),
        TranscriptFile("tk.tzf", 36_778_359L, "17c8a03f92f6a80f3d20536fea81b685b8fe801f7b2226c767cf0f27fb27c967"),
        TranscriptFile("tr-az.tzf", 31_313_496L, "8c24de3262e4615cb0734a32be7ebf9e48eaddf60d9a9bfd4f95d16bb0691a78"),
        TranscriptFile("tt-ba.tzf", 37_754_681L, "3417ec872ce7cd9fff0935534a01d788d05b66d5c3e1b6c84f2b46d020442052"),
        TranscriptFile("uz.tzf", 34_192_838L, "28593eb4d94907077162a508c3953913e25ee1ae7e1c49888812e86e4a955546"),
        TranscriptFile("vi.tzf", 36_794_068L, "57435cb0ccc03aabd571b15fe550dcb5474f7abc75d4e7f541aaa7d5cf6d25fe"),
        TranscriptFile("yue.tzf", 39_728_127L, "8e7cce5aed5c546930259bb7f0eb5073b72194c2a403775b5b30e00c32fec29e"),
        TranscriptFile("zh.tzf", 37_248_428L, "533cd1ccf30fc6f4e0308dfa81f80f0323bacc51a927c1850a24e7a8e176bb59")
    )

    /** The most used ones first, then by English name. */
    val LANGUAGES: List<TranscriptLanguage> = listOf(
        TranscriptLanguage("en", "English", "English", "en-ru-uk.tzf"),
        TranscriptLanguage("es", "Español", "Spanish", "en-es-it-pt.tzf"),
        TranscriptLanguage("pt", "Português", "Portuguese", "en-es-it-pt.tzf"),
        TranscriptLanguage("ru", "Русский", "Russian", "en-ru-uk.tzf"),
        TranscriptLanguage("ar", "العربية", "Arabic", "ar.tzf"),
        TranscriptLanguage("fr", "Français", "French", "fr-de.tzf"),
        TranscriptLanguage("it", "Italiano", "Italian", "en-es-it-pt.tzf"),
        TranscriptLanguage("tr", "Türkçe", "Turkish", "tr-az.tzf"),
        TranscriptLanguage("de", "Deutsch", "German", "fr-de.tzf"),
        TranscriptLanguage("hi", "हिन्दी", "Hindi", "hi-mr-ur.tzf"),
        TranscriptLanguage("ur", "اردو", "Urdu", "hi-mr-ur.tzf"),
        TranscriptLanguage("id", "Bahasa Indonesia", "Indonesian", "id-ms.tzf"),
        TranscriptLanguage("bn", "বাংলা", "Bengali", "bn.tzf"),
        TranscriptLanguage("pa", "ਪੰਜਾਬੀ", "Punjabi", "gu-bn-pa-si-or-as.tzf"),
        TranscriptLanguage("fa", "فارسی", "Persian", "fa.tzf"),
        TranscriptLanguage("zh-Hans", "简体中文", "Chinese (Simplified)", "zh.tzf"),
        TranscriptLanguage("zh-Hant", "繁體中文", "Chinese (Traditional)", "zh.tzf"),
        TranscriptLanguage("ja", "日本語", "Japanese", "ja.tzf"),
        TranscriptLanguage("ko", "한국어", "Korean", "ko.tzf"),
        TranscriptLanguage("af", "Afrikaans", "Afrikaans", "nl-sv-no-da-is-af.tzf"),
        TranscriptLanguage("sq", "Shqip", "Albanian", "ro-sq.tzf"),
        TranscriptLanguage("am", "አማርኛ", "Amharic", "am.tzf"),
        TranscriptLanguage("hy", "Հայերեն", "Armenian", "ka-hy.tzf"),
        TranscriptLanguage("as", "অসমীয়া", "Assamese", "gu-bn-pa-si-or-as.tzf"),
        TranscriptLanguage("az", "Azərbaycanca", "Azerbaijani", "tr-az.tzf"),
        TranscriptLanguage("ba", "Башҡортса", "Bashkir", "tt-ba.tzf"),
        TranscriptLanguage("be", "Беларуская", "Belarusian", "be.tzf"),
        TranscriptLanguage("bs", "Bosanski", "Bosnian", "bg-sr-hr-bs-sl-mk.tzf"),
        TranscriptLanguage("bg", "Български", "Bulgarian", "bg-sr-hr-bs-sl-mk.tzf"),
        TranscriptLanguage("my", "မြန်မာ", "Burmese", "my.tzf"),
        TranscriptLanguage("yue", "粵語", "Cantonese", "yue.tzf"),
        TranscriptLanguage("hr", "Hrvatski", "Croatian", "bg-sr-hr-bs-sl-mk.tzf"),
        TranscriptLanguage("cs", "Čeština", "Czech", "pl-cs-sk.tzf"),
        TranscriptLanguage("da", "Dansk", "Danish", "nl-sv-no-da-is-af.tzf"),
        TranscriptLanguage("nl", "Nederlands", "Dutch", "nl-sv-no-da-is-af.tzf"),
        TranscriptLanguage("et", "Eesti", "Estonian", "hu-fi-et.tzf"),
        TranscriptLanguage("fi", "Suomi", "Finnish", "hu-fi-et.tzf"),
        TranscriptLanguage("ka", "ქართული", "Georgian", "ka-hy.tzf"),
        TranscriptLanguage("el", "Ελληνικά", "Greek", "el.tzf"),
        TranscriptLanguage("gu", "ગુજરાતી", "Gujarati", "gu-bn-pa-si-or-as.tzf"),
        TranscriptLanguage("he", "עברית", "Hebrew", "he.tzf"),
        TranscriptLanguage("hu", "Magyar", "Hungarian", "hu-fi-et.tzf"),
        TranscriptLanguage("is", "Íslenska", "Icelandic", "nl-sv-no-da-is-af.tzf"),
        TranscriptLanguage("kn", "ಕನ್ನಡ", "Kannada", "ta-te-kn-ml.tzf"),
        TranscriptLanguage("kk", "Қазақша", "Kazakh", "kk-ky.tzf"),
        TranscriptLanguage("km", "ខ្មែរ", "Khmer", "en-km.tzf"),
        TranscriptLanguage("ku-Kurmanji", "Kurdî (Kurmancî)", "Kurdish (Kurmanji)", "ku.tzf"),
        TranscriptLanguage("ku-Sorani", "کوردی (سۆرانی)", "Kurdish (Sorani)", "ku.tzf"),
        TranscriptLanguage("ky", "Кыргызча", "Kyrgyz", "kk-ky.tzf"),
        TranscriptLanguage("lo", "ລາວ", "Lao", "th-lo.tzf"),
        TranscriptLanguage("lv", "Latviešu", "Latvian", "lt-lv.tzf"),
        TranscriptLanguage("lt", "Lietuvių", "Lithuanian", "lt-lv.tzf"),
        TranscriptLanguage("mk", "Македонски", "Macedonian", "bg-sr-hr-bs-sl-mk.tzf"),
        TranscriptLanguage("ms", "Bahasa Melayu", "Malay", "id-ms.tzf"),
        TranscriptLanguage("ml", "മലയാളം", "Malayalam", "ta-te-kn-ml.tzf"),
        TranscriptLanguage("mr", "मराठी", "Marathi", "hi-mr-ur.tzf"),
        TranscriptLanguage("mn", "Монгол", "Mongolian", "mn.tzf"),
        TranscriptLanguage("no", "Norsk", "Norwegian", "nl-sv-no-da-is-af.tzf", "no-Bokmål"),
        TranscriptLanguage("or", "ଓଡ଼ିଆ", "Odia", "gu-bn-pa-si-or-as.tzf"),
        TranscriptLanguage("pl", "Polski", "Polish", "pl-cs-sk.tzf"),
        TranscriptLanguage("ro", "Română", "Romanian", "ro-sq.tzf"),
        TranscriptLanguage("sr", "Српски", "Serbian (Cyrillic)", "bg-sr-hr-bs-sl-mk.tzf"),
        TranscriptLanguage("sr-Latn", "Srpski", "Serbian (Latin)", "bg-sr-hr-bs-sl-mk.tzf", "sr_latn"),
        TranscriptLanguage("si", "සිංහල", "Sinhala", "gu-bn-pa-si-or-as.tzf"),
        TranscriptLanguage("sk", "Slovenčina", "Slovak", "pl-cs-sk.tzf"),
        TranscriptLanguage("sl", "Slovenščina", "Slovenian", "bg-sr-hr-bs-sl-mk.tzf"),
        TranscriptLanguage("sv", "Svenska", "Swedish", "nl-sv-no-da-is-af.tzf"),
        TranscriptLanguage("tg", "Тоҷикӣ", "Tajik", "tg.tzf"),
        TranscriptLanguage("ta", "தமிழ்", "Tamil", "ta-te-kn-ml.tzf"),
        TranscriptLanguage("tt", "Татарча", "Tatar", "tt-ba.tzf"),
        TranscriptLanguage("te", "తెలుగు", "Telugu", "ta-te-kn-ml.tzf"),
        TranscriptLanguage("th", "ไทย", "Thai", "th-lo.tzf"),
        TranscriptLanguage("tk", "Türkmençe", "Turkmen", "tk.tzf"),
        TranscriptLanguage("uk", "Українська", "Ukrainian", "en-ru-uk.tzf"),
        TranscriptLanguage("uz", "Oʻzbekcha", "Uzbek (Latin)", "uz.tzf", "uz-Latn"),
        TranscriptLanguage("uz-Cyrl", "Ўзбекча", "Uzbek (Cyrillic)", "uz.tzf"),
        TranscriptLanguage("vi", "Tiếng Việt", "Vietnamese", "vi.tzf")
    )

    /** Which one to write when a spoken language is heard; Android and the detector have other names for some. */
    fun language(code: String): TranscriptLanguage? = LANGUAGES.firstOrNull { it.code == code }

    fun model(language: TranscriptLanguage): TranscriptFile = MODELS.first { it.name == language.modelFile }

    /** The phone's own language, or English when it can't be transcribed. */
    fun deviceLanguage(locale: Locale): TranscriptLanguage {
        val lang = locale.language.lowercase(Locale.ROOT)
        val code = when (lang) {
            "in" -> "id"
            "iw" -> "he"
            "nb", "nn" -> "no"
            "ckb" -> "ku-Sorani"
            "ku", "kmr" -> "ku-Kurmanji"
            "zh" -> if (locale.script == "Hant" || locale.country in setOf("TW", "HK", "MO")) "zh-Hant" else "zh-Hans"
            "sr" -> if (locale.script == "Latn") "sr-Latn" else "sr"
            "uz" -> if (locale.script == "Cyrl") "uz-Cyrl" else "uz"
            else -> lang
        }
        return language(code) ?: LANGUAGES.first()
    }

    /** The language for a code from the detector, written the way [device] is when both sound the same. */
    fun spoken(code: String, device: TranscriptLanguage): TranscriptLanguage? {
        val heard = when (code) {
            "nb", "nn" -> "no"
            else -> if (code.startsWith("ku-")) code else code.substringBefore('-')
        }
        return device.takeIf { it.spokenCode == heard } ?: LANGUAGES.firstOrNull { it.spokenCode == heard }
    }

    /** Everything [code] needs. With [AUTO], one model is enough to start; others are offered when they're heard. */
    fun filesFor(code: String, device: TranscriptLanguage, downloaded: Set<String>): List<TranscriptFile> {
        val shared = listOf(VAD, PARAGRAPHS)
        if (code != AUTO) return listOf(model(language(code) ?: LANGUAGES.first())) + shared
        val any = MODELS.firstOrNull { it.name in downloaded } ?: model(device)
        return listOf(any, LANGUAGE_DETECTOR) + shared
    }
}
