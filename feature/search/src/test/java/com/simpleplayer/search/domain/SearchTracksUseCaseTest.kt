package com.simpleplayer.search.domain

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchTracksUseCaseTest {
    private val track = Track(42, "Night Jazz", "Artist")
    private val settings = FakeSearchSettings()
    private val repository = FakeTrackRepository(
        CachedCatalog(emptyList(), listOf(track), true, 1L, 20)
    )
    private val search = SearchTracksUseCase(repository, settings, flowOf(false))

    @Test
    fun remembersOnlyValidQueriesAndUsesCurrentSort() = runBlocking {
        val result = search.queries(flowOf("  jazz ")).first()
        assertEquals(CatalogQuery("jazz", false) to false, result)
        search.queries(flowOf("j")).first()
        search.queries(flowOf("")).first()
        assertEquals(CatalogQuery("jazz", false), settings.syncQuery.first())
    }

    @Test
    fun offlineUsesLocalMatchesWithoutPagination() = runBlocking {
        val query = CatalogQuery("jazz", true)
        val offline = search(query, false).first()
        assertEquals(listOf(track), offline.tracks)
        assertNull(offline.nextOffset)
        assertEquals(20, search(query, true).first().nextOffset)
    }
}
