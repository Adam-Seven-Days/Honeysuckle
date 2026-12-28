package com.videobrowsing.honeysuckle.core.data.remote

import com.videobrowsing.honeysuckle.core.common.HsyResult
import com.videobrowsing.honeysuckle.core.network.client.HsyJsonSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl

/** 视频标签:请求带 bvid,解析 data 数组里的 tag_name,去空去重 */
class VideoTagsApiTest {

    @Test
    fun urlCarriesNormalizedBvid(): Unit {
        val url = VideoTagsApi(sourceOf("""{"code":0,"data":[]}""")).urlFor("https://www.bilibili.com/video/BV1AB411c7mD/?p=1")
        assertEquals("api.bilibili.com", url.host)
        assertEquals("/x/tag/archive/tags", url.encodedPath)
        assertEquals("BV1AB411c7mD", url.queryParameter("bvid"))
    }

    @Test
    fun fetchParsesTrimsAndDeduplicates(): Unit = runBlocking {
        val source = sourceOf(
            """
            {"code":0,"message":"OK","data":[
              {"tag_id":1,"tag_name":" 动画 "},
              {"tag_id":2,"tag_name":"动画"},
              {"tag_id":3,"tag_name":"原创"},
              {"tag_id":4,"tag_name":"   "}
            ]}
            """.trimIndent(),
        )
        val result = VideoTagsApi(source).fetch("BV1AB411c7mD")
        val tags = assertIs<HsyResult.Success<List<String>>>(result).value
        assertEquals(listOf("动画", "原创"), tags)
    }

    @Test
    fun missingDataIsDecodeFailure(): Unit = runBlocking {
        val source = sourceOf("""{"code":0,"message":"OK"}""")
        val result = VideoTagsApi(source).fetch("BV1AB411c7mD")
        assertIs<HsyResult.Failure>(result)
    }

    private fun sourceOf(body: String): HsyJsonSource = object : HsyJsonSource {
        override suspend fun getJson(url: HttpUrl): HsyResult<JsonElement> =
            HsyResult.Success(Json.parseToJsonElement(body))
    }
}
