package blbl.cat3399.core.api.video.web

import blbl.cat3399.core.api.video.VideoRegionRankRequest
import blbl.cat3399.core.net.WbiSigner
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebVideoRegionTest {
    @Test
    fun regionRank_pageTwo_usesRegionFeed() =
        runBlocking {
            val transport = FakeTransport()
            val api = WebVideoApi(transport)

            val page = api.regionRank(VideoRegionRankRequest(rid = 1005, keyword = "动画", pn = 2, ps = 24))

            assertEquals("/x/web-interface/region/feed/rcmd", transport.lastPath)
            assertEquals(
                mapOf(
                    "display_id" to "2",
                    "request_cnt" to "20",
                    "from_region" to "1005",
                    "device" to "web",
                    "plat" to "30",
                ),
                transport.lastParams,
            )
            assertEquals(2, page.page)
            assertEquals(20, page.request.ps)
            assertEquals(1, page.items.size)
            assertEquals("BV1feed", page.items.single().bvid)
            assertEquals(88L, page.items.single().aid)
            assertEquals(99L, page.items.single().cid)
            assertEquals(123, page.items.single().durationSec)
            assertEquals(7L, page.items.single().ownerMid)
            assertEquals(100L, page.items.single().view)
            assertTrue(page.hasMore)
            assertEquals(1, transport.searchCookiesEnsureCount)
        }

    @Test
    fun regionRank_legacyMainRid_normalizesToV2Region() =
        runBlocking {
            val transport = FakeTransport()
            val api = WebVideoApi(transport)

            api.regionRank(VideoRegionRankRequest(rid = 1, pn = 1, ps = 24))

            assertEquals("/x/web-interface/region/feed/rcmd", transport.lastPath)
            assertEquals("1005", transport.lastParams?.get("from_region"))
        }

    @Test
    fun regionRank_feedFailure_laterPage_returnsEmptyWithoutSearch() =
        runBlocking {
            val transport = FakeTransport(feedCode = -500)
            val api = WebVideoApi(transport)

            val page = api.regionRank(VideoRegionRankRequest(rid = 1, keyword = "动画", pn = 2, ps = 24))

            assertEquals(listOf("/x/web-interface/region/feed/rcmd"), transport.paths)
            assertTrue(page.items.isEmpty())
            assertFalse(page.hasMore)
        }

    @Test
    fun regionRank_feedExhausted_laterPage_stopsWithoutSearch() =
        runBlocking {
            val transport = FakeTransport(feedCode = 62013)
            val api = WebVideoApi(transport)

            val page = api.regionRank(VideoRegionRankRequest(rid = 1005, keyword = "动画", pn = 2, ps = 24))

            assertEquals(
                listOf(
                    "/x/web-interface/region/feed/rcmd",
                    "/x/web-interface/region/feed/rcmd",
                    "/x/web-interface/region/feed/rcmd",
                ),
                transport.paths,
            )
            assertTrue(page.items.isEmpty())
            assertFalse(page.hasMore)
        }

    @Test
    fun regionRank_feedFailure_firstPage_usesPartitionedSearch() =
        runBlocking {
            val transport = FakeTransport(feedCode = -500)
            val api = WebVideoApi(transport)

            val page = api.regionRank(VideoRegionRankRequest(rid = 1005, keyword = "动画", pn = 1, ps = 24))

            assertEquals(
                listOf("/x/web-interface/region/feed/rcmd", "/x/web-interface/wbi/search/type"),
                transport.paths,
            )
            assertEquals(
                mapOf(
                    "search_type" to "video",
                    "keyword" to "动画",
                    "order" to "pubdate",
                    "page" to "1",
                    "page_size" to "24",
                    "tids" to "1",
                ),
                transport.lastParams,
            )
            assertEquals("BV1search", page.items.single().bvid)
            assertTrue(page.hasMore)
        }

    @Test
    fun regionRank_feedEmpty_searchEmpty_firstPage_fallsBackToRanking() =
        runBlocking {
            val transport = FakeTransport(feedEmpty = true, searchEmpty = true)
            val api = WebVideoApi(transport)

            val page = api.regionRank(VideoRegionRankRequest(rid = 1, keyword = "动画", pn = 1, ps = 24))

            assertEquals(
                listOf(
                    "/x/web-interface/region/feed/rcmd",
                    "/x/web-interface/wbi/search/type",
                    "/x/web-interface/ranking/v2",
                ),
                transport.paths,
            )
            assertEquals("BV1rank", page.items.single().bvid)
            assertFalse(page.hasMore)
        }

    @Test
    fun regionRank_feedEmpty_laterPageWithoutKeyword_returnsEmpty() =
        runBlocking {
            val transport = FakeTransport(feedEmpty = true)
            val api = WebVideoApi(transport)

            val page = api.regionRank(VideoRegionRankRequest(rid = 1005, pn = 2, ps = 24))

            assertEquals(listOf("/x/web-interface/region/feed/rcmd"), transport.paths)
            assertTrue(page.items.isEmpty())
            assertFalse(page.hasMore)
        }

    private class FakeTransport(
        private val searchCode: Int = 0,
        private val searchEmpty: Boolean = false,
        private val feedCode: Int = 0,
        private val feedEmpty: Boolean = false,
    ) : WebVideoApiTransport {
        val paths = ArrayList<String>()
        var lastPath: String? = null
        var lastParams: Map<String, String>? = null
        var searchCookiesEnsureCount = 0

        override suspend fun ensureWbiKeys(): WbiSigner.Keys = WbiSigner.Keys("img", "sub", 0L)

        override suspend fun ensureUgcPlayCookieMaintenance() = Unit

        override suspend fun ensurePgcPlayCookieMaintenance() = Unit

        override suspend fun ensureSearchCookies(force: Boolean) {
            searchCookiesEnsureCount++
        }

        override fun signedWbiUrl(
            path: String,
            params: Map<String, String>,
            keys: WbiSigner.Keys,
        ): String {
            lastPath = path
            lastParams = params
            paths += path
            return "https://example.invalid$path"
        }

        override fun withQuery(
            url: String,
            params: Map<String, String>,
        ): String {
            lastPath = url.substringAfter("api.bilibili.com")
            lastParams = params
            paths += lastPath.orEmpty()
            return url
        }

        override suspend fun getJson(
            url: String,
            headers: Map<String, String>,
            noCookies: Boolean,
        ): JSONObject =
            if (url.contains("/region/feed/rcmd")) {
                if (feedCode != 0) {
                    JSONObject().put("code", feedCode).put("message", "feed unavailable")
                } else {
                    JSONObject()
                        .put("code", 0)
                        .put(
                            "data",
                            JSONObject()
                                .put(
                                    "archives",
                                    if (feedEmpty) {
                                        org.json.JSONArray()
                                    } else {
                                        org.json.JSONArray().put(feedVideoJson("BV1feed"))
                                    },
                                ),
                        )
                }
            } else if (url.contains("/wbi/search/type")) {
                if (searchCode != 0) {
                    JSONObject().put("code", searchCode).put("message", "search unavailable")
                } else {
                    JSONObject()
                        .put("code", 0)
                        .put(
                            "data",
                            JSONObject()
                                .put(
                                    "result",
                                    if (searchEmpty) {
                                        org.json.JSONArray()
                                    } else {
                                        org.json.JSONArray().put(videoJson("BV1search"))
                                    },
                                )
                                .put("page", 2)
                                .put("numPages", 5)
                                .put("numResults", 100),
                        )
                }
            } else {
                JSONObject()
                    .put("code", 0)
                    .put(
                        "data",
                        JSONObject().put("list", org.json.JSONArray().put(videoJson("BV1rank"))),
                    )
            }

        override fun webHeaders(
            targetUrl: String,
            includeCookie: Boolean,
        ): Map<String, String> = emptyMap()

        override fun cookieValue(name: String): String? = null

        override fun hasSessData(): Boolean = false

        private fun videoJson(bvid: String): JSONObject =
            JSONObject()
                .put("bvid", bvid)
                .put("title", "video $bvid")
                .put("pic", "https://example.invalid/cover.jpg")
                .put("author", "up")
                .put("mid", 1)
                .put("duration", "1:00")
                .put("play", 1)
                .put("video_review", 1)
                .put("pubdate", 1)

        private fun feedVideoJson(bvid: String): JSONObject =
            JSONObject()
                .put("goto", "av")
                .put("bvid", bvid)
                .put("aid", 88)
                .put("cid", 99)
                .put("title", "video $bvid")
                .put("cover", "https://example.invalid/cover.jpg")
                .put("duration", 123)
                .put("pubdate", 1)
                .put("author", JSONObject().put("mid", 7).put("name", "up"))
                .put("stat", JSONObject().put("view", 100).put("danmaku", 9).put("like", 1))
    }
}
