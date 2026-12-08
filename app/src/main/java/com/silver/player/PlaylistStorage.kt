package com.silver.player

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class LocalPlaylist(
    val name: String,
    val trackIds: List<Long>
)

fun loadLocalPlaylists(preferences: SharedPreferences): List<LocalPlaylist> {
    val raw = preferences.getString("local_playlists", null) ?: return emptyList()
    return try {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val ids = item.optJSONArray("trackIds") ?: JSONArray()
                val trackIds = buildList {
                    for (idIndex in 0 until ids.length()) {
                        val id = ids.optLong(idIndex, -1L)
                        if (id >= 0L) add(id)
                    }
                }
                val name = item.optString("name").trim()
                if (name.isNotEmpty()) add(LocalPlaylist(name, trackIds.distinct()))
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}

fun encodeLocalPlaylists(playlists: List<LocalPlaylist>): String {
    val array = JSONArray()
    playlists.forEach { playlist ->
        val item = JSONObject()
        item.put("name", playlist.name)
        val ids = JSONArray()
        playlist.trackIds.forEach(ids::put)
        item.put("trackIds", ids)
        array.put(item)
    }
    return array.toString()
}
