package com.videobrowsing.honeysuckle.core.data.remote.dto

import com.videobrowsing.honeysuckle.core.model.VideoBrief
import com.videobrowsing.honeysuckle.core.model.VideoDetail
import com.videobrowsing.honeysuckle.core.model.VideoPart
import com.videobrowsing.honeysuckle.core.model.VideoSeason
import com.videobrowsing.honeysuckle.core.model.VideoSeasonEpisode
import com.videobrowsing.honeysuckle.core.model.VideoStat
import kotlinx.serialization.json.JsonObject

/**
 * `x/web-interface/view` 的 `data` 节点投影。
 * 只取详情页真正要显示的字段,其余(now_rank/argument/pgc 等)按需再补,不预先抄全表。
 */
internal data class VideoViewDto(
    val aid: Long,
    val bvid: String,
    val title: String,
    val desc: String,
    val pic: String,
    val durationSec: Int,
    val pubdateSec: Long,
    val tid: Int,
    val tname: String,
    val ownerMid: Long,
    val ownerName: String,
    val ownerFace: String,
    val ownerSign: String,
    val stat: StatDto,
    val pages: List<PageDto>,
    val season: SeasonDto?,
    val access: VideoAccessFlags,
) {

    internal data class StatDto(
        val view: Long,
        val danmaku: Long,
        val reply: Long,
        val like: Long,
        val coin: Long,
        val favorite: Long,
        val share: Long,
    )

    internal data class PageDto(val cid: Long, val page: Int, val part: String, val durationSec: Int)

    internal data class SeasonDto(
        val id: Long,
        val title: String,
        val coverUrl: String,
        val description: String,
        val totalCount: Int,
        val episodes: List<EpisodeDto>,
    ) {
        fun toDomain(): VideoSeason = VideoSeason(
            id = id,
            title = title,
            coverUrl = coverUrl,
            description = description,
            totalCount = totalCount,
            episodes = episodes.map { it.toDomain() },
        )
    }

    internal data class EpisodeDto(
        val bvid: String,
        val cid: Long,
        val aid: Long,
        val title: String,
        val coverUrl: String,
        val durationSec: Int,
    ) {
        fun toDomain(): VideoSeasonEpisode = VideoSeasonEpisode(
            bvid = bvid,
            cid = cid,
            aid = aid,
            title = title,
            coverUrl = coverUrl,
            durationSec = durationSec,
        )
    }

    fun toDomain(): VideoDetail = VideoDetail(
        brief = VideoBrief(
            aid = aid,
            bvid = bvid,
            title = title,
            durationSec = durationSec,
            coverUrl = httpsCover(pic),
            upName = ownerName,
            accessType = access.accessType,
        ),
        ownerMid = ownerMid,
        ownerAvatarUrl = httpsCover(ownerFace),
        ownerSign = ownerSign,
        description = desc,
        typeName = tname,
        publishEpochSec = pubdateSec,
        stat = VideoStat(
            view = stat.view,
            danmaku = stat.danmaku,
            reply = stat.reply,
            like = stat.like,
            coin = stat.coin,
            favorite = stat.favorite,
            share = stat.share,
        ),
        parts = pages.map {
            VideoPart(cid = it.cid, index = it.page, title = it.part, durationSec = it.durationSec)
        },
        season = season?.toDomain(),
        canWatch = access.canWatch,
        canDownload = access.canDownload,
    )

    companion object {
        /**
         * 解析失败的唯一判据是 bvid 为空:详情主体没了就没法降级,交上层归一化为 Decode;
         * 其余字段全部走容错读取。
         */
        fun from(data: JsonObject): VideoViewDto? {
            val bvid = data.stringOr("bvid").takeIf { it.isNotBlank() } ?: return null
            val stat = data.objOr("stat")
            val owner = data.objOr("owner")

            return VideoViewDto(
                aid = data.longOr("aid"),
                bvid = bvid,
                title = data.stringOr("title"),
                desc = data.stringOr("desc"),
                pic = data.stringOr("pic"),
                durationSec = data.intOr("duration"),
                pubdateSec = data.longOr("pubdate"),
                tid = data.intOr("tid"),
                tname = data.stringOr("tname"),
                ownerMid = owner?.longOr("mid") ?: 0L,
                ownerName = owner?.stringOr("name").orEmpty(),
                ownerFace = owner?.stringOr("face").orEmpty(),
                ownerSign = owner?.stringOr("sign").orEmpty(),
                stat = StatDto(
                    view = stat?.longOr("view") ?: 0L,
                    danmaku = stat?.longOr("danmaku") ?: 0L,
                    reply = stat?.longOr("reply") ?: 0L,
                    like = stat?.longOr("like") ?: 0L,
                    coin = stat?.longOr("coin") ?: 0L,
                    favorite = stat?.longOr("favorite") ?: 0L,
                    share = stat?.longOr("share") ?: 0L,
                ),
                pages = data.arrOr("pages")?.mapNotNull { element ->
                    (element as? JsonObject)?.let { page ->
                        PageDto(
                            cid = page.longOr("cid"),
                            page = page.intOr("page"),
                            part = page.stringOr("part"),
                            durationSec = page.intOr("duration"),
                        )
                    }
                }.orEmpty(),
                season = data.objOr("ugc_season")?.let { seasonDtoOf(it) },
                access = data.accessFlagsOf(),
            )
        }

        private fun seasonDtoOf(node: JsonObject): SeasonDto? {
            // 平台把选集放在 sections[].episodes[]，顶层 episodes 常是空数组；
            // 两处都收（sections 优先），并按 bvid+cid 去重，避免同一集重复出现。
            val sectionEpisodes = node.arrOr("sections").orEmpty().flatMap { section ->
                (section as? JsonObject)?.arrOr("episodes").orEmpty()
            }
            val rawEpisodes = sectionEpisodes + node.arrOr("episodes").orEmpty()
            val episodes = rawEpisodes.mapNotNull { element ->
                (element as? JsonObject)?.let { episodeDtoOrNull(it) }
            }.distinctBy { it.bvid to it.cid }
            if (episodes.isEmpty()) return null
            return SeasonDto(
                id = node.longOr("id"),
                title = node.stringOr("title"),
                coverUrl = httpsCover(node.stringOr("cover").ifBlank { episodes.first().coverUrl }),
                description = node.stringOr("intro"),
                totalCount = node.intOr("ep_count").takeIf { it > 0 } ?: episodes.size,
                episodes = episodes,
            )
        }

        private fun episodeDtoOrNull(node: JsonObject): EpisodeDto? {
            // 选集项里的字段可能只出现在 arc（视频概要）或 page（分 P）里，逐级回退读取
            val arc = node.objOr("arc")
            val page = node.objOr("page")
            val bvid = node.stringOr("bvid").ifBlank { arc?.stringOr("bvid").orEmpty() }
                .takeIf { it.isNotBlank() } ?: return null
            val cid = node.longOr("cid").takeIf { it > 0L }
                ?: page?.longOr("cid")?.takeIf { it > 0L }
                ?: arc?.longOr("cid")
                ?: 0L
            val aid = node.longOr("aid").takeIf { it > 0L } ?: arc?.longOr("aid") ?: 0L
            val title = node.stringOr("title").ifBlank { arc?.stringOr("title").orEmpty() }
            val cover = node.stringOr("cover").ifBlank { arc?.stringOr("pic").orEmpty() }
            val duration = node.intOr("duration").takeIf { it > 0 } ?: arc?.intOr("duration") ?: 0
            return EpisodeDto(
                bvid = bvid,
                cid = cid,
                aid = aid,
                title = title,
                coverUrl = httpsCover(cover),
                durationSec = duration,
            )
        }
    }
}
