package com.allerix.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentalControlsPolicyTest {
    private fun allowed(
        type: String = "Movie",
        rating: String? = "PG",
        genres: List<String>? = null,
        tags: List<String>? = null,
        parentId: String? = null,
        maxRating: String = "PG",
        kidsMode: Boolean = false,
        movies: Boolean = true,
        series: Boolean = true,
        anime: Boolean = true
    ) = isParentalContentAllowed(
        type, rating, genres, tags, parentId, maxRating, kidsMode, movies, series, anime
    )

    @Test fun movieRatingAtLimitIsAllowedAndHigherRatingIsBlocked() {
        assertTrue(allowed(rating = "PG", maxRating = "PG"))
        assertFalse(allowed(rating = "PG-13", maxRating = "PG"))
    }

    @Test fun televisionRatingsMapToEquivalentMovieRatings() {
        assertEquals(parentalRatingRank("TV-PG"), parentalRatingRank("PG"))
        assertEquals(parentalRatingRank("TV-14"), parentalRatingRank("PG-13"))
        assertEquals(parentalRatingRank("TV-MA"), parentalRatingRank("R"))
    }

    @Test fun kidsModeBlocksUnratedTitles() {
        assertFalse(allowed(rating = null, kidsMode = true))
        assertFalse(allowed(rating = "   ", kidsMode = true))
        assertTrue(allowed(rating = "G", kidsMode = true, maxRating = "PG"))
    }

    @Test fun nonKidsModeKeepsUnratedTitlesAvailable() {
        assertTrue(allowed(rating = null, kidsMode = false))
    }

    @Test fun categorySwitchesBlockOnlyTheirOwnCategory() {
        assertFalse(allowed(type = "Movie", movies = false))
        assertFalse(allowed(type = "Series", series = false))
        assertFalse(allowed(type = "Episode", series = false))
        assertTrue(allowed(type = "Movie", movies = true, series = false))
    }

    @Test fun animeMetadataTakesPrecedenceOverSeriesClassification() {
        assertFalse(allowed(type = "Series", genres = listOf("Animation", "Anime"), anime = false))
        assertTrue(allowed(type = "Series", genres = listOf("Anime"), anime = true, series = false))
        assertFalse(allowed(type = "Movie", tags = listOf("anime"), anime = false))
        assertFalse(allowed(type = "Episode", parentId = "anime-library-parent", anime = false))
    }

    @Test fun nonVideoItemsAreNotBlockedByMediaCategoryPolicy() {
        assertTrue(allowed(type = "Person", rating = "NC-17", movies = false, series = false, anime = false))
    }

    @Test fun unknownRatingsAreTreatedAsMostRestrictive() {
        assertFalse(allowed(rating = "UNRATED-VENDOR-CODE", maxRating = "R"))
        assertTrue(allowed(rating = "UNRATED-VENDOR-CODE", maxRating = "NC-17"))
    }
}
