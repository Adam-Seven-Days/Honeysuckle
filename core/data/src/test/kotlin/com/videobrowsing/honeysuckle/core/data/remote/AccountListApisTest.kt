package com.videobrowsing.honeysuckle.core.data.remote

import com.videobrowsing.honeysuckle.core.common.HsyResult
import com.videobrowsing.honeysuckle.core.network.client.HsyFormSource
import com.videobrowsing.honeysuckle.core.network.client.HsyJsonSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl

/** 稍后再看与收藏夹列表的计数解析:两族回包分别把播放/弹幕挂在 stat 或 cnt_info 下 */
class AccountListApisTest {

    @Test
    fun watchLaterParsesViewAndDanmakuCounts() = runBlocking {
        val source = jsonSourceOf(
            """
            {"code":0,"data":{"list":[
              {"bvid":"BV1a","aid":1,"title":"在 stat","stat":{"view":12345,"danmaku":678}},
              {"bvid":"BV1b","aid":2,"title":"在 cnt_info","cnt_info":{"play":"2345","danmaku":"67"}}
            ]}}
            """.trimIndent(),
        )
        val items = when (val result = WatchLaterApi(source, noForm).fetchList()) {
            is HsyResult.Success -> result.value
            is HsyResult.Failure -> error("解析失败:${result.error}")
        }
        assertEquals(12345L, items[0].viewCount)
        assertEquals(678L, items[0].danmakuCount)
        assertEquals(2345L, items[1].viewCount)
        assertEquals(67L, items[1].danmakuCount)
    }

    @Test
    fun favoriteParsesCntInfoCountsWithStatFallback() = runBlocking {
        val source = jsonSourceOf(
            """
            {"code":0,"data":{
              "info":{"title":"默认收藏夹","media_count":2},
              "has_more":false,
              "medias":[
                {"bvid":"BV1a","id":11,"title":"在 cnt_info","cnt_info":{"play":99999,"danmaku":432}},
                {"bvid":"BV1b","id":12,"title":"在 stat","stat":{"view":888,"danmaku":77}}
              ]
            }}
            """.trimIndent(),
        )
        val page = when (val result = FavoriteApi(source, noForm).fetchPage(1L, 1)) {
            is HsyResult.Success -> result.value
            is HsyResult.Failure -> error("解析失败:${result.error}")
        }
        assertEquals(2, page.items.size)
        assertEquals(99999L, page.items[0].viewCount)
        assertEquals(432L, page.items[0].danmakuCount)
        assertEquals(888L, page.items[1].viewCount)
        assertEquals(77L, page.items[1].danmakuCount)
    }

    private fun jsonSourceOf(payload: String): HsyJsonSource = object : HsyJsonSource {
        override suspend fun getJson(url: HttpUrl): HsyResult<JsonElement> =
            HsyResult.Success(Json.parseToJsonElement(payload).jsonObject)
    }

    private val noForm = object : HsyFormSource {
        override suspend fun postForm(url: HttpUrl, fields: Map<String, String>): HsyResult<JsonElement> =
            error("写接口不应在读取测试里被调用")
    }
}
