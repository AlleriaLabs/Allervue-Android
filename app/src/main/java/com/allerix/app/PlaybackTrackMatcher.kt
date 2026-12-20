package com.allerix.app

/** One selectable Media3 track, retaining its group and in-group index. */
internal data class PlaybackTrackCandidate(
    val groupIndex: Int,
    val trackIndex: Int,
    val formatId: String?,
    val language: String?,
    val label: String?,
    val ordinal: Int = -1,
    val supported: Boolean = true
)

internal data class PlaybackTrackMatch(val groupIndex: Int, val trackIndex: Int)

/**
 * Matches Jellyfin stream metadata to Media3 tracks.
 *
 * Jellyfin stream indexes and Media3 Format.id values are different namespaces
 * for many direct-play containers. Prefer a reliable language match, using the
 * ID only to disambiguate tracks within that language. An ID is a last-resort
 * match only when Media3 did not expose language metadata for that candidate.
 */
internal object PlaybackTrackMatcher {
    fun find(
        candidates: List<PlaybackTrackCandidate>,
        selection: PlaybackTrackSelection
    ): PlaybackTrackMatch? {
        val requestedLanguage = normalizeLanguage(selection.language)
        val requestedId = selection.streamIndex.toString()

        if (requestedLanguage.isNotEmpty()) {
            val languageMatches = candidates.filter {
                it.supported && normalizeLanguage(it.language) == requestedLanguage
            }
            languageMatches.firstOrNull { it.formatId == requestedId }?.let {
                return PlaybackTrackMatch(it.groupIndex, it.trackIndex)
            }
            languageMatches.firstOrNull()?.let {
                return PlaybackTrackMatch(it.groupIndex, it.trackIndex)
            }
        }

        val title = selection.title?.trim()?.takeIf { it.isNotEmpty() }
        if (title != null) {
            candidates.firstOrNull {
                it.supported && it.label?.contains(title, ignoreCase = true) == true &&
                    (requestedLanguage.isEmpty() ||
                        normalizeLanguage(it.language).isEmpty() ||
                        normalizeLanguage(it.language) == requestedLanguage)
            }?.let { return PlaybackTrackMatch(it.groupIndex, it.trackIndex) }
        }

        // Some containers expose neither language nor stable IDs. In that case,
        // use the server's audio-stream ordinal, but never override a track whose
        // known language conflicts with the requested language.
        if (selection.streamOrdinal >= 0) {
            candidates.firstOrNull {
                it.supported && it.ordinal == selection.streamOrdinal &&
                    (requestedLanguage.isEmpty() || normalizeLanguage(it.language).isEmpty() ||
                        normalizeLanguage(it.language) == requestedLanguage)
            }?.let { return PlaybackTrackMatch(it.groupIndex, it.trackIndex) }
        }

        // Do not let a coincidentally equal numeric ID select a known, different
        // language (e.g. English format id "2" for Jellyfin's Japanese stream 2).
        candidates.firstOrNull {
            it.supported && it.formatId == requestedId && normalizeLanguage(it.language).isEmpty()
        }?.let { return PlaybackTrackMatch(it.groupIndex, it.trackIndex) }

        // If no language was supplied, retain ID matching for metadata-poor sources.
        if (requestedLanguage.isEmpty()) {
            candidates.firstOrNull { it.supported && it.formatId == requestedId }?.let {
                return PlaybackTrackMatch(it.groupIndex, it.trackIndex)
            }
        }
        return null
    }

    private fun normalizeLanguage(value: String?): String {
        val tag = value.orEmpty().trim().lowercase(java.util.Locale.ROOT)
            .substringBefore('-').substringBefore('_')
        return when (tag) {
            "", "und", "unknown", "zxx" -> ""
            "eng", "english" -> "en"
            "spa", "spanish", "espanol", "español" -> "es"
            "jpn", "japanese" -> "ja"
            "kor", "korean" -> "ko"
            "zho", "chi", "chinese", "中文" -> "zh"
            "fra", "fre", "french" -> "fr"
            "deu", "ger", "german" -> "de"
            "ita", "italian" -> "it"
            "por", "portuguese" -> "pt"
            "rus", "russian" -> "ru"
            "ara", "arabic" -> "ar"
            "fil", "tgl", "filipino" -> "fil"
            "tha", "thai" -> "th"
            "vie", "vietnamese" -> "vi"
            else -> tag
        }
    }
}
