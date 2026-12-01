package com.example.kilo

import android.content.Context
import android.content.SharedPreferences
import com.example.kilo.companion.SongItemClean
import java.util.concurrent.CopyOnWriteArrayList
import org.json.JSONObject

/**
 * Manages the user's liked/favorite songs using SharedPreferences.
 * Single-process, thread-safe implementation.
 */
object Favorites {
    private var prefs: SharedPreferences? = null
    private var cache = JSONObject()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    @Synchronized
    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.applicationContext.getSharedPreferences("vybe_prefs", Context.MODE_PRIVATE)
        prefs = p
        cache = try {
            JSONObject(p.getString("favorites", "{}") ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
    }

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }

    @Synchronized
    fun clearForFirstUpdate() {
        cache = JSONObject()
        prefs?.edit()?.remove("favorites")?.apply()
        listeners.forEach { it() }
    }

    @Synchronized
    fun ids(): Set<String> = cache.keys().asSequence().toSet()

    @Synchronized
    fun isLiked(id: String): Boolean = cache.has(id)

    fun toggle(song: SongItemClean) {
        val id = song.videoId.ifEmpty { song.id }
        synchronized(this) {
            if (cache.has(id)) {
                cache.remove(id)
            } else {
                cache.put(
                    id,
                    JSONObject()
                        .put("t", song.title)
                        .put("a", song.artist)
                        .put("c", song.coverUrl)
                        .put("d", song.durationMs)
                        .put("ts", System.currentTimeMillis())
                )
            }
            prefs?.edit()?.putString("favorites", cache.toString())?.apply()
        }
        listeners.forEach { it() }
    }

    /** Adds a batch of songs with one persistence write and one listener refresh. */
    fun addAll(songs: Collection<SongItemClean>): Int {
        var added = 0
        synchronized(this) {
            songs.forEach { song ->
                val id = song.videoId.ifEmpty { song.id }
                if (id.isNotBlank() && !cache.has(id)) {
                    cache.put(
                        id,
                        JSONObject()
                            .put("t", song.title)
                            .put("a", song.artist)
                            .put("c", song.coverUrl)
                            .put("d", song.durationMs)
                            .put("ts", System.currentTimeMillis())
                    )
                    added++
                }
            }
            if (added > 0) prefs?.edit()?.putString("favorites", cache.toString())?.apply()
        }
        if (added > 0) listeners.forEach { it() }
        return added
    }

    @Synchronized
    fun songs(): List<SongItemClean> {
        val out = mutableListOf<Pair<Long, SongItemClean>>()
        val keys = cache.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val o = cache.optJSONObject(k) ?: continue
            out += Pair(
                o.optLong("ts"),
                SongItemClean(
                    id = k,
                    videoId = k,
                    title = o.optString("t"),
                    artist = o.optString("a"),
                    album = "YouTube Music",
                    coverUrl = o.optString("c"),
                    durationMs = o.optLong("d", 210000L)
                )
            )
        }
        return out.sortedByDescending { it.first }.map { it.second }
    }
}