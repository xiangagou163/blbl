package blbl.cat3399.core.api.video.web

import blbl.cat3399.core.api.video.VideoRecommendRequest
import blbl.cat3399.core.net.WbiSigner
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class WebVideoRecommendationTest {
    @Test
    fun recommend_usesV8ParamsAndZeroBasedFreshIndex() =
        runBlocking {
            val transport = RecordingTransport()
            val api = WebVideoApi(transport)

            api.recommend(VideoRecommendRequest(freshIdx = 0, ps = 24, fetchRow = 1))

            assertEquals("/x/web-interface/wbi/index/top/feed/rcmd", transport.path)
            assertEquals(
                mapOf(
                    "version" to "1",
                    "feed_version" to "V8",
                    "homepage_ver" to "1",
                    "ps" to "24",
                    "fresh_idx" to "0",
                    "brush" to "0",
                    "fresh_type" to "4",
                ),
                transport.params,
            )
        }

    private class RecordingTransport : WebVideoApiTransport {
        var path: String? = null
        var params: Map<String, String>? = null

        override suspend fun ensureWbiKeys(): WbiSigner.Keys = WbiSigner.Keys("img", "sub", 0L)

        override suspend fun ensureUgcPlayCookieMaintenance() = Unit

        override suspend fun ensurePgcPlayCookieMaintenance() = Unit

        override suspend fun ensureSearchCookies(force: Boolean) = Unit

        override fun signedWbiUrl(
            path: String,
            params: Map<String, String>,
            keys: WbiSigner.Keys,
        ): String {
            this.path = path
            this.params = params
            return "https://example.invalid/$path"
        }

        override fun withQuery(
            url: String,
            params: Map<String, String>,
        ): String = url

        override suspend fun getJson(
            url: String,
            headers: Map<String, String>,
            noCookies: Boolean,
        ): JSONObject = JSONObject().put("code", 0).put("data", JSONObject().put("item", emptyArray<Any>()))

        override fun webHeaders(
            targetUrl: String,
            includeCookie: Boolean,
        ): Map<String, String> = emptyMap()

        override fun cookieValue(name: String): String? = null

        override fun hasSessData(): Boolean = false
    }
}
