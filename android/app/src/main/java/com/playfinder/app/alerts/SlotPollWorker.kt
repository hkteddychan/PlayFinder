package com.playfinder.app.alerts

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.playfinder.app.core.FilterEngine
import com.playfinder.app.data.PlayFinderRepository
import com.playfinder.app.data.local.entity.ReleaseEventEntity
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalTime

/**
 * Refreshes the LCSD open-data snapshot every 15 minutes while a push grant is
 * active, and posts a notification for every session whose availability went
 * up since the previous snapshot.
 *
 * The release detection lives in the repository (it compares the snapshot
 * before and after the fetch), so a session is announced exactly once even
 * when the user-facing screen refreshed the cache first.
 */
@HiltWorker
class SlotPollWorker @AssistedInject constructor(
    @Assisted ctx: Context,
    @Assisted params: WorkerParameters,
    private val repo: PlayFinderRepository
) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val wl = try {
            WatchlistStore.observe(applicationContext).first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Unreadable preferences (for example a corrupted DataStore)
            // must not crash the worker or stop future polling.
            android.util.Log.w("SlotPollWorker", "watchlist unreadable", e)
            return if (PollRetryPolicy.shouldRetry(true, runAttemptCount)) {
                Result.retry()
            } else {
                Result.success()
            }
        }

        // Grant expired: stop polling instead of running forever.
        if (!wl.pushActive()) {
            WorkManager.getInstance(applicationContext).cancelUniqueWork(WatchlistStore.WORK_NAME)
            return Result.success()
        }

        val sports = wl.sports
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()
            .ifEmpty { setOf("badminton") }
        var retryableFailure = false

        for (sport in sports) {
            try {
                // The poll also refreshes the offline cache, so the app shows
                // fresh rows even when nobody opens a screen.
                repo.fetchAndCache(sport)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Timeouts, DNS failures, HTTP 429/5xx and malformed JSON
                // are transient upstream trouble: retry with backoff
                // instead of letting WorkManager mark the poll as failed
                // and stop the cadence.
                android.util.Log.w("SlotPollWorker", "poll failed for $sport", e)
                if (PollRetryPolicy.isRetryable(e)) retryableFailure = true
            }
        }

        // Housekeeping: an event nobody matched is dropped after a day so the
        // table cannot grow without bound.
        runCatching { repo.pruneReleaseEvents(EVENT_TTL_MS) }
            .onFailure { android.util.Log.w("SlotPollWorker", "prune failed", it) }

        val events = runCatching { repo.pendingReleaseEvents(MAX_CANDIDATES) }
            .getOrElse {
                android.util.Log.w("SlotPollWorker", "pending events unreadable", it)
                emptyList()
            }
            .filter { matches(wl, it) }
            .take(MAX_NOTIFICATIONS)

        // During quiet hours the events stay pending, so the alert is still
        // delivered once the quiet window closes.
        if (events.isNotEmpty() && !(wl.quietHoursEnabled && inQuietWindow(wl))) {
            val delivered = mutableListOf<String>()
            val dropped = mutableListOf<String>()
            for (e in events) {
                val current = repo.currentAvailability(e)
                when {
                    current == null || current <= 0 ->
                        // The session was booked again before the notification
                        // went out: drop it instead of announcing a full court.
                        dropped += e.id
                    AlertNotifier.notifyRelease(
                        applicationContext,
                        // Stable per-session id: two different sessions must not
                        // overwrite each other's notification.
                        e.id.hashCode(),
                        "放場通知 · ${sportLabel(e.sport)}",
                        "${e.venue} ${e.date} ${e.startTime}-${e.endTime} · 餘 $current 位",
                        venue = e.venue,
                        sport = e.sport
                    ) -> delivered += e.id
                    else -> {
                        // The notification could not be posted (no permission):
                        // keep the event so it can be delivered later.
                    }
                }
            }
            runCatching { repo.clearReleaseEvents(delivered + dropped) }
                .onFailure { android.util.Log.w("SlotPollWorker", "clear events failed", it) }
        }

        return if (PollRetryPolicy.shouldRetry(retryableFailure, runAttemptCount)) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    private fun matches(wl: Watchlist, e: ReleaseEventEntity): Boolean {
        fun Set<String>.containsLoose(value: String): Boolean =
            any { it.trim().equals(value.trim(), ignoreCase = true) }
        if (wl.sports.isNotEmpty() && !wl.sports.containsLoose(e.sport)) return false
        if (wl.districts.isNotEmpty() && !wl.districts.containsLoose(e.district)) return false
        if (wl.venues.isNotEmpty() && !wl.venues.containsLoose(e.venue)) return false

        if (wl.weekdays.isNotEmpty()) {
            val date = runCatching { LocalDate.parse(e.date) }.getOrNull() ?: return false
            if (date.dayOfWeek.value !in wl.weekdays) return false
        }

        val minute = FilterEngine.minuteOf(e.startTime)
        // inWindow also handles watchlist windows that wrap past midnight.
        return FilterEngine.inWindow(minute, wl.fromMinute, wl.toMinute)
    }

    private fun inQuietWindow(wl: Watchlist): Boolean {
        val now = LocalTime.now()
        val current = now.hour * 60 + now.minute
        val start = wl.quietStartMinute
        val end = wl.quietEndMinute
        return if (start <= end) {
            current in start until end
        } else {
            // Window wraps past midnight.
            current >= start || current < end
        }
    }

    private fun sportLabel(sport: String) = when (sport) {
        "badminton" -> "羽毛球"
        "basketball" -> "籃球"
        "volleyball" -> "排球"
        "tennis" -> "網球"
        "turf-soccer-pitch" -> "足球場"
        else -> sport
    }

    private companion object {
        /** How many pending events are inspected per poll before filtering. */
        const val MAX_CANDIDATES = 200

        /** How many notifications one poll may post. */
        const val MAX_NOTIFICATIONS = 20

        /** Unmatched events are dropped after this long. */
        const val EVENT_TTL_MS = 24L * 3600 * 1000
    }
}
