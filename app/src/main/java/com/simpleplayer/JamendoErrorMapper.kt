package com.simpleplayer

import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED

private const val HTTP_TOO_MANY_REQUESTS = 429
private const val HTTP_LAST_SERVER_ERROR = 599

internal object JamendoCode {
    const val SUCCESS = 0
    const val INVALID_CLIENT_ID = 5
    const val RATE_LIMIT_EXCEEDED = 6
    const val METHOD_NOT_FOUND = 7
    const val SUSPENDED_APPLICATION = 11
    const val INVALID_ACCESS_TOKEN = 12
    const val INSUFFICIENT_SCOPE = 13
    const val DUPLICATE_VALUE = 23
}

internal fun httpCatalogError(status: Int, jamendoCode: Int?): CatalogError = when (status) {
    HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> CatalogError.Unauthorized
    HTTP_NOT_FOUND -> CatalogError.NotFound
    HTTP_CONFLICT -> CatalogError.Conflict
    HTTP_TOO_MANY_REQUESTS -> CatalogError.RateLimited
    in HTTP_INTERNAL_ERROR..HTTP_LAST_SERVER_ERROR -> CatalogError.Server
    else -> jamendoCode?.let(::jamendoCatalogError) ?: CatalogError.Unknown
}

internal fun jamendoCatalogError(code: Int): CatalogError = when (code) {
    JamendoCode.INVALID_CLIENT_ID,
    JamendoCode.SUSPENDED_APPLICATION,
    JamendoCode.INVALID_ACCESS_TOKEN,
    JamendoCode.INSUFFICIENT_SCOPE -> CatalogError.Unauthorized
    JamendoCode.RATE_LIMIT_EXCEEDED -> CatalogError.RateLimited
    JamendoCode.METHOD_NOT_FOUND -> CatalogError.NotFound
    JamendoCode.DUPLICATE_VALUE -> CatalogError.Conflict
    else -> CatalogError.Unknown
}
