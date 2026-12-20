package blbl.cat3399.feature.player

import blbl.cat3399.core.api.video.VideoPlayRequest
import blbl.cat3399.core.api.video.VideoPlayStream
import java.util.Locale

internal object PlayerPlayStreamCache {
    private const val TTL_MS = 30 * 60 * 1000L
    private const val URL_REFRESH_LEAD_MS = 3 * 60 * 1000L
    private const val MAX_ENTRIES = 8
    private const val DEFAULT_SOURCE = ""
    private const val DEFAULT_ACCOUNT = ""

    private data class CacheKey(
        val request: VideoPlayRequest,
        val source: String,
        val account: String,
    )

    private data class Entry(
        val stream: VideoPlayStream,
        val storedAtMs: Long,
    )

    private val entries =
        object : LinkedHashMap<CacheKey, Entry>(MAX_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, Entry>?): Boolean =
                size > MAX_ENTRIES
        }

    @Synchronized
    fun get(
        request: VideoPlayRequest,
        nowMs: Long = System.currentTimeMillis(),
        source: String = DEFAULT_SOURCE,
        account: String = DEFAULT_ACCOUNT,
    ): VideoPlayStream? {
        val key = cacheKey(request, source, account)
        val entry = entries[key] ?: return null
        if (nowMs - entry.storedAtMs > TTL_MS || isNearUrlExpiry(entry.stream, nowMs)) {
            entries.remove(key)
            return null
        }
        return entry.stream
    }

    @Synchronized
    fun put(
        request: VideoPlayRequest,
        stream: VideoPlayStream,
        nowMs: Long = System.currentTimeMillis(),
        source: String = DEFAULT_SOURCE,
        account: String = DEFAULT_ACCOUNT,
    ) {
        entries[cacheKey(request, source, account)] = Entry(stream = stream, storedAtMs = nowMs)
    }

    @Synchronized
    fun remove(
        request: VideoPlayRequest,
        source: String = DEFAULT_SOURCE,
        account: String = DEFAULT_ACCOUNT,
    ) {
        entries.remove(cacheKey(request, source, account))
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    private fun cacheKey(request: VideoPlayRequest, source: String, account: String): CacheKey =
        CacheKey(
            request = request,
            source = normalizeKeyPart(source),
            account = normalizeKeyPart(account),
        )

    private fun normalizeKeyPart(value: String): String = value.trim().lowercase(Locale.US)

    private fun isNearUrlExpiry(stream: VideoPlayStream, nowMs: Long): Boolean {
        val earliestDeadlineEpochSec = earliestDeadlineEpochSec(stream) ?: return false
        return earliestDeadlineEpochSec * 1000L <= nowMs + URL_REFRESH_LEAD_MS
    }

    private fun earliestDeadlineEpochSec(stream: VideoPlayStream): Long? {
        val urls = buildList {
            stream.dash?.videos.orEmpty().forEach { addAll(it.urls) }
            stream.dash?.audios.orEmpty().forEach { addAll(it.urls) }
            stream.progressive.orEmpty().forEach { addAll(it.urls) }
        }
        return urls.mapNotNull(::parseDeadlineEpochSec).minOrNull()
    }

    private fun parseDeadlineEpochSec(url: String): Long? {
        val query = url.substringAfter('?', missingDelimiterValue = "").substringBefore('#')
        if (query.isBlank()) return null
        for (param in query.split('&')) {
            val name = param.substringBefore('=')
            if (name != "deadline" && name != "expires") continue
            val raw = param.substringAfter('=', missingDelimiterValue = "")
            return raw.toLongOrNull()?.takeIf { it > 0L }
        }
        return null
    }
}
