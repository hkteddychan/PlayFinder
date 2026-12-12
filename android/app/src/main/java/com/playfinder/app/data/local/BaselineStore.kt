package com.playfinder.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.baselineDataStore by preferencesDataStore(name = "playfinder_baseline")

/**
 * Remembers which sports already have a baseline snapshot.
 *
 * Release detection must stay silent on the very first snapshot (cold
 * start), otherwise every existing session looks like a new release. But
 * a later snapshot that is legitimately empty is a real baseline: the
 * next snapshot's new sessions are genuine releases and must not be
 * missed. An empty slot table alone cannot distinguish the two cases,
 * so the baseline flag is persisted separately.
 */
@Singleton
open class BaselineStore @Inject constructor(
    @ApplicationContext private val ctx: Context
) {
    open suspend fun hasBaseline(sport: String): Boolean =
        ctx.baselineDataStore.data
            .map { it[booleanPreferencesKey("baseline_$sport")] ?: false }
            .first()

    open suspend fun markBaseline(sport: String) {
        ctx.baselineDataStore.edit {
            it[booleanPreferencesKey("baseline_$sport")] = true
        }
    }
}
