package com.simpleplayer.data.remote

internal class CatalogException(
    val error: CatalogError,
    val retryAtMillis: Long = 0
) : Exception()
