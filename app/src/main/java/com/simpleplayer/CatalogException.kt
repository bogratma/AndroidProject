package com.simpleplayer

internal class CatalogException(
    val error: CatalogError,
    val retryAtMillis: Long = 0
) : Exception()
