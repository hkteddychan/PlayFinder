package com.playfinder.app.ui

/**
 * Deep-link contract between notifications and MainActivity.
 *
 * Kept Android-free (plain string extras) so parsing can be unit tested on
 * the JVM. AlertNotifier writes these extras; MainActivity reads them.
 */
object DeepLinkContract {
    const val EXTRA_TAB = "com.playfinder.app.extra.TAB"
    const val EXTRA_VENUE = "com.playfinder.app.extra.VENUE"
    const val EXTRA_SPORT = "com.playfinder.app.extra.SPORT"

    const val TAB_HOME = "home"
    const val TAB_ACTIVITIES = "activities"
    const val TAB_ALERTS = "alerts"
    const val TAB_SETTINGS = "settings"

    val TABS = setOf(TAB_HOME, TAB_ACTIVITIES, TAB_ALERTS, TAB_SETTINGS)

    /** Venue/sport extras longer than this are treated as corrupt and dropped. */
    const val MAX_EXTRA_LENGTH = 100
}

data class DeepLinkTarget(
    val tab: String,
    val venue: String? = null,
    val sport: String? = null
)

object DeepLinkParser {

    /**
     * Parses notification extras into a navigation target, or null when the
     * extras do not describe a known tab (the caller then just opens the app
     * normally). A venue that no longer exists is not an error here: the home
     * screen applies it as a search query and shows its empty state with a
     * clear-filters action.
     */
    fun parse(extras: Map<String, String?>): DeepLinkTarget? {
        val tab = extras[DeepLinkContract.EXTRA_TAB]?.trim()?.lowercase()
            ?: return null
        if (tab !in DeepLinkContract.TABS) return null
        return DeepLinkTarget(
            tab = tab,
            venue = clean(extras[DeepLinkContract.EXTRA_VENUE]),
            sport = clean(extras[DeepLinkContract.EXTRA_SPORT])?.lowercase()
        )
    }

    private fun clean(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() && it.length <= DeepLinkContract.MAX_EXTRA_LENGTH }
}
