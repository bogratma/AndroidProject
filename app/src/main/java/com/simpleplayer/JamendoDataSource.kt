package com.simpleplayer

import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Query

enum class CatalogError {
    Configuration, Unauthorized, NotFound, Conflict, RateLimited, Server, Timeout, InvalidData, Connection, Unknown
}

internal class CatalogException(
    val error: CatalogError,
    val retryAtMillis: Long = 0
) : Exception()

internal data class TrackPage(val tracks: List<Track>, val nextOffset: Int?)

@Serializable
internal data class JamendoResponse(val headers: JamendoHeaders, val results: List<JamendoTrack>? = null)

@Serializable
internal data class JamendoHeaders(val code: Int, @SerialName("results_fullcount") val total: Int? = null)

@Serializable
internal data class JamendoTrack(
    val id: String,
    val name: String,
    @SerialName("artist_name") val artist: String
)

internal fun JamendoTrack.toTrack(): Track {
    val trackId = id.toIntOrNull()?.takeIf { it > 0 } ?: throw CatalogException(CatalogError.InvalidData)
    if (name.isBlank() || artist.isBlank()) throw CatalogException(CatalogError.InvalidData)
    return Track(trackId, name, artist)
}

internal interface JamendoApi {
    @Headers("Accept: application/json")
    @GET("tracks/?format=json")
    suspend fun tracks(
        @Query("namesearch") titleQuery: String?,
        @Query("order") order: String?,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int?,
        @Query("id") id: Int? = null,
        @Query("fullcount") fullCount: Boolean? = null
    ): Response<JamendoResponse>
}

internal interface CatalogRemote {
    suspend fun search(query: String, ascending: Boolean, offset: Int, limit: Int = 20): TrackPage
    suspend fun track(id: Int): Track
}

internal class JamendoDataSource private constructor(private val api: JamendoApi) : CatalogRemote {
    override suspend fun search(query: String, ascending: Boolean, offset: Int, limit: Int): TrackPage {
        val phrase = query.trim()
        val titleQuery = phrase.split(' ').maxByOrNull(String::length)?.takeIf(String::isNotEmpty)
        val order = if (ascending) "name_asc+id_asc" else "name_desc+id_asc"
        var nextOffset = offset
        var total: Int? = null
        while (true) {
            val response = read {
                api.tracks(
                    titleQuery = titleQuery,
                    order = order,
                    limit = limit,
                    offset = nextOffset,
                    fullCount = true.takeIf { nextOffset == 0 }
                )
            }
            val rows = response.results ?: throw CatalogException(CatalogError.InvalidData)
            total = response.headers.total ?: total
            nextOffset += rows.size
            val hasMore = rows.isNotEmpty() && (total?.let { nextOffset < it } ?: (rows.size == limit))
            val tracks = rows.filter { it.name.contains(phrase, ignoreCase = true) }.map(JamendoTrack::toTrack)
            if (tracks.isNotEmpty() || !hasMore) {
                return TrackPage(tracks, nextOffset.takeIf { hasMore })
            }
        }
    }

    override suspend fun track(id: Int): Track = read { api.tracks(null, null, 1, null, id) }
        .let { response ->
            val rows = response.results ?: throw CatalogException(CatalogError.InvalidData)
            rows.map(JamendoTrack::toTrack).firstOrNull { it.id == id }
                ?: throw CatalogException(CatalogError.NotFound)
        }

    private suspend fun read(request: suspend () -> Response<JamendoResponse>): JamendoResponse {
        val response = try {
            val first = request()
            if (first.code() in setOf(502, 503, 504) && first.headers()["Retry-After"] == null) {
                first.errorBody()?.close()
                delay(250)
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

        if (!response.isSuccessful) {
            val code = readJamendoErrorCode(response.errorBody())
            val status = response.code()
            val error = when (status) {
                401, 403 -> CatalogError.Unauthorized
                404 -> CatalogError.NotFound
                409 -> CatalogError.Conflict
                429 -> CatalogError.RateLimited
                in 500..599 -> CatalogError.Server
                else -> code?.let(::jamendoError) ?: CatalogError.Unknown
            }
            throw CatalogException(error, retryAt(error, response.headers()["Retry-After"]))
        }

        val body = response.body() ?: throw CatalogException(CatalogError.InvalidData)
        if (body.headers.code != 0) {
            val error = jamendoError(body.headers.code)
            throw CatalogException(error, retryAt(error, response.headers()["Retry-After"]))
        }
        return body
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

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
                .addInterceptor { chain ->
                    val request = chain.request()
                    if (request.url.host != base.host || request.url.port != base.port ||
                        request.url.scheme != base.scheme
                    ) {
                        return@addInterceptor chain.proceed(request)
                    }
                    val url = request.url.newBuilder().addQueryParameter("client_id", clientId).build()
                    val authorized = request.newBuilder().url(url)
                    bearerToken()?.takeIf(String::isNotBlank)?.let {
                        authorized.header("Authorization", "Bearer $it")
                    }
                    chain.proceed(authorized.build())
                }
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
                    if (source.request(8_193)) return null
                    json.decodeFromString<JamendoResponse>(source.readUtf8()).headers.code.takeIf { code -> code != 0 }
                }
            } catch (_: IOException) {
                null
            } catch (_: SerializationException) {
                null
            }
        }

        private fun jamendoError(code: Int): CatalogError = when (code) {
            5, 11, 12, 13 -> CatalogError.Unauthorized
            6 -> CatalogError.RateLimited
            7 -> CatalogError.NotFound
            23 -> CatalogError.Conflict
            else -> CatalogError.Unknown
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
            return date?.coerceAtLeast(now) ?: now + 30_000
        }
    }
}
