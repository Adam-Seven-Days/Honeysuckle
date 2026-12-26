package com.videobrowsing.honeysuckle.feature.diagnostics

import com.videobrowsing.honeysuckle.core.model.MediaTrack
import com.videobrowsing.honeysuckle.core.model.MediaTrackSelection
import com.videobrowsing.honeysuckle.core.model.PlayUrlInspection
import com.videobrowsing.honeysuckle.core.model.PlayUrlTrackInspection
import com.videobrowsing.honeysuckle.core.model.Playback
import com.videobrowsing.honeysuckle.core.model.PlaybackTrackSelector
import com.videobrowsing.honeysuckle.core.model.QualityTier
import com.videobrowsing.honeysuckle.core.model.VideoCodec

/** 播放失败归因层级:诊断页与复制报告共用这一套词表,不在 UI 里二次翻译 */
enum class DiagnosisCategory {
    /** 取流、URL 校验、解码探测、选轨与 CDN 探测都正常 */
    OK,

    /** 请求详情/取流/媒体节点时网络不通或超时 */
    NETWORK,

    /** 平台接口未返回可用 DASH 轨、风控降级、权限/试看或接口形状异常 */
    PLATFORM_API,

    /** 本机 URL 校验(协议/域名白名单)把平台下发的轨拦掉了 */
    CDN_FILTER,

    /** 本机 MediaCodec 判断当前档位/候选轨无法解码 */
    DECODER,

    /** 轨道能解码,但设置里勾选的视频编码与轨道编码没有交集 */
    CODEC_SETTING,

    /** 选定的清晰度档位在平台返回的轨道里没有可播候选 */
    QUALITY_SELECTION,

    /** 平台没有返回可用的音频轨,凑不齐音视频一对 */
    AUDIO_MISSING,
}

/** 某一个清晰度档(自动档含全部轨道)在播放器选轨规则下的推演结果 */
data class QualityCheck(
    val qualityId: Int,
    val label: String,
    val trackCount: Int,
    val candidateCount: Int,
    val failure: DiagnosisCategory?,
)

/** 一条原始视频轨在本机上的完整判定,供轨道明细列表展示 */
data class VideoTrackVerdict(
    val track: PlayUrlTrackInspection,
    val decodable: Boolean?,
    val codecAllowed: Boolean?,
    val selected: Boolean,
)

/**
 * 按线上同一套选轨规则推演出来的诊断结果。
 *
 * [primaryCategory] 是默认设置(默认清晰度+当前编码勾选)这条主路径的归因;
 * [overallCategory] 还会把"默认档位正常、但用户切到某些档位会失败"的情况提出来,
 * 因为播放页那句「当前清晰度不可用」往往就是在手动换档后出现的。
 */
data class PlaybackDiagnosis(
    val defaultTier: QualityTier,
    val resolvedQualityId: Int,
    val resolvedQualityLabel: String,
    val codecPreference: List<VideoCodec>,
    val primaryCategory: DiagnosisCategory,
    val qualityChecks: List<QualityCheck>,
    val videoVerdicts: List<VideoTrackVerdict>,
    val selected: MediaTrackSelection?,
) {
    val overallCategory: DiagnosisCategory
        get() = if (primaryCategory != DiagnosisCategory.OK) {
            primaryCategory
        } else {
            qualityChecks.firstNotNullOfOrNull { it.failure } ?: DiagnosisCategory.OK
        }
}

/**
 * 用与播放页完全一致的 [PlaybackTrackSelector] 和 [QualityTier.resolve] 推演一遍。
 *
 * [isTrackPlayable] 由调用方传入 [com.videobrowsing.honeysuckle.core.player.VideoCodecSupport.isTrackPlayable]，
 * 诊断规则本身保持纯函数，JVM 单测可以不碰 Android API。
 */
fun evaluatePlaybackDiagnosis(
    inspection: PlayUrlInspection,
    defaultQualityId: String,
    videoCodecIds: Set<String>,
    isTrackPlayable: (MediaTrack) -> Boolean,
): PlaybackDiagnosis {
    val playback = inspection.playback
    val tier = QualityTier.fromStorageId(defaultQualityId)
    val resolved = tier.resolve(playback)
    val codecs = VideoCodec.orderedSelection(videoCodecIds)
    val selected = PlaybackTrackSelector.select(playback, resolved, codecs, isTrackPlayable)
    val checks = qualityChecksOf(playback, codecs, isTrackPlayable)
    val primary = primaryCategoryOf(inspection, resolved, checks, isTrackPlayable)
    val verdicts = trackVerdictsOf(inspection.videos, selected?.video, codecs, isTrackPlayable)
    return PlaybackDiagnosis(
        defaultTier = tier,
        resolvedQualityId = resolved,
        resolvedQualityLabel = qualityLabelOf(resolved, playback),
        codecPreference = codecs,
        primaryCategory = primary,
        qualityChecks = checks,
        videoVerdicts = verdicts,
        selected = selected,
    )
}

