package com.videobrowsing.honeysuckle.core.data.remote

import com.videobrowsing.honeysuckle.core.common.AppError
import com.videobrowsing.honeysuckle.core.common.HsyResult
import com.videobrowsing.honeysuckle.core.common.flatMap
import com.videobrowsing.honeysuckle.core.data.remote.dto.arrOr
import com.videobrowsing.honeysuckle.core.data.remote.dto.boolOr
import com.videobrowsing.honeysuckle.core.data.remote.dto.stringOr
import com.videobrowsing.honeysuckle.core.model.SearchDiscoveryItem
import com.videobrowsing.honeysuckle.core.network.client.HsyJsonSource
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * 搜索发现(搜索推荐,x/v2/search/recommend)。
 *
 * 与热搜榜(x/web-interface/wbi/search/square)是两件事:热搜是全站实时排行,
 * 搜索发现是搜索页"最近搜索"下方的推荐词,随账号/设备给个性化结果。
 * 该端点在 app 域、走 App 参数而不需要 WBI 签名;缺指纹头会被平台挡回 412,由通道拦截层统一补。
 *
 * 回包形状:data.list[],每条给 keyword / show_name;is_more=true 是"更多"入口,
 * 不是可搜的词,直接剔除;缺 list 按接口形状变更归一化成 [AppError.Decode]。
 */
class SearchRecommendApi(
    private val jsonSource: HsyJsonSource,
    private val recommendUrl: HttpUrl = RECOMMEND_URL.toHttpUrl(),
) {

    fun urlFor(): HttpUrl = recommendUrl.newBuilder()
        .setQueryParameter("build", BUILD)
        .setQueryParameter("channel", CHANNEL)
        .setQueryParameter("version", VERSION)
        .setQueryParameter("c_locale", LOCALE)
        .setQueryParameter("mobi_app", MOBI_APP)
        .setQueryParameter("platform", PLATFORM)
        .setQueryParameter("s_locale", LOCALE)
        .setQueryParameter("from", FROM)
        .build()

    suspend fun fetch(): HsyResult<List<SearchDiscoveryItem>> =
        jsonSource.getJson(urlFor())
            .flatMap { HsyEnvelope.dataOf(it) }
            .flatMap { data -> discoveriesOf(data) }

    internal fun discoveriesOf(data: JsonObject): HsyResult<List<SearchDiscoveryItem>> {
        val nodes = data.arrOr("list")
            ?: return HsyResult.Failure(AppError.Decode("code=0 但 list 缺失或不是数组(接口形状疑似变更)"))
        val items = nodes.mapNotNull { element -> (element as? JsonObject)?.let(::itemOf) }
            .distinctBy { it.keyword }
        return HsyResult.Success(items)
    }

    private fun itemOf(node: JsonObject): SearchDiscoveryItem? {
        if (node.boolOr("is_more")) return null
        val showName = node.stringOr("show_name").trim()
            .ifBlank { node.stringOr("title").trim() }
        val keyword = node.stringOr("keyword").trim()
            .ifBlank { showName }
        if (keyword.isEmpty()) return null
        return SearchDiscoveryItem(keyword = keyword, showName = showName.ifBlank { keyword })
    }

    companion object {
        const val RECOMMEND_URL = "https://app.bilibili.com/x/v2/search/recommend"

        private const val BUILD = "8430300"
        private const val CHANNEL = "master"
        private const val VERSION = "8.43.0"
        private const val LOCALE = "zh_CN"
        private const val MOBI_APP = "android"
        private const val PLATFORM = "android"
        private const val FROM = "2"
    }
}
