package com.playfinder.app.core

import com.playfinder.app.data.local.entity.SlotEntity

/**
 * Detects "release" events: sessions whose available court count went up
 * compared with the previous snapshot.
 *
 * Pure logic, so it can be unit tested without a database.
 *
 * Idempotency rules:
 * - Session identity ignores surrounding whitespace and letter case, so a
 *   feed that changes "HK Park" to "hk park " does not look like a brand
 *   new session.
 * - Duplicate rows for the same session inside one snapshot collapse to a
 *   single row (the highest availability wins), so one release can never
 *   produce two events.
 *
 * Cold start: [detect] with an empty [previous] list reports nothing, so
 * the first snapshot only establishes a baseline and never bombards the
 * user with every existing session. Callers that know a baseline already
 * exists (even if that baseline snapshot was legitimately empty) should
 * use [detectWithBaseline] so genuinely new sessions are not missed.
 */
object ReleaseDetector {

    fun key(s: SlotEntity): String = listOf(
        s.venue, s.facility, s.location, s.date, s.startTime
    ).joinToString("|") { it.trim().lowercase() }

    fun detect(previous: List<SlotEntity>, current: List<SlotEntity>): List<SlotEntity> {
        // No baseline yet: everything would look like a release.
        if (previous.isEmpty()) return emptyList()
        return detectWithBaseline(previous, current)
    }

    /** Like [detect], but an empty [previous] is a real empty baseline. */
    fun detectWithBaseline(
        previous: List<SlotEntity>,
        current: List<SlotEntity>
    ): List<SlotEntity> {
        val before = collapse(previous)
        return collapse(current).values
            .filter { it.available > (before[key(it)]?.available ?: 0) }
    }

    /** One row per session key, keeping the highest availability seen. */
    private fun collapse(rows: List<SlotEntity>): Map<String, SlotEntity> {
        val byKey = LinkedHashMap<String, SlotEntity>()
        for (row in rows) {
            val k = key(row)
            val existing = byKey[k]
            if (existing == null || row.available > existing.available) {
                byKey[k] = row
            }
        }
        return byKey
    }
}
