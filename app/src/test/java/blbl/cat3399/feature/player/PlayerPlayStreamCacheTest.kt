package blbl.cat3399.feature.player

import blbl.cat3399.core.api.BiliApiSource
import blbl.cat3399.core.api.video.VideoPlayKind
import blbl.cat3399.core.api.video.VideoPlayRequest
import blbl.cat3399.core.api.video.VideoPlayStream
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

    private fun request(bvid: String): VideoPlayRequest =
        VideoPlayRequest(
            kind = VideoPlayKind.UGC,
            bvid = bvid,
            cid = 1L,
            qn = 127,
            fnval = 4048,
        )

    private fun stream(request: VideoPlayRequest): VideoPlayStream =
        VideoPlayStream(
            source = BiliApiSource.WEB,
            request = request,
            durationMs = 1_000L,
            dash = null,
            progressive = emptyList(),
            supportFormats = emptyList(),
            clipSegments = emptyList(),
            resume = null,
            vVoucher = null,
        )
}
