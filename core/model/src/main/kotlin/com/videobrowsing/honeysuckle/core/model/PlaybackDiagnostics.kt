package com.videobrowsing.honeysuckle.core.model

/**
 * 播放诊断用的取流体检结果。
 *
 * 与 [Playback] 的区别在于:这里**保留被本机 URL 校验拦下的原始轨**。
 * 播放链路只关心"能播的轨",诊断必须同时看见"平台下发了什么"和"本机留下了什么",
 * 否则 `dash.video` 被过滤空时,用户只能看到一句"当前清晰度不可用",分不清是平台没给还是本机丢了。
 */
data class PlayUrlInspection(
    val hasDash: Boolean,
    val durationMs: Long,
    val videoCodecid: Int,
    val isPreview: Boolean,
    val videos: List<PlayUrlTrackInspection>,
    val audios: List<PlayUrlTrackInspection>,
    /** 经过本机地址校验后真正交给选轨器的轨道集合;可能为空 */
    val playback: Playback,
) {
    val acceptedVideoCount: Int get() = videos.count { it.accepted }
    val acceptedAudioCount: Int get() = audios.count { it.accepted }
}

/** 本机 URL 校验对一条轨的判定 */
enum class TrackUrlIssue {
    NONE,
    MISSING,
    UNSUPPORTED_SCHEME,
    MALFORMED,
    HOST_NOT_ALLOWED,
}

/** 平台原始轨 + 本机校验结论;不把带签名的完整地址交给 UI */
data class PlayUrlTrackInspection(
    val qualityId: Int,
    val codecs: String,
    val mimeType: String,
    val widthPx: Int,
    val heightPx: Int,
    val bandwidthBps: Long,
    val codecid: Int,
    val host: String,
    val urlIssue: TrackUrlIssue,
    val backupHosts: List<String>,
    val acceptedUrl: String? = null,
) {
    val accepted: Boolean get() = urlIssue == TrackUrlIssue.NONE && acceptedUrl != null
}

/** CDN 地址是否真的能连上;只做 1KB Range 探测,不下载完整媒体 */
data class CdnProbeResult(
    val reachable: Boolean,
    val httpStatus: Int? = null,
    val elapsedMs: Long = 0L,
    val error: String? = null,
)
