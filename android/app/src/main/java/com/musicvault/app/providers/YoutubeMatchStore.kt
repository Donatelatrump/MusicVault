package com.musicvault.app.providers

import android.content.Context
import org.json.JSONObject

/**
 * Durable Deezer->YouTube match cache. Signed googlevideo URLs are never stored;
 * only the stable video URL returned by the search match, keyed by the logical
 * track. Removing the expensive search on repeat visits cuts streaming start
 * latency even after the in-memory cache or the process is gone.
 */
internal object YoutubeMatchStore {
    private const val PREFS = "musicvault.youtube_matches"
    private const val ENTRIES = "entries"
    private const val MAX_ENTRIES = 256
    private const val TTL_MS = 7L * 24L * 60L * 60L * 1000L

    private data class Entry(val url: String, val expiresAtMs: Long)

    private val lock = Any()
    private val entries = LinkedHashMap<String, Entry>(64, 0.75f, true)
    @Volatile private var appContext: Context? = null
    @Volatile private var loaded = false

    fun initialize(context: Context) {
        synchronized(lock) {
            appContext = context.applicationContext
            if (!loaded) {
                loadLocked()
                loaded = true
            }
        }
    }

    fun get(key: String): String? = synchronized(lock) {
        val entry = entries[key] ?: return null
        val now = System.currentTimeMillis()
        if (entry.expiresAtMs <= now) {
            entries.remove(key)
            persistLocked()
            null
        } else {
            entry.url
        }
    }

    fun put(key: String, url: String) {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            entries[key] = Entry(url, now + TTL_MS)
            trimLocked(now)
            persistLocked()
        }
    }

    fun remove(key: String) {
        synchronized(lock) {
            if (entries.remove(key) != null) persistLocked()
        }
    }

    fun removeWithPrefix(base: String) {
        synchronized(lock) {
            val prefix = "$base:"
            val removed = entries.keys.removeAll { it == base || it.startsWith(prefix) }
            if (removed) persistLocked()
        }
    }

    private fun loadLocked() {
        entries.clear()
        val raw = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.getString(ENTRIES, null) ?: return
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val now = System.currentTimeMillis()
        root.keys().forEach { key ->
            val row = root.optJSONObject(key) ?: return@forEach
            val url = row.optString("url").takeIf { it.startsWith("https://", ignoreCase = true) } ?: return@forEach
            val expires = row.optLong("exp", 0L)
            if (expires > now) entries[key] = Entry(url, expires)
        }
        trimLocked(now)
    }

    private fun trimLocked(now: Long) {
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().value.expiresAtMs <= now) iterator.remove()
        }
        while (entries.size > MAX_ENTRIES) {
            val eldest = entries.entries.iterator()
            if (!eldest.hasNext()) break
            eldest.next()
            eldest.remove()
        }
    }

    private fun persistLocked() {
        val context = appContext ?: return
        val root = JSONObject()
        entries.forEach { (key, entry) ->
            root.put(key, JSONObject().put("url", entry.url).put("exp", entry.expiresAtMs))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(ENTRIES, root.toString())
            .apply()
    }
}
