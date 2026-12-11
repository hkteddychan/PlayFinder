package com.playfinder.app.ui

/**
 * Pure share/copy summary formatting. Kept Android-free so it can be unit
 * tested on the JVM and reused by both the venue cards and activity cards.
 */
object ShareText {

    const val PLAYFINDER_URL = "https://hkteddychan.github.io/PlayFinder/"

    fun slotSummary(
        sportLabel: String,
        venue: String,
        district: String,
        facility: String,
        location: String,
        date: String,
        startTime: String,
        endTime: String,
        available: Int
    ): String {
        val title = listOf(sportLabel.trim(), venue.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
        val place = listOf(district, facility, location)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
        val availability = if (available > 0) "餘 $available 位" else "已滿"
        val detail = listOf(
            "$date $startTime–$endTime",
            availability
        ).joinToString(" · ")
        return listOf(title, place, detail, PLAYFINDER_URL)
            .filter { it.isNotBlank() }
            .joinToString("\n")
    }

    fun activitySummary(
        name: String,
        type: String,
        district: String,
        venue: String,
        startDate: String,
        startTime: String,
        endTime: String,
        placesLeft: Int,
        quota: Int,
        url: String
    ): String {
        val meta = listOf(type, district)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
        val availability = when {
            placesLeft <= 0 -> "已滿"
            quota > 0 -> "餘 $placesLeft/$quota 位"
            else -> "餘 $placesLeft 位"
        }
        val detail = listOf(
            "$startDate $startTime–$endTime",
            availability
        ).joinToString(" · ")
        val link = url.trim().ifBlank { PLAYFINDER_URL }
        return listOf(name.trim(), meta, venue.trim(), detail, link)
            .filter { it.isNotBlank() }
            .joinToString("\n")
    }
}