private fun qualityChecksOf(
    playback: Playback,
    codecs: List<VideoCodec>,
    isTrackPlayable: (MediaTrack) -> Boolean,
): List<QualityCheck> {
    val auto = checkQuality(PlaybackTrackSelector.AUTO_QUALITY, playback, codecs, isTrackPlayable)
    val specific = PlaybackTrackSelector.qualities(playback).map { qualityId ->
        checkQuality(qualityId, playback, codecs, isTrackPlayable)
    }
    return listOf(auto) + specific
}

private fun checkQuality(
    qualityId: Int,
    playback: Playback,
    codecs: List<VideoCodec>,
    isTrackPlayable: (MediaTrack) -> Boolean,
): QualityCheck {
    val tracks = tracksOfQuality(playback, qualityId)
    val candidates = PlaybackTrackSelector.videoCandidates(playback, qualityId, codecs, isTrackPlayable)
    val playable = tracks.filter(isTrackPlayable)
    val eligible = playable.filter { track -> codecs.isEmpty() || codecs.any { it.codecid == track.codecid } }
    val failure = when {
        candidates.isNotEmpty() -> null
        tracks.isEmpty() -> DiagnosisCategory.QUALITY_SELECTION
        playable.isEmpty() -> DiagnosisCategory.DECODER
        eligible.isEmpty() -> DiagnosisCategory.CODEC_SETTING
        else -> DiagnosisCategory.QUALITY_SELECTION
    }
    return QualityCheck(
        qualityId = qualityId,
        label = qualityLabelOf(qualityId, playback),
        trackCount = tracks.size,
        candidateCount = candidates.size,
        failure = failure,
    )
}

private fun tracksOfQuality(playback: Playback, qualityId: Int): List<MediaTrack> =
    if (qualityId == PlaybackTrackSelector.AUTO_QUALITY) {
        playback.videoTracks
    } else {
        playback.videoTracks.filter { it.qualityId == qualityId }
    }

private fun primaryCategoryOf(
    inspection: PlayUrlInspection,
    resolvedQualityId: Int,
    checks: List<QualityCheck>,
    isTrackPlayable: (MediaTrack) -> Boolean,
): DiagnosisCategory {
    val playback = inspection.playback
    return when {
        !inspection.hasDash -> DiagnosisCategory.PLATFORM_API
        inspection.videos.isEmpty() -> DiagnosisCategory.PLATFORM_API
        inspection.acceptedVideoCount == 0 -> DiagnosisCategory.CDN_FILTER
        playback.videoTracks.none(isTrackPlayable) -> DiagnosisCategory.DECODER
        else -> primarySelectionCategory(inspection, resolvedQualityId, checks)
    }
}

private fun primarySelectionCategory(
    inspection: PlayUrlInspection,
    resolvedQualityId: Int,
    checks: List<QualityCheck>,
): DiagnosisCategory {
    val check = checks.firstOrNull { it.qualityId == resolvedQualityId }
        ?: return DiagnosisCategory.QUALITY_SELECTION
    if (check.failure != null) return check.failure
    if (inspection.playback.audioTracks.isNotEmpty()) return DiagnosisCategory.OK
    return if (inspection.audios.isEmpty()) {
        DiagnosisCategory.AUDIO_MISSING
    } else {
        DiagnosisCategory.CDN_FILTER
    }
}

private fun trackVerdictsOf(
    tracks: List<PlayUrlTrackInspection>,
    selectedVideo: MediaTrack?,
    codecs: List<VideoCodec>,
    isTrackPlayable: (MediaTrack) -> Boolean,
): List<VideoTrackVerdict> = tracks.map { raw ->
    val media = raw.toAcceptedMediaTrack()
    val decodable = media?.let(isTrackPlayable)
    val codecAllowed = media?.let { track ->
        codecs.isEmpty() || codecs.any { it.codecid == track.codecid }
    }
    val selected = selectedVideo != null && raw.accepted && raw.acceptedUrl == selectedVideo.url &&
        raw.qualityId == selectedVideo.qualityId
    VideoTrackVerdict(
        track = raw,
        decodable = decodable,
        codecAllowed = codecAllowed,
        selected = selected,
    )
}

private fun PlayUrlTrackInspection.toAcceptedMediaTrack(): MediaTrack? {
    if (!accepted) return null
    val url = acceptedUrl ?: return null
    return MediaTrack(
        url = url,
        qualityId = qualityId,
        codecs = codecs,
        mimeType = mimeType,
        bandwidthBps = bandwidthBps,
        widthPx = widthPx,
        heightPx = heightPx,
        codecid = codecid,
    )
}

/** 与播放页画质清单同一口径:高度取候选轨自己的 `heightPx` */
private fun qualityLabelOf(qualityId: Int, playback: Playback): String {
    if (qualityId == PlaybackTrackSelector.AUTO_QUALITY) return "自动"
    val height = playback.videoTracks
        .firstOrNull { it.qualityId == qualityId && it.heightPx > 0 }
        ?.heightPx
    return height?.let { "${it}P" } ?: "档位 $qualityId"
}
