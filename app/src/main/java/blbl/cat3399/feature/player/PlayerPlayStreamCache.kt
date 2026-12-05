package blbl.cat3399.feature.player

import blbl.cat3399.core.api.video.VideoPlayRequest
import blbl.cat3399.core.api.video.VideoPlayStream

internal object PlayerPlayStreamCache {
    private const val TTL_MS = 30 * 60 * 1000L
    private const val MAX_ENTRIES = 8

    private data class Entry(
        val stream: VideoPlayStream,
        val storedAtMs: Long,
    )

    private val entries =
        object : LinkedHashMap<VideoPlayRequest, Entry>(MAX_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<VideoPlayRequest, Entry>?): Boolean =
                size > MAX_ENTRIES
        }

    @Synchronized
    fun get(
        request: VideoPlayRequest,
        nowMs: Long = System.currentTimeMillis(),
    ): VideoPlayStream? {
        val entry = entries[request] ?: return null
        if (nowMs - entry.storedAtMs > TTL_MS) {
            entries.remove(request)
            return null
        }
        return entry.stream
    }

    @Synchronized
    fun put(
        request: VideoPlayRequest,
        stream: VideoPlayStream,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        entries[request] = Entry(stream = stream, storedAtMs = nowMs)
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
