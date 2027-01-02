package org.pianojockl.giteahub.data

import android.content.Context

/** Remembers the last browsed branch/tag per favorite so returning opens the same revision. */
class RefStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("giteahub_refs", Context.MODE_PRIVATE)

    fun refFor(favoriteId: Long): String? =
        prefs.getString(key(favoriteId), null)?.takeIf { it.isNotBlank() }

    fun setRef(favoriteId: Long, ref: String) {
        if (ref.isBlank()) return
        prefs.edit().putString(key(favoriteId), ref).apply()
    }

    fun clear(favoriteId: Long) {
        prefs.edit().remove(key(favoriteId)).apply()
    }

    private fun key(favoriteId: Long): String = "ref_$favoriteId"
}
