package blbl.cat3399.core.api.video.web

import blbl.cat3399.core.api.video.VideoWeeklySeriesRequest
import blbl.cat3399.core.net.WbiSigner
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class WebVideoWeeklySeriesTest {
    @Test
    fun weeklySeries_default_usesLatestIssue() =
        runBlocking {
            val transport = FakeTransport()
            val api = WebVideoApi(transport)

            val page = api.weeklySeries(VideoWeeklySeriesRequest())

            assertEquals(30, page.current.number)
            assertEquals("第30期", page.current.subject)
            assertEquals(listOf(30, 29), page.series.map { it.number })
            assertEquals("BV1week30", page.items.single().bvid)
            assertEquals("30", transport.oneNumber)
        }

    @Test
    fun weeklySeries_explicitNumber_selectsMatchingIssue() =
        runBlocking {
            val transport = FakeTransport()
            val api = WebVideoApi(transport)

            val page = api.weeklySeries(VideoWeeklySeriesRequest(number = 29))

            assertEquals(29, page.current.number)
            assertEquals("BV1week29", page.items.single().bvid)
            assertEquals("29", transport.oneNumber)
        }

    private class FakeTransport : WebVideoApiTransport {
        var oneNumber: String? = null

        override suspend fun ensureWbiKeys(): WbiSigner.Keys = WbiSigner.Keys("img", "sub", 0L)

        override suspend fun ensureUgcPlayCookieMaintenance() = Unit

        override suspend fun ensurePgcPlayCookieMaintenance() = Unit

        override suspend fun ensureSearchCookies(force: Boolean) = Unit

        override fun signedWbiUrl(
            path: String,
            params: Map<String, String>,
            keys: WbiSigner.Keys,
        ): String = "https://example.invalid$path"

        override fun withQuery(
            url: String,
            params: Map<String, String>,
        ): String {
            oneNumber = params["number"]
            return url
        }

        override suspend fun getJson(
            url: String,
            headers: Map<String, String>,
            noCookies: Boolean,
        ): JSONObject =
            when {
                url.endsWith("/popular/series/list") ->
                    JSONObject()
                        .put("code", 0)
                        .put(
                            "data",
                            JSONObject()
                                .put(
                                    "list",
                                    JSONArray()
                                        .put(weekJson(number = 30, subject = "第30期"))
                                        .put(weekJson(number = 29, subject = "第29期")),
                                ),
                        )

                url.endsWith("/popular/series/one") -> {
                    val number = oneNumber ?: "0"
                    JSONObject()
                        .put("code", 0)
                        .put(
                            "data",
                            JSONObject().put("list", JSONArray().put(videoJson("BV1week$number"))),
                        )
                }

                else -> JSONObject().put("code", -404).put("message", "unexpected url")
            }

        override fun webHeaders(
            targetUrl: String,
            includeCookie: Boolean,
        ): Map<String, String> = emptyMap()

        override fun cookieValue(name: String): String? = null

        override fun hasSessData(): Boolean = false

        private fun weekJson(
            number: Int,
            subject: String,
        ): JSONObject =
            JSONObject()
                .put("number", number)
                .put("subject", subject)
                .put("label", "每周必看")
                .put("share_title", "分享标题$number")
                .put("cover", "https://example.invalid/week$number.jpg")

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
    }
}
