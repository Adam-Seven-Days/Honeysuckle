package com.videobrowsing.honeysuckle.core.data.remote

import com.videobrowsing.honeysuckle.core.common.AppError
import com.videobrowsing.honeysuckle.core.common.HsyResult
import com.videobrowsing.honeysuckle.core.network.client.HsyJsonSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl

/** 搜索发现:请求走 app 域搜索推荐接口并带 App 参数;解析 data.list、剔除 is_more、按 keyword 去重 */
class SearchRecommendApiTest {

    @Test
    fun urlCarriesAppParameters(): Unit {
        val url = SearchRecommendApi(sourceOf("""{"code":0,"data":{"list":[]}}""")).urlFor()
        assertEquals("app.bilibili.com", url.host)
        assertEquals("/x/v2/search/recommend", url.encodedPath)
        assertEquals("8430300", url.queryParameter("build"))
        assertEquals("master", url.queryParameter("channel"))
        assertEquals("8.43.0", url.queryParameter("version"))
        assertEquals("zh_CN", url.queryParameter("c_locale"))
        assertEquals("android", url.queryParameter("mobi_app"))
        assertEquals("android", url.queryParameter("platform"))
        assertEquals("zh_CN", url.queryParameter("s_locale"))
        assertEquals("2", url.queryParameter("from"))
    }

    @Test
    fun fetchParsesListFiltersMoreAndDeduplicates(): Unit = runBlocking {
        val source = sourceOf(
            """
            {"code":0,"message":"OK","data":{"title":"搜索推荐","list":[
              {"position":1,"type":"guess","keyword":"仙逆更新","show_name":"仙逆更新","title":"仙逆更新","is_more":false},
              {"position":2,"type":"guess","keyword":"仙逆更新","show_name":"仙逆更新","title":"仙逆更新","is_more":false},
              {"position":3,"type":"guess","keyword":"牧神记动画","show_name":"","title":"牧神记动画","is_more":false},
              {"position":4,"type":"more","keyword":"","show_name":"更多","is_more":true},
              {"position":5,"type":"guess","keyword":"  ","show_name":"  ","title":"  ","is_more":false}
            ]}}
            """.trimIndent(),
        )
        val list = when (val result = SearchRecommendApi(source).fetch()) {
            is HsyResult.Success -> result.value
            is HsyResult.Failure -> error("解析失败:" + result.error)
        }
        assertEquals(2, list.size)
        assertEquals("仙逆更新", list[0].keyword)
        assertEquals("仙逆更新", list[0].showName)
        assertEquals("牧神记动画", list[1].keyword)
        assertEquals("牧神记动画", list[1].showName)
    }

    @Test
    fun missingListIsDecodeFailure(): Unit = runBlocking {
        val source = sourceOf("""{"code":0,"data":{"title":"搜索推荐"}}""")
        val result = SearchRecommendApi(source).fetch()
        val failure = assertIs<HsyResult.Failure>(result)
        assertIs<AppError.Decode>(failure.error)
        assertTrue(failure.error.toString().contains("list"))
    }

    private fun sourceOf(body: String): HsyJsonSource = object : HsyJsonSource {
        override suspend fun getJson(url: HttpUrl): HsyResult<JsonElement> =
            HsyResult.Success(Json.parseToJsonElement(body))
    }
}
