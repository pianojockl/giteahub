package org.pianojockl.giteahub.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VisitStat(val count: Int, val lastVisitedAt: Long)

/** Tracks how often each favorite repository was opened (for the dashboard). */
class VisitStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("giteahub_visits", Context.MODE_PRIVATE)
    private val _visits = MutableStateFlow(load())
    val visits: StateFlow<Map<Long, VisitStat>> = _visits.asStateFlow()

    fun record(favoriteId: Long) {
        val current = _visits.value
        val previous = current[favoriteId] ?: VisitStat(0, 0L)
        val updated = current + (favoriteId to VisitStat(previous.count + 1, System.currentTimeMillis()))
        _visits.value = updated
        prefs.edit()
            .putString(KEY_PREFIX + favoriteId, "${previous.count + 1}|${System.currentTimeMillis()}")
            .apply()
    }

    private fun load(): Map<Long, VisitStat> = prefs.all.mapNotNull { (key, value) ->
        if (!key.startsWith(KEY_PREFIX)) return@mapNotNull null
        val id = key.removePrefix(KEY_PREFIX).toLongOrNull() ?: return@mapNotNull null
        val parts = (value as? String)?.split('|') ?: return@mapNotNull null
        val count = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
        VisitStat(count, parts.getOrNull(1)?.toLongOrNull() ?: 0L).let { id to it }
    }.toMap()

    private companion object {
        const val KEY_PREFIX = "v_"
    }
}
