package com.baratovfk.pixeltune

import android.content.Context
import android.content.SharedPreferences

/**
 * Shared persistence for favorites and last-known track metadata so
 * [MainActivity], [PlaybackService], and [PixelTuneWidget] stay in sync.
 */
object FavoritesStore {
    const val PREFS_NAME = "pixeltune_prefs"
    const val KEY_FAVORITES = "favs"
    private const val KEY_LAST_TRACK_ID = "last_track_id"
    private const val KEY_LAST_TRACK_TITLE = "last_track_title"
    private const val KEY_LAST_TRACK_ARTIST = "last_track_artist"

    data class LastTrack(val id: Long?, val title: String, val artist: String)

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getFavorites(context: Context): Set<Long> {
        val saved = prefs(context).getStringSet(KEY_FAVORITES, emptySet()) ?: emptySet()
        return saved.mapNotNull { it.toLongOrNull() }.toSet()
    }

    fun isFavorite(context: Context, trackId: Long): Boolean = trackId in getFavorites(context)

    fun toggleFavorite(context: Context, trackId: Long): Set<Long> {
        val next = getFavorites(context).toMutableSet()
        if (!next.add(trackId)) next.remove(trackId)
        prefs(context).edit()
            .putStringSet(KEY_FAVORITES, next.map { it.toString() }.toSet())
            .apply()
        return next
    }

    fun saveLastTrack(context: Context, id: Long?, title: String, artist: String) {
        prefs(context).edit()
            .apply {
                if (id != null) putLong(KEY_LAST_TRACK_ID, id) else remove(KEY_LAST_TRACK_ID)
                putString(KEY_LAST_TRACK_TITLE, title)
                putString(KEY_LAST_TRACK_ARTIST, artist)
            }
            .apply()
    }

    fun getLastTrack(context: Context): LastTrack {
        val p = prefs(context)
        val id = if (p.contains(KEY_LAST_TRACK_ID)) p.getLong(KEY_LAST_TRACK_ID, -1L).takeIf { it >= 0L } else null
        val title = p.getString(KEY_LAST_TRACK_TITLE, null)?.takeIf { it.isNotBlank() } ?: "PixelTune"
        val artist = p.getString(KEY_LAST_TRACK_ARTIST, null)?.takeIf { it.isNotBlank() } ?: "Выберите трек"
        return LastTrack(id, title, artist)
    }
}
