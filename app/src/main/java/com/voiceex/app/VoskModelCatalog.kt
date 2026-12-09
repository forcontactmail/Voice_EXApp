package com.voiceex.app

import java.util.Locale

internal data class VoskModelOption(
    val id: String,
    val title: String,
    val languageCode: String,
    val size: String,
    val downloadUrl: String?,
    val bundledAssetPath: String? = null,
) {
    val bundled: Boolean
        get() = bundledAssetPath != null
}

internal object VoskModelCatalog {
    const val DEFAULT_MODEL_ID = "en-us-0.22-lgraph"

    val models = listOf(
        VoskModelOption(
            id = DEFAULT_MODEL_ID,
            title = "English US 0.22 · lgraph",
            languageCode = "EN",
            size = "128 МБ",
            downloadUrl = null,
            bundledAssetPath = "vosk/vosk-model-en-us-0.22-lgraph",
        ),
        VoskModelOption(
            id = "small-en-us-0.15",
            title = "English US small 0.15",
            languageCode = "EN",
            size = "40 МБ",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
        ),
        VoskModelOption(
            id = "small-de-0.15",
            title = "German small 0.15",
            languageCode = "DE",
            size = "45 МБ",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-de-0.15.zip",
        ),
        VoskModelOption(
            id = "small-ru-0.22",
            title = "Russian small 0.22",
            languageCode = "RU",
            size = "45 МБ",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip",
        ),
    )

    fun find(id: String): VoskModelOption? = models.firstOrNull { it.id == id }

    fun supportsLanguage(modelId: String, localeTag: String): Boolean {
        val languageCode = Locale.forLanguageTag(localeTag).language.uppercase(Locale.US)
        return find(modelId)?.languageCode == languageCode
    }
}

internal fun voskGrammar(
    phrase: Phrase?,
    languageCode: String,
    enabled: Boolean,
    commandLanguageCode: String = languageCode,
): String? {
    if (!enabled) return null

    val commandLanguage = commandLanguageCode.uppercase(Locale.US)
    val phrases = buildList {
        phrase?.acceptedTranslations?.forEach(::add)
        voiceCommandDescriptions.forEach { command ->
            command.synonymsByLanguage[commandLanguage].orEmpty().forEach(::add)
        }
        add("[unk]")
    }
    return phrases.distinct().joinToString(prefix = "[", postfix = "]", separator = ",") { value ->
        "\"" + value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t") + "\""
    }
}
