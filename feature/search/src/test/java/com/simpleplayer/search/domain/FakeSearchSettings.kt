package com.simpleplayer.search.domain

import kotlinx.coroutines.flow.flowOf

internal class FakeSearchSettings : SearchSettings {
    private var last = ""
    override val ascending = flowOf(false)
    override val syncQuery get() = flowOf(CatalogQuery(last, false))
    override suspend fun rememberSearch(text: String) { last = text }
    override suspend fun toggleSort() = error("Unexpected sort change")
}
