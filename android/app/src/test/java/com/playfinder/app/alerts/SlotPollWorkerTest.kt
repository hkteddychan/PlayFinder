package com.playfinder.app.alerts

import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import kotlinx.coroutines.CancellationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class SlotPollWorkerTest {

    private fun httpError(code: Int): HttpException =
        HttpException(
            Response.error<Any>(code, "{}".toResponseBody("application/json".toMediaType()))
        )

    @Test
    fun `timeouts and dns failures are retryable`() {
        assertTrue(PollRetryPolicy.isRetryable(SocketTimeoutException("timeout")))
        assertTrue(PollRetryPolicy.isRetryable(UnknownHostException("dns")))
        assertTrue(PollRetryPolicy.isRetryable(IOException("offline")))
    }

    @Test
    fun `http errors including 429 and 5xx are retryable`() {
        assertTrue(PollRetryPolicy.isRetryable(httpError(429)))
        assertTrue(PollRetryPolicy.isRetryable(httpError(500)))
        assertTrue(PollRetryPolicy.isRetryable(httpError(503)))
        assertTrue(PollRetryPolicy.isRetryable(httpError(404)))
    }

    @Test
    fun `malformed json is retryable`() {
        assertTrue(PollRetryPolicy.isRetryable(JsonDataException("bad field")))
        assertTrue(PollRetryPolicy.isRetryable(JsonEncodingException("bad json")))
    }

    @Test
    fun `cancellation and programming errors are not retryable`() {
        assertFalse(PollRetryPolicy.isRetryable(CancellationException()))
        assertFalse(PollRetryPolicy.isRetryable(IllegalArgumentException("bug")))
        assertFalse(PollRetryPolicy.isRetryable(NullPointerException()))
    }

    @Test
    fun `retry stops after max attempts`() {
        assertTrue(PollRetryPolicy.shouldRetry(true, 0))
        assertTrue(PollRetryPolicy.shouldRetry(true, PollRetryPolicy.MAX_ATTEMPTS - 1))
        assertFalse(PollRetryPolicy.shouldRetry(true, PollRetryPolicy.MAX_ATTEMPTS))
        assertFalse(PollRetryPolicy.shouldRetry(false, 0))
    }
}
