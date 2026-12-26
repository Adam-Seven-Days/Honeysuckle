package com.videobrowsing.honeysuckle.core.data.remote.dto

import com.videobrowsing.honeysuckle.core.model.PlayUrlInspection
import com.videobrowsing.honeysuckle.core.model.PlayUrlTrackInspection
import com.videobrowsing.honeysuckle.core.model.Playback
import com.videobrowsing.honeysuckle.core.model.TrackUrlIssue
import com.videobrowsing.honeysuckle.core.network.url.MediaUrlStatus
import com.videobrowsing.honeysuckle.core.network.url.inspectMediaUrl
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * `playurl` 的 `data` → 诊断快照。
 *
 * 不复用 [PlayUrlDto.from] 的过滤结果来数原始轨:那份投影会把"地址不合格"的轨直接丢掉,
 * 而诊断恰恰需要知道平台到底下发了几条、其中哪几条被本机白名单拦下。
 * 通过校验的子集仍走 [PlayUrlDto] 的同一套解析,保证诊断里的"能播轨"与线上播放器看到的一致。
 */
internal object PlayUrlInspectionParser {

    private const val MILLIS_PER_SECOND = 1_000.0

    fun inspect(data: JsonObject): PlayUrlInspection {
        val dash = data.objOr("dash")
        val videos = dash?.rawTracks("video").orEmpty().map { it.inspectTrack() }
        val audios = dash?.rawTracks("audio").orEmpty().map { it.inspectTrack() }
        val playback = PlayUrlDto.from(data)?.toDomain() ?: fallbackPlayback(data)
        return PlayUrlInspection(
            hasDash = dash != null,
            durationMs = playback.durationMs,
            videoCodecid = data.intOr("video_codecid"),
            isPreview = data.boolOr("is_preview") || data.boolOr("isPreview"),
            videos = videos,
            audios = audios,
            playback = playback,
        )
    }

    private fun JsonObject.rawTracks(field: String): List<JsonObject> =
        (arrOr(field) ?: return emptyList()).mapNotNull { it as? JsonObject }

    private fun JsonObject.inspectTrack(): PlayUrlTrackInspection {
        val rawUrl = stringEitherOr("baseUrl", "base_url")
        val check = inspectMediaUrl(rawUrl)
        val backupHosts = arrEitherOr("backupUrl", "backup_url")
            .stringsOrEmpty()
            .mapNotNull { inspectMediaUrl(it).host.takeIf(String::isNotBlank) }
            .distinct()
        return PlayUrlTrackInspection(
            qualityId = intOr("id"),
            codecs = stringOr("codecs"),
            mimeType = stringEitherOr("mimeType", "mime_type"),
            widthPx = intOr("width"),
            heightPx = intOr("height"),
            bandwidthBps = longOr("bandwidth"),
            codecid = intOr("codecid"),
            host = check.host,
            urlIssue = check.status.toIssue(),
            backupHosts = backupHosts,
            acceptedUrl = check.url,
        )
    }

    private fun MediaUrlStatus.toIssue(): TrackUrlIssue = when (this) {
        MediaUrlStatus.OK -> TrackUrlIssue.NONE
        MediaUrlStatus.BLANK -> TrackUrlIssue.MISSING
        MediaUrlStatus.UNSUPPORTED_SCHEME -> TrackUrlIssue.UNSUPPORTED_SCHEME
        MediaUrlStatus.MALFORMED -> TrackUrlIssue.MALFORMED
        MediaUrlStatus.HOST_NOT_ALLOWED -> TrackUrlIssue.HOST_NOT_ALLOWED
    }

    /**
     * 没有一条通过校验的视频轨时 [PlayUrlDto.from] 会回 null;诊断仍要交出视频为空的播放对象,
     * 同时保留通过校验的音频轨 —— 否则"只剩音频"的现场会被误报成"音频也没下发"。
     */
    private fun fallbackPlayback(data: JsonObject): Playback {
        val dash = data.objOr("dash")
        val dashSec = (dash?.get("duration") as? JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0
        val durationMs = if (dashSec > 0.0) {
            (dashSec * MILLIS_PER_SECOND).toLong()
        } else {
            data.longOr("timelength")
        }
        return Playback(
            durationMs = durationMs,
            audioTracks = PlayUrlDto.acceptedTracksOf(data, "audio").map { it.toDomain() },
            videoCodecid = data.intOr("video_codecid"),
            isPreview = data.boolOr("is_preview") || data.boolOr("isPreview"),
        )
    }
}
