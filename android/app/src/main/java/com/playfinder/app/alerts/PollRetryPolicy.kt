package com.playfinder.app.alerts

import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException

/**
 * Decides whether a failed poll is worth a WorkManager retry.
 *
 * Transient upstream trouble must retry instead of being marked as a
 * permanent failure: timeouts and DNS/socket errors ([IOException]),
 * HTTP errors including 429 and 5xx ([HttpException]), and malformed
 * JSON payloads ([JsonDataException] / [JsonEncodingException]).
 * Cancellation is never retryable here; it must propagate so WorkManager
 * can stop the worker cleanly.
 */
object PollRetryPolicy {

    const val MAX_ATTEMPTS = 3

    fun isRetryable(error: Throwable): Boolean = when (error) {
        is CancellationException -> false
        is IOException -> true
        is HttpException -> true
        is JsonDataException -> true
        is JsonEncodingException -> true
        // Legacy repository failures surfaced as IllegalStateException
        // (HTTP status / empty body) before typed exceptions existed.
        is IllegalStateException -> true
        else -> false
    }

    /**
     * A permanently offline device must not turn into an endless retry
     * loop; WorkManager's backoff would replace the 15-minute cadence.
     */
    fun shouldRetry(hadRetryableFailure: Boolean, runAttemptCount: Int): Boolean =
        hadRetryableFailure && runAttemptCount < MAX_ATTEMPTS
}
