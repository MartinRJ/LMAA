package de.lmaa.app

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RapidApiTranscriptProviderTest {
    @Test
    fun defaultProfileRendersPlaceholdersAndReturnsBodyUnchanged() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val raw = """{"content":[{"text":"Synthetic\\nraw","offset":1500}]}"""
            server.enqueue(jsonResponse(raw))
            var recordedStatus: Pair<Boolean, String>? = null
            val provider = RapidApiTranscriptProvider(
                apiKey = "rapidapi-synthetic-not-real",
                endpoint = server.url("/youtube/transcript"),
                onRequestFinished = { success, status -> recordedStatus = success to status },
            )

            val result = provider.fetch("ABCDEFGHIJK", listOf("de"))
                as TranscriptFetchResult.Success

            assertEquals(raw, result.document.rawContent)
            assertTrue(result.document.segments.isEmpty())
            assertEquals("rapidapi:youtube-transcripts", result.document.provider)
            val request = server.takeRequest()
            assertEquals("rapidapi-synthetic-not-real", request.headers["X-RapidAPI-Key"])
            assertEquals("youtube-transcripts.p.rapidapi.com", request.headers["X-RapidAPI-Host"])
            assertEquals("ABCDEFGHIJK", request.url.queryParameter("videoId"))
            assertEquals("https://www.youtube.com/watch?v=ABCDEFGHIJK", request.url.queryParameter("url"))
            assertEquals("de", request.url.queryParameter("lang"))
            assertEquals(true to "SUCCESS", recordedStatus)
        } finally {
            server.close()
        }
    }

    @Test
    fun configuredPostBodyAndSuccessStatusAreSupported() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(jsonResponse("{\"ok\":true}", code = 201))
            val profile = RapidApiProfile.DEFAULT.copy(
                method = RapidApiHttpMethod.POST,
                queryParameters = emptyList(),
                headers = RapidApiProfile.DEFAULT.headers +
                    RapidApiTemplateEntry("Content-Type", "application/json; charset=utf-8"),
                bodyTemplate = "{\"video\":\"{{video_id}}\",\"language\":\"{{language}}\"}",
                successStatusCodes = "201",
            )
            val result = RapidApiTranscriptProvider(
                apiKey = "rapidapi-synthetic-not-real",
                profile = profile,
                endpoint = server.url("/transcribe"),
            ).fetch("ABCDEFGHIJK", listOf("en"))

            assertTrue(result is TranscriptFetchResult.Success)
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("{\"video\":\"ABCDEFGHIJK\",\"language\":\"en\"}", request.body?.utf8())
        } finally {
            server.close()
        }
    }

    @Test
    fun quotaHttpContentTypeEmptyAndLimitFailuresAreCountedExactlyOnce() = runBlocking {
        val cases = listOf(
            Triple(
                MockResponse.Builder().code(429).build(),
                RapidApiProfile.DEFAULT,
                "RAPIDAPI_QUOTA_EXCEEDED",
            ),
            Triple(
                MockResponse.Builder().code(503).build(),
                RapidApiProfile.DEFAULT,
                "RAPIDAPI_HTTP_503",
            ),
            Triple(
                MockResponse.Builder().code(200).addHeader("Content-Type", "text/html")
                    .body("x").build(),
                RapidApiProfile.DEFAULT,
                "RAPIDAPI_CONTENT_TYPE_NOT_ALLOWED",
            ),
            Triple(jsonResponse(""), RapidApiProfile.DEFAULT, "RAPIDAPI_EMPTY_RESPONSE"),
            Triple(
                jsonResponse("x".repeat(1_025)),
                RapidApiProfile.DEFAULT.copy(maxResponseBytes = 1_024),
                "RAPIDAPI_RESPONSE_TOO_LARGE",
            ),
        )
        cases.forEach { (response, profile, expectedCode) ->
            val server = MockWebServer()
            server.start()
            try {
                server.enqueue(response)
                var callbackCount = 0
                var recordedStatus: Pair<Boolean, String>? = null
                val result = RapidApiTranscriptProvider(
                    apiKey = "rapidapi-synthetic-not-real",
                    profile = profile,
                    endpoint = server.url("/youtube/transcript"),
                    onRequestFinished = { success, status ->
                        callbackCount += 1
                        recordedStatus = success to status
                    },
                ).fetch("ABCDEFGHIJK", listOf("en"))

                assertEquals(expectedCode, (result as TranscriptFetchResult.Failure).code)
                assertEquals(1, server.requestCount)
                assertEquals(1, callbackCount)
                assertEquals(false to expectedCode, recordedStatus)
            } finally {
                server.close()
            }
        }
    }

    @Test
    fun twoSeparateDefaultInstancesSerializeConcurrentFetchesViaSharedRequestMutex() = runBlocking {
        val server = MockWebServer()
        val inFlight = AtomicInteger(0)
        val maxInFlight = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val active = inFlight.incrementAndGet()
                maxInFlight.accumulateAndGet(active, ::maxOf)
                try {
                    Thread.sleep(250L)
                    return jsonResponse("""{"video":"${request.url.queryParameter("videoId")}"}""")
                } finally {
                    inFlight.decrementAndGet()
                }
            }
        }
        server.start()
        try {
            val endpoint = server.url("/youtube/transcript")
            val providerA = RapidApiTranscriptProvider(
                apiKey = "rapidapi-synthetic-not-real",
                endpoint = endpoint,
            )
            val providerB = RapidApiTranscriptProvider(
                apiKey = "rapidapi-synthetic-not-real",
                endpoint = endpoint,
            )

            val results = listOf(
                async(Dispatchers.Default) { providerA.fetch("ABCDEFGHIJK", listOf("de")) },
                async(Dispatchers.Default) { providerB.fetch("LMNOPQRSTUV", listOf("en")) },
            ).awaitAll()

            assertTrue(results.all { it is TranscriptFetchResult.Success })
            assertEquals(2, server.requestCount)
            assertEquals(1, maxInFlight.get())
        } finally {
            server.close()
        }
    }

    @Test
    fun cancelledCoroutineDuringExecuteStillCountsAttemptViaNonCancellable() = runBlocking {
        val server = MockWebServer()
        val requestStarted = CountDownLatch(1)
        val allowResponse = CountDownLatch(1)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requestStarted.countDown()
                allowResponse.await(5, TimeUnit.SECONDS)
                return jsonResponse("""{"ok":true}""")
            }
        }
        server.start()
        try {
            val callbackCount = AtomicInteger(0)
            val recordedStatus = AtomicReference<Pair<Boolean, String>?>(null)
            val provider = RapidApiTranscriptProvider(
                apiKey = "rapidapi-synthetic-not-real",
                endpoint = server.url("/youtube/transcript"),
                onRequestFinished = { success, status ->
                    // Suspends in the caller's coroutine context; fails with CancellationException
                    // unless wrapped in NonCancellable.
                    yield()
                    callbackCount.incrementAndGet()
                    recordedStatus.set(success to status)
                },
            )

            val job = launch(Dispatchers.Default) {
                provider.fetch("ABCDEFGHIJK", listOf("de"))
            }
            assertTrue(requestStarted.await(5, TimeUnit.SECONDS))
            job.cancel("cancelled while HTTP request in flight")
            allowResponse.countDown()
            job.join()

            assertEquals(1, server.requestCount)
            assertEquals(1, callbackCount.get())
            assertEquals(true to "SUCCESS", recordedStatus.get())
        } finally {
            server.close()
        }
    }

    @Test
    fun preCancelledCoroutineDoesNotSendRequestOrCountAttempt() = runBlocking {
        val server = MockWebServer()
        server.enqueue(jsonResponse("""{"ok":true}"""))
        server.start()
        try {
            val callbackCount = AtomicInteger(0)
            val provider = RapidApiTranscriptProvider(
                apiKey = "rapidapi-synthetic-not-real",
                endpoint = server.url("/youtube/transcript"),
                onRequestFinished = { _, _ -> callbackCount.incrementAndGet() },
            )

            var caughtCancellation = false
            val job = launch(Dispatchers.Default) {
                coroutineContext.cancel()
                try {
                    provider.fetch("ABCDEFGHIJK", listOf("de"))
                } catch (_: CancellationException) {
                    caughtCancellation = true
                }
            }
            job.join()

            assertTrue(caughtCancellation)
            assertEquals(0, server.requestCount)
            assertEquals(0, callbackCount.get())
        } finally {
            server.close()
        }
    }

    private fun jsonResponse(body: String, code: Int = 200): MockResponse = MockResponse.Builder()
        .code(code)
        .addHeader("Content-Type", "application/json; charset=utf-8")
        .body(body)
        .build()
}
