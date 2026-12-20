package blbl.cat3399.feature.player

import blbl.cat3399.core.api.BiliApiSource
import blbl.cat3399.core.api.video.VideoPlayKind
import blbl.cat3399.core.api.video.VideoPlayRequest
import blbl.cat3399.core.api.video.VideoPlayStream
import blbl.cat3399.core.api.video.VideoProgressiveStream
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerPlayStreamCacheTest {
    @After
    fun tearDown() {
        PlayerPlayStreamCache.clear()
    }

    @Test
    fun get_returnsCachedStreamWithinTtl() {
        val request = request("BV1cache")
        val stream = stream(request)

        PlayerPlayStreamCache.put(request, stream, nowMs = 1_000L)

        assertNotNull(PlayerPlayStreamCache.get(request, nowMs = 2_000L))
    }

    @Test
    fun get_expiresStaleStream() {
        val request = request("BV1expired")
        PlayerPlayStreamCache.put(request, stream(request), nowMs = 1_000L)

        assertNull(PlayerPlayStreamCache.get(request, nowMs = 1_000L + 30 * 60 * 1000L + 1L))
    }

    @Test
    fun get_distinguishesPlaybackParameters() {
        val first = request("BV1params")
        val second = first.copy(qn = 64)
        PlayerPlayStreamCache.put(first, stream(first), nowMs = 1_000L)

        assertNotNull(PlayerPlayStreamCache.get(first, nowMs = 2_000L))
        assertNull(PlayerPlayStreamCache.get(second, nowMs = 2_000L))
    }

    @Test
    fun get_distinguishesApiSource() {
        val request = request("BV1source")
        val stream = stream(request)

        PlayerPlayStreamCache.put(request, stream, nowMs = 1_000L, source = "web")

        assertNull(PlayerPlayStreamCache.get(request, nowMs = 2_000L, source = "app"))
        assertNotNull(PlayerPlayStreamCache.get(request, nowMs = 2_000L, source = "web"))
    }

    @Test
    fun get_distinguishesAccount() {
        val request = request("BV1account")
        val stream = stream(request)

        PlayerPlayStreamCache.put(request, stream, nowMs = 1_000L, source = "web", account = "mid:1")

        assertNull(PlayerPlayStreamCache.get(request, nowMs = 2_000L, source = "web", account = "mid:2"))
        assertNotNull(PlayerPlayStreamCache.get(request, nowMs = 2_000L, source = "web", account = "mid:1"))
    }

    @Test
    fun remove_evictsOnlyRequestedSource() {
        val request = request("BV1remove")
        val stream = stream(request)

        PlayerPlayStreamCache.put(request, stream, nowMs = 1_000L, source = "web")
        PlayerPlayStreamCache.put(request, stream, nowMs = 1_000L, source = "app")
        PlayerPlayStreamCache.remove(request, source = "web")

        assertNull(PlayerPlayStreamCache.get(request, nowMs = 2_000L, source = "web"))
        assertNotNull(PlayerPlayStreamCache.get(request, nowMs = 2_000L, source = "app"))
    }

    @Test
    fun get_invalidatesStreamWhoseDeadlineParamIsNearRefreshLead() {
        val request = request("BV1nearExpiry")
        val nowMs = 1_000_000_000_000L
        val deadlineEpochSec = nowMs / 1000L + 120L
        val stream = stream(request, url = "https://example.com/video.m4s?deadline=$deadlineEpochSec")

        PlayerPlayStreamCache.put(request, stream, nowMs = nowMs, source = "web")

        assertNull(PlayerPlayStreamCache.get(request, nowMs = nowMs, source = "web"))
    }

    @Test
    fun get_keepsStreamWithHealthyUrlDeadline() {
        val request = request("BV1healthyDeadline")
        val nowMs = 1_000_000_000_000L
        val deadlineEpochSec = nowMs / 1000L + 60L * 60L
        val stream = stream(request, url = "https://example.com/video.m4s?deadline=$deadlineEpochSec")

        PlayerPlayStreamCache.put(request, stream, nowMs = nowMs, source = "web")

        assertNotNull(PlayerPlayStreamCache.get(request, nowMs = nowMs, source = "web"))
    }

    @Test
    fun get_invalidatesStreamWhoseExpiresParamIsNearRefreshLead() {
        val request = request("BV1nearExpires")
        val nowMs = 1_000_000_000_000L
        val expiresEpochSec = nowMs / 1000L + 120L
        val stream = stream(request, url = "https://example.com/video.m4s?expires=$expiresEpochSec")

        PlayerPlayStreamCache.put(request, stream, nowMs = nowMs, source = "web")

        assertNull(PlayerPlayStreamCache.get(request, nowMs = nowMs, source = "web"))
    }

    private fun request(bvid: String): VideoPlayRequest =
        VideoPlayRequest(
            kind = VideoPlayKind.UGC,
            bvid = bvid,
            cid = 1L,
            qn = 127,
            fnval = 4048,
        )

    private fun stream(
        request: VideoPlayRequest,
        url: String? = null,
    ): VideoPlayStream =
        VideoPlayStream(
            source = BiliApiSource.WEB,
            request = request,
            durationMs = 1_000L,
            dash = null,
            progressive = listOfNotNull(url?.let { VideoProgressiveStream(urls = listOf(it), lengthMs = null) }),
            supportFormats = emptyList(),
            clipSegments = emptyList(),
            resume = null,
            vVoucher = null,
        )
}
