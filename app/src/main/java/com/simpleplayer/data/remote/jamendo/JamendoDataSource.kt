package com.simpleplayer.data.remote.jamendo

import com.simpleplayer.data.model.Track
import com.simpleplayer.data.remote.CatalogError
import com.simpleplayer.data.remote.CatalogException
import com.simpleplayer.data.remote.CatalogRemote
import com.simpleplayer.data.remote.TrackPage
import com.simpleplayer.data.remote.jamendo.dto.JamendoResponse
import com.simpleplayer.data.remote.jamendo.dto.JamendoTrack
import java.io.IOException
import java.io.InterruptedIOException
import java.net.HttpURLConnection.HTTP_BAD_GATEWAY
import java.net.HttpURLConnection.HTTP_GATEWAY_TIMEOUT
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

private const val RETRY_AFTER = "Retry-After"
private const val RETRY_DELAY_MILLIS = 250L
private const val DEFAULT_RATE_LIMIT_WAIT_MILLIS = 30_000L
private const val MAX_ERROR_BODY_BYTES = 8_192L

internal class JamendoDataSource private constructor(private val api: JamendoApi) : CatalogRemote {
    override suspend fun search(query: String, ascending: Boolean, offset: Int, limit: Int): TrackPage {
        val phrase = query.trim()
        val titleQuery = phrase.split(' ').maxByOrNull(String::length)?.takeIf(String::isNotEmpty)
        val order = if (ascending) "name_asc+id_asc" else "name_desc+id_asc"
        var nextOffset: Int? = offset
        var total: Int? = null

        while (nextOffset != null) {
            val currentOffset = nextOffset
            val response = read {
                api.tracks(
                    titleQuery = titleQuery,
                    order = order,
                    limit = limit,
                    offset = currentOffset,
                    fullCount = true.takeIf { currentOffset == 0 }
                )
            }
            val rows = response.results ?: throw CatalogException(CatalogError.InvalidData)
            total = response.headers.total ?: total
            val followingOffset = currentOffset + rows.size
            val hasMore = rows.isNotEmpty() &&
                (total?.let { followingOffset < it } ?: (rows.size == limit))
            nextOffset = followingOffset.takeIf { hasMore }

            val matches = rows.filter { it.name.contains(phrase, ignoreCase = true) }
            if (matches.isNotEmpty()) {
                return TrackPage(matches.map(JamendoTrack::toTrack), nextOffset)
            }
        }

        return TrackPage(emptyList(), nextOffset = null)
    }

    override suspend fun track(id: Int): Track = read {
        api.tracks(titleQuery = null, order = null, limit = 1, offset = null, id = id)
    }.let { response ->
        val rows = response.results ?: throw CatalogException(CatalogError.InvalidData)
        rows.map(JamendoTrack::toTrack).firstOrNull { it.id == id }
            ?: throw CatalogException(CatalogError.NotFound)
    }

    private suspend fun read(request: suspend () -> Response<JamendoResponse>): JamendoResponse {
        val response = try {
            val first = request()
            if (first.code() in retryableStatuses && first.headers()[RETRY_AFTER] == null) {
                first.errorBody()?.close()
                delay(RETRY_DELAY_MILLIS)
                request()
            } else {
                first
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            currentCoroutineContext().ensureActive()
            val timeout = error is SocketTimeoutException ||
                (error is InterruptedIOException && error.message == "timeout")
            throw CatalogException(if (timeout) CatalogError.Timeout else CatalogError.Connection)
        } catch (_: SerializationException) {
            currentCoroutineContext().ensureActive()
            throw CatalogException(CatalogError.InvalidData)
        }

        val retryAfter = response.headers()[RETRY_AFTER]
        if (!response.isSuccessful) {
            val error = httpCatalogError(response.code(), readJamendoErrorCode(response.errorBody()))
            throw CatalogException(error, retryAt(error, retryAfter))
        }

        val body = response.body() ?: throw CatalogException(CatalogError.InvalidData)
        if (body.headers.code != JamendoCode.SUCCESS) {
            val error = jamendoCatalogError(body.headers.code)
            throw CatalogException(error, retryAt(error, retryAfter))
        }
        return body
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val retryableStatuses = setOf(HTTP_BAD_GATEWAY, HTTP_UNAVAILABLE, HTTP_GATEWAY_TIMEOUT)

        fun create(
            baseUrl: String = "https://api.jamendo.com/v3.0/",
            clientId: String,
            bearerToken: () -> String? = { null },
            timeoutMillis: Long = 10_000
        ): JamendoDataSource {
            val base = baseUrl.toHttpUrl()
            val client = OkHttpClient.Builder()
                .retryOnConnectionFailure(false)
                .followRedirects(false)
                .callTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
                .connectTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
                .addInterceptor(JamendoAuthInterceptor(base, clientId, bearerToken))
                .build()
            val api = Retrofit.Builder()
                .baseUrl(base)
                .client(client)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(JamendoApi::class.java)
            return JamendoDataSource(api)
        }

        private fun readJamendoErrorCode(body: ResponseBody?): Int? {
            return try {
                body?.use {
                    val source = it.source()
                    if (source.request(MAX_ERROR_BODY_BYTES + 1)) return null
                    json.decodeFromString<JamendoResponse>(source.readUtf8()).headers.code
                        .takeIf { code -> code != JamendoCode.SUCCESS }
                }
            } catch (_: IOException) {
                null
            } catch (_: SerializationException) {
                null
            }
        }

        private fun retryAt(error: CatalogError, header: String?): Long {
            if (error != CatalogError.RateLimited) return 0
            val now = System.currentTimeMillis()
            val seconds = header?.trim()?.toLongOrNull()
            if (seconds != null && seconds >= 0) {
                return now + seconds.coerceAtMost((Long.MAX_VALUE - now) / 1_000) * 1_000
            }
            val date = header?.let {
                runCatching {
                    SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
                        isLenient = false
                    }.parse(it)?.time
                }.getOrNull()
            }
            return date?.coerceAtLeast(now) ?: now + DEFAULT_RATE_LIMIT_WAIT_MILLIS
        }
    }
}
