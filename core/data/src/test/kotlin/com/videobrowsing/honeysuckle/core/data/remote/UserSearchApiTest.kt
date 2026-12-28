package com.videobrowsing.honeysuckle.core.data.remote

import com.videobrowsing.honeysuckle.core.common.HsyResult
import com.videobrowsing.honeysuckle.core.network.client.HsyJsonSource
import com.videobrowsing.honeysuckle.core.network.wbi.WbiKeyProvider
import com.videobrowsing.honeysuckle.core.network.wbi.WbiKeys
import com.videobrowsing.honeysuckle.core.network.wbi.WbiUrlSigner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl

/** 用户搜索:零命中时平台省掉 result 键要当空结果,有命中时按 upic/uname/fans 等字段折成卡片 */
class UserSearchApiTest {

    @Test
    fun missingResultWithZeroTotalIsEmptyPage(): Unit = runBlocking {
        val source = object : HsyJsonSource {
            override suspend fun getJson(url: HttpUrl): HsyResult<JsonElement> =
                HsyResult.Success(
                    Json.parseToJsonElement(
                        """{"code":0,"data":{"page":1,"pagesize":20,"numResults":0,"numPages":0}}""",
                    ),
                )
        }
        val page = when (val result = UserSearchApi(source, signer).fetch("不存在的用户")) {
            is HsyResult.Success -> result.value
            is HsyResult.Failure -> error("零命中不该报解析失败:" + result.error)
        }
        assertTrue(page.items.isEmpty())
        assertEquals(0, page.total)
        assertEquals(false, page.moreAvailable)
    }

    @Test
    fun fetchParsesUserList(): Unit = runBlocking {
        val source = object : HsyJsonSource {
            override suspend fun getJson(url: HttpUrl): HsyResult<JsonElement> =
                HsyResult.Success(
                    Json.parseToJsonElement(
                        """
                        {"code":0,"data":{"page":1,"numResults":1,"numPages":1,"result":[
                          {"type":"bili_user","mid":805233,"uname":"测试用户","usign":"签名",
                           "fans":6,"videos":2,"upic":"//i1.hdslb.com/bfs/face/a.jpg","level":4}
                        ]}}
                        """.trimIndent(),
                    ),
                )
        }
        val page = when (val result = UserSearchApi(source, signer).fetch("测试")) {
            is HsyResult.Success -> result.value
            is HsyResult.Failure -> error("解析失败:" + result.error)
        }
        assertEquals(1, page.items.size)
        val user = page.items.single()
        assertEquals(805233L, user.mid)
        assertEquals("测试用户", user.name)
        assertEquals("签名", user.sign)
        assertEquals(6L, user.fans)
        assertEquals(2L, user.videos)
        assertEquals(4, user.level)
        assertTrue(user.avatarUrl.startsWith("https://"))
        assertEquals(false, page.moreAvailable)
    }

    private val signer = WbiUrlSigner(
        keyProvider = object : WbiKeyProvider {
            override suspend fun current(): HsyResult<WbiKeys> =
                HsyResult.Success(WbiKeys("a".repeat(32), "b".repeat(32)))
        },
        wtsSec = { 1_700_000_000L },
    )
}
