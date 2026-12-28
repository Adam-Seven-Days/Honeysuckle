package com.videobrowsing.honeysuckle.core.data.remote

import com.videobrowsing.honeysuckle.core.common.AppError
import com.videobrowsing.honeysuckle.core.common.HsyResult
import com.videobrowsing.honeysuckle.core.common.flatMap
import com.videobrowsing.honeysuckle.core.data.remote.dto.stringOr
import com.videobrowsing.honeysuckle.core.network.client.HsyJsonSource
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * 视频标签(x/tag/archive/tags)。
 *
 * `x/web-interface/view` 的详情主体不带标签列表,标签要单独问这一条;
 * 标签属于"锦上添花"的信息:失败时调用方按空列表降级,不影响标题、简介与播放。
 *
 * 回包形状:data 是数组,每项给 tag_name;缺 data 或不是数组归一化成 [AppError.Decode]。
 * 空名、重复名在解析时直接剔除,首尾空白也一并去掉。
 */
class VideoTagsApi(
    private val jsonSource: HsyJsonSource,
    private val tagsUrl: HttpUrl = TAGS_URL.toHttpUrl(),
) {

    fun urlFor(bvid: String): HttpUrl = tagsUrl.newBuilder()
        .addQueryParameter("bvid", normalizeBvid(bvid))
        .build()

    suspend fun fetch(bvid: String): HsyResult<List<String>> {
        val url = try {
            urlFor(bvid)
        } catch (e: IllegalArgumentException) {
            return HsyResult.Failure(AppError.Decode(e.message ?: "bvid 非法"))
        }
        return jsonSource.getJson(url)
            .flatMap { HsyEnvelope.dataArrayOf(it) }
            .flatMap { array ->
                val tags = array.mapNotNull { element ->
                    (element as? JsonObject)?.stringOr("tag_name")?.trim()?.takeIf { it.isNotEmpty() }
                }.distinct()
                HsyResult.Success(tags)
            }
    }

    companion object {
        const val TAGS_URL = "https://api.bilibili.com/x/tag/archive/tags"

        /** 与 [VideoViewApi] 同一口径:裸号与分享链接都能取到 BV 段,取不到不发请求 */
        private val BVID_PATTERN = Regex("BV[0-9A-Za-z]{10}")

        private fun normalizeBvid(raw: String): String = BVID_PATTERN.find(raw.trim())?.value
            ?: throw IllegalArgumentException("bvid 格式非法:$raw")
    }
}
