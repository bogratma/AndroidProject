package com.simpleplayer.search.domain

import kotlinx.coroutines.flow.Flow

interface SearchSettings {
    val ascending: Flow<Boolean>
    val syncQuery: Flow<CatalogQuery>
    suspend fun rememberSearch(text: String)
    suspend fun toggleSort()
}
