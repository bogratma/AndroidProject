package com.simpleplayer.ui.search.state

import com.simpleplayer.search.domain.CatalogError

data class SearchError(val reason: CatalogError, val retryAtMillis: Long = 0) : SearchResult
