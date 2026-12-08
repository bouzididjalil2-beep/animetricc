package com.animetric.app

import org.junit.Assert.*
import org.junit.Test

class LibraryEditingTest {
    private val library = listOf(
        AnimeItem("Steins;Gate", episodes = 12, total = 24, malId = 9253),
        AnimeItem("Monster", episodes = 5, total = 74)
    )

    @Test fun editUpdatesOnlyTitleAndEpisodeFieldsAndPreservesMetadata() {
        val result = validateAnimeEdit(library, 0, "Steins;Gate 0", "23", "23")
        assertTrue(result.isValid)
        assertEquals("Steins;Gate 0", result.updated?.title)
        assertEquals(23, result.updated?.episodes)
        assertEquals(23, result.updated?.total)
        assertEquals(9253, result.updated?.malId)
        assertEquals("Steins;Gate", library[0].title) // validation is non-mutating
    }

    @Test fun editRejectsDuplicateNamesAfterNormalization() {
        val result = validateAnimeEdit(library, 0, " MONSTER ", "1", "74")
        assertFalse(result.isValid)
        assertNotNull(result.error)
    }

    @Test fun editRejectsWatchedEpisodesAboveKnownTotal() {
        val result = validateAnimeEdit(library, 0, "Steins;Gate", "25", "24")
        assertFalse(result.isValid)
    }

    @Test fun editAllowsUnknownTotalButRequiresNumericFields() {
        assertTrue(validateAnimeEdit(library, 0, "Steins;Gate", "100", "0").isValid)
        assertFalse(validateAnimeEdit(library, 0, "Steins;Gate", "many", "0").isValid)
        assertFalse(validateAnimeEdit(library, 0, "Steins;Gate", "1", "unknown").isValid)
    }

    @Test fun addingEnforcesCapacityAndNormalizedUniqueness() {
        assertFalse(canAddAnime(library, " STEINS GATE "))
        assertFalse(canAddAnime(library, "New title", capacity = 2))
        assertFalse(canAddAnime(library, "!!!"))
        assertTrue(canAddAnime(library, "New title"))
    }

    @Test fun counterNeverGoesNegativeOrBeyondKnownTotal() {
        assertEquals(0, adjustedWatchedEpisodes(0, -1, 24))
        assertEquals(24, adjustedWatchedEpisodes(23, 1, 24))
        assertEquals(100_000, adjustedWatchedEpisodes(99_999, 5, 0))
    }

    @Test fun invalidIndexAndOutOfRangeValuesAreRejected() {
        assertFalse(validateAnimeEdit(library, 4, "Title", "0", "0").isValid)
        assertFalse(validateAnimeEdit(library, 0, "Title", "100001", "0").isValid)
        assertFalse(validateAnimeEdit(library, 0, " ", "0", "0").isValid)
        assertFalse(validateAnimeEdit(library, 0, "!!!", "0", "0").isValid)
    }

    @Test fun libraryStorageValidationRejectsInvalidMetadataAndDuplicateNames() {
        val valid = AnimeItem("Steins;Gate", episodes = 24, total = 24, malId = 9253, year = 2011,
            format = "TV", genres = listOf("Sci-Fi"), studios = listOf("White Fox"), addedAt = 100L)
        assertTrue(isValidLibraryItems(listOf(valid)))
        assertFalse(isValidLibraryItems(listOf(valid, valid.copy(title = "steins gate"))))
        assertFalse(isValidLibraryItems(listOf(valid.copy(addedAt = -1L))))
        assertFalse(isValidLibraryItems(listOf(valid.copy(imageUrl = "file:///private/path"))))
        assertFalse(isValidLibraryItems(listOf(valid.copy(genres = List(31) { "Genre $it" }))))
    }

    @Test fun libraryStorageValidationEnforcesEpisodeAndCapacityBoundaries() {
        val valid = AnimeItem("Example", episodes = 10, total = 10)
        assertTrue(isValidLibraryItems(listOf(valid)))
        assertFalse(isValidLibraryItems(listOf(valid.copy(episodes = 11))))
        assertFalse(isValidLibraryItems((1..151).map { AnimeItem("Title $it") }))
    }
}
