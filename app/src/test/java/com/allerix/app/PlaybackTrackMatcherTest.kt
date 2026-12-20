package com.allerix.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackTrackMatcherTest {
    @Test
    fun languageWinsWhenNumericIdsCollideAcrossLanguages() {
        val candidates = listOf(
            PlaybackTrackCandidate(0, 0, "42", "eng", "English"),
            PlaybackTrackCandidate(1, 0, "7", "jpn", "Japanese")
        )
        assertEquals(
            PlaybackTrackMatch(1, 0),
            PlaybackTrackMatcher.find(candidates, PlaybackTrackSelection(42, language = "ja"))
        )
    }

    @Test
    fun exactIdDisambiguatesTracksWithinRequestedLanguage() {
        val candidates = listOf(
            PlaybackTrackCandidate(0, 0, "11", "jpn", "Japanese commentary"),
            PlaybackTrackCandidate(0, 1, "42", "jpn", "Japanese")
        )
        assertEquals(
            PlaybackTrackMatch(0, 1),
            PlaybackTrackMatcher.find(candidates, PlaybackTrackSelection(42, language = "ja"))
        )
    }

    @Test
    fun languageFallbackPreservesMatchedTrackIndex() {
        val candidates = listOf(
            PlaybackTrackCandidate(0, 0, "1", "eng", "English Commentary"),
            PlaybackTrackCandidate(0, 1, "2", "jpn", "Japanese")
        )
        assertEquals(
            PlaybackTrackMatch(0, 1),
            PlaybackTrackMatcher.find(candidates, PlaybackTrackSelection(99, language = "ja"))
        )
    }

    @Test
    fun threeLetterLanguageCodesAreNormalized() {
        val candidates = listOf(PlaybackTrackCandidate(2, 3, null, "eng-US", "English"))
        assertEquals(
            PlaybackTrackMatch(2, 3),
            PlaybackTrackMatcher.find(candidates, PlaybackTrackSelection(99, language = "en"))
        )
    }

    @Test
    fun displayNameJapaneseMatchesIsoJapaneseFormat() {
        val candidates = listOf(
            PlaybackTrackCandidate(0, 0, "1", "eng", "English"),
            PlaybackTrackCandidate(1, 0, "2", "ja", "Japanese")
        )
        assertEquals(
            PlaybackTrackMatch(1, 0),
            PlaybackTrackMatcher.find(candidates, PlaybackTrackSelection(99, language = "Japanese"))
        )
    }

    @Test
    fun titleIsUsedWhenIdAndLanguageDoNotMatch() {
        val candidates = listOf(PlaybackTrackCandidate(1, 2, "7", "und", "Japanese Commentary"))
        assertEquals(
            PlaybackTrackMatch(1, 2),
            PlaybackTrackMatcher.find(candidates, PlaybackTrackSelection(99, language = "ja", title = "commentary"))
        )
    }

    @Test
    fun noMatchingTrackReturnsNullInsteadOfSelectingDifferentLanguage() {
        val candidates = listOf(PlaybackTrackCandidate(0, 0, "1", "fra", "French"))
        assertNull(
            PlaybackTrackMatcher.find(candidates, PlaybackTrackSelection(99, language = "ja", title = "Japanese"))
        )
    }

    @Test
    fun streamOrdinalMatchesWhenContainerOmitsLanguageAndIds() {
        val candidates = listOf(
            PlaybackTrackCandidate(0, 0, null, null, null, ordinal = 0),
            PlaybackTrackCandidate(0, 1, null, null, null, ordinal = 1)
        )
        assertEquals(
            PlaybackTrackMatch(0, 1),
            PlaybackTrackMatcher.find(candidates, PlaybackTrackSelection(99, language = "ja", streamOrdinal = 1))
        )
    }

    @Test
    fun streamOrdinalDoesNotOverrideKnownConflictingLanguage() {
        val candidates = listOf(PlaybackTrackCandidate(0, 0, null, "eng", "English", ordinal = 1))
        assertNull(PlaybackTrackMatcher.find(candidates, PlaybackTrackSelection(99, language = "ja", streamOrdinal = 1)))
    }

    @Test
    fun unsupportedLanguageMatchIsNotSelected() {
        val candidates = listOf(PlaybackTrackCandidate(0, 0, null, "jpn", "Japanese", supported = false))
        assertNull(PlaybackTrackMatcher.find(candidates, PlaybackTrackSelection(99, language = "ja")))
    }

    @Test
    fun idFallbackWorksWhenMedia3DoesNotExposeLanguage() {
        val candidates = listOf(PlaybackTrackCandidate(0, 0, "42", null, "Track 42"))
        assertEquals(
            PlaybackTrackMatch(0, 0),
            PlaybackTrackMatcher.find(candidates, PlaybackTrackSelection(42, language = "ja"))
        )
    }

    @Test
    fun emptyLanguageDoesNotAccidentallyMatchUnknownTracks() {
        val candidates = listOf(PlaybackTrackCandidate(0, 0, null, null, null))
        assertNull(PlaybackTrackMatcher.find(candidates, PlaybackTrackSelection(99)))
    }
}
