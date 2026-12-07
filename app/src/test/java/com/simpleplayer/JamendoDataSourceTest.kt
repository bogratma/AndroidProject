package com.simpleplayer

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JamendoDataSourceTest {
    @Test
    fun requestsTracksAndMapsResponse() = withServer { server ->
        server.enqueue(json(page("42", "Night Jazz", total = 1)))

        val result = source(server).search("night jazz", ascending = true, offset = 0)
        assertEquals(Track(42, "Night Jazz", "Artist"), result.tracks.single())
        assertNull(result.nextOffset)

        val request = server.takeRequest(1, TimeUnit.SECONDS)!!
        assertEquals("GET", request.method)
        assertEquals("/v3.0/tracks/", request.requestUrl!!.encodedPath)
        assertEquals("night", request.requestUrl!!.queryParameter("namesearch"))
        assertEquals("name_asc+id_asc", request.requestUrl!!.queryParameter("order"))
        assertEquals("20", request.requestUrl!!.queryParameter("limit"))
        assertEquals("0", request.requestUrl!!.queryParameter("offset"))
        assertEquals("true", request.requestUrl!!.queryParameter("fullcount"))
        assertEquals("json", request.requestUrl!!.queryParameter("format"))
        assertEquals("test-client", request.requestUrl!!.queryParameter("client_id"))
        assertEquals("application/json", request.getHeader("Accept"))
        assertEquals("Bearer test-token", request.getHeader("Authorization"))
    }

    @Test
    fun mapsRequiredHttpErrorsAndHonorsRetryAfter() = withServer { server ->
        val source = source(server)
        val cases = mapOf(
            401 to CatalogError.Unauthorized,
            404 to CatalogError.NotFound,
            409 to CatalogError.Conflict,
            429 to CatalogError.RateLimited,
            500 to CatalogError.Server
        )
        for ((status, expected) in cases) {
            server.enqueue(
                json("""{"headers":{"code":1,"error_message":"internal details"}}""", status)
                    .addHeader("Retry-After", "5")
            )
            val started = System.currentTimeMillis()
            val failure = failure { source.search("", true, 0) }
            assertEquals(expected, failure.error)
            if (status == 429) assertTrue(failure.retryAtMillis >= started + 5_000)
        }
        assertEquals(5, server.requestCount)
    }

    @Test
    fun handlesJamendoBodyErrorsAndUnknownHttpStatus() = withServer { server ->
        val source = source(server)
        server.enqueue(json("""{"headers":{"code":5}}"""))
        server.enqueue(json("""{"headers":{"code":23}}""", 418))
        server.enqueue(MockResponse().setResponseCode(418).setBody("<html>unexpected</html>"))
        assertEquals(CatalogError.Unauthorized, failure { source.search("", true, 0) }.error)
        assertEquals(CatalogError.Conflict, failure { source.search("", true, 0) }.error)
        assertEquals(CatalogError.Unknown, failure { source.search("", true, 0) }.error)
    }

    @Test
    fun handlesInvalidJsonAndInvalidTrackPayload() = withServer { server ->
        val source = source(server)
        server.enqueue(json("{"))
        server.enqueue(json(page("invalid", "Track")))
        assertEquals(CatalogError.InvalidData, failure { source.search("", true, 0) }.error)
        assertEquals(CatalogError.InvalidData, failure { source.search("", true, 0) }.error)
    }

    @Test
    fun handlesTimeout() = withServer { server ->
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val source = source(server, timeoutMillis = 250)
        assertEquals(CatalogError.Timeout, failure { source.search("", true, 0) }.error)
    }

    @Test
    fun retriesTemporaryGetOnlyOnce() = withServer { server ->
        val source = source(server)
        server.enqueue(json("{}", 503))
        server.enqueue(json(page("42", "Recovered", total = 1)))
        assertEquals("Recovered", source.search("", true, 0).tracks.single().title)
        assertEquals(2, server.requestCount)

        server.enqueue(json("{}", 503))
        server.enqueue(json("{}", 503))
        assertEquals(CatalogError.Server, failure { source.search("", true, 0) }.error)
        assertEquals(4, server.requestCount)
    }

    @Test
    fun cancellationClosesAnInProgressRequest() = withServer { server ->
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val source = source(server)
        val job = async { source.search("jazz", true, 0) }
        assertEquals("GET", withContext(Dispatchers.IO) {
            server.takeRequest(2, TimeUnit.SECONDS)?.method
        })
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun loadsNextPageWithSameQueryAndSort() = withServer { server ->
        val source = source(server)
        server.enqueue(json(page("12", "Rock Second", total = 2)))
        server.enqueue(json(page("11", "Rock First", total = 2)))

        val first = source.search("rock", false, offset = 0, limit = 1)
        assertEquals(1, first.nextOffset)
        val next = source.search("rock", false, offset = first.nextOffset!!, limit = 1)
        assertEquals(11, next.tracks.single().id)
        assertNull(next.nextOffset)

        val requests = List(2) { server.takeRequest(1, TimeUnit.SECONDS)!!.requestUrl!! }
        assertEquals(listOf("0", "1"), requests.map { it.queryParameter("offset") })
        requests.forEach {
            assertEquals("rock", it.queryParameter("namesearch"))
            assertEquals("name_desc+id_asc", it.queryParameter("order"))
        }
    }

    @Test
    fun skipsCandidatePagesWithoutTheFullTitlePhrase() = withServer { server ->
        val source = source(server)
        server.enqueue(json(page("10", "Pumped Up", total = 2)))
        server.enqueue(json(page("11", "PUMPED UP KICKS (Cover)", total = 2)))

        val result = source.search("pumped up kicks", ascending = true, offset = 0, limit = 1)

        assertEquals(listOf(11), result.tracks.map(Track::id))
        assertNull(result.nextOffset)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun returnsAnEmptyPageWhenAllCandidatesAreExhausted() = withServer { server ->
        val source = source(server)
        server.enqueue(json(page("10", "Pumped Up", total = 2)))
        server.enqueue(json(page("11", "Kicks", total = 2)))

        val result = source.search("pumped up kicks", ascending = true, offset = 0, limit = 1)

        assertTrue(result.tracks.isEmpty())
        assertNull(result.nextOffset)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun loadsTrackByIdAndReportsAnEmptyLookup() = withServer { server ->
        val source = source(server)
        server.enqueue(json(page("42", "Track")))
        server.enqueue(json("""{"headers":{"code":0},"results":[]}"""))
        assertEquals(42, source.track(42).id)
        assertEquals("42", server.takeRequest(1, TimeUnit.SECONDS)!!.requestUrl!!.queryParameter("id"))
        assertEquals(CatalogError.NotFound, failure { source.track(43) }.error)
    }

    private fun withServer(block: suspend kotlinx.coroutines.CoroutineScope.(MockWebServer) -> Unit) {
        MockWebServer().use { server ->
            server.start()
            runBlocking { block(server) }
        }
    }

    private fun source(server: MockWebServer, timeoutMillis: Long = 2_000) =
        JamendoDataSource.create(server.url("/v3.0/").toString(), "test-client", { "test-token" }, timeoutMillis)

    private suspend fun failure(block: suspend () -> Any): CatalogException {
        try {
            block()
        } catch (error: CatalogException) {
            return error
        }
        throw AssertionError("Expected a catalog error")
    }

    private fun json(body: String, status: Int = 200) = MockResponse()
        .setResponseCode(status)
        .addHeader("Content-Type", "application/json")
        .setBody(body)

    private fun page(id: String, title: String, total: Int = 1) =
        """{"headers":{"code":0,"results_fullcount":$total},"results":[{"id":"$id","name":"$title","artist_name":"Artist"}]}"""
}
