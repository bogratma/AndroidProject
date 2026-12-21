package com.simpleplayer.search.domain

class CatalogException(
    val error: CatalogError,
    val retryAtMillis: Long = 0
) : Exception()
