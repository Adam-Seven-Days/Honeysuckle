package com.videobrowsing.honeysuckle.feature.diagnostics

import com.videobrowsing.honeysuckle.core.model.CdnProbeResult
import com.videobrowsing.honeysuckle.core.model.PlayUrlInspection
import com.videobrowsing.honeysuckle.core.model.QualityTier
import com.videobrowsing.honeysuckle.core.model.TrackUrlIssue
import com.videobrowsing.honeysuckle.core.model.VideoCodec

/** 检测当刻的本机设置快照:报告要能对账"当时应用里到底勾了什么" */
data class DiagnosisPrefsSnapshot(
    val defaultQuality: QualityTier,
    val codecIds: Set<String>,
    val codecPreference: List<VideoCodec>,
    val backupCdnEnabled: Boolean,
    val preferNonPcdnEnabled: Boolean = true,
)

/** 单条 CDN 候选地址的探测结果:主地址与每条备用地址各占一行报告 */
data class CdnCandidateProbe(val host: String, val backup: Boolean, val probe: CdnProbeResult)

/** 一次检测的完整结果;失败阶段只填对应字段,其余保持 null */
data class DiagnosticsReport(
    val bvid: String,
    val title: String = "",
    val cid: Long? = null,
    val partLabel: String? = null,
    val accessNote: String? = null,
    val failedStage: String? = null,
    val errorMessage: String? = null,
    val prefs: DiagnosisPrefsSnapshot? = null,
    val inspection: PlayUrlInspection? = null,
    val diagnosis: PlaybackDiagnosis? = null,
    val videoProbe: CdnProbeResult? = null,
    val audioProbe: CdnProbeResult? = null,
    val videoProbeHost: String? = null,
    val audioProbeHost: String? = null,
    /** 选中视频/音频轨的主地址 + 备用地址探测明细(第一项是主地址);只填 host,不存签名地址 */
    val videoCandidates: List<CdnCandidateProbe> = emptyList(),
    val audioCandidates: List<CdnCandidateProbe> = emptyList(),
    val category: DiagnosisCategory = DiagnosisCategory.OK,
)

data class DiagnosisNarrative(val title: String, val summary: String, val advice: String?)

fun DiagnosisCategory.displayName(): String = when (this) {
    DiagnosisCategory.OK -> "未发现阻断"
    DiagnosisCategory.NETWORK -> "网络或 CDN 节点异常"
    DiagnosisCategory.PLATFORM_API -> "平台接口返回异常"
    DiagnosisCategory.CDN_FILTER -> "本机 CDN 域名校验拦截"
    DiagnosisCategory.DECODER -> "本机解码器不支持"
    DiagnosisCategory.CODEC_SETTING -> "编码设置过滤了候选轨"
    DiagnosisCategory.QUALITY_SELECTION -> "清晰度选择没有匹配轨道"
    DiagnosisCategory.AUDIO_MISSING -> "平台未返回音频轨"
}

fun TrackUrlIssue.displayName(): String = when (this) {
    TrackUrlIssue.NONE -> "通过"
    TrackUrlIssue.MISSING -> "缺少地址"
    TrackUrlIssue.UNSUPPORTED_SCHEME -> "协议不支持或非 HTTPS"
    TrackUrlIssue.MALFORMED -> "地址格式非法"
    TrackUrlIssue.HOST_NOT_ALLOWED -> "CDN 域名不在白名单"
}

fun codecDisplay(codecid: Int, codecs: String = ""): String {
    val name = VideoCodec.fromCodecid(codecid)?.displayName
    return when {
        name != null && codecs.isNotBlank() -> "$name($codecs)"
        name != null -> name
        codecs.isNotBlank() -> codecs
        codecid != 0 -> "codecid=$codecid"
        else -> "未知编码"
    }
}

fun probeSummary(probe: CdnProbeResult): String {
    val parts = mutableListOf(if (probe.reachable) "可达" else "不可达")
    probe.httpStatus?.let { parts += "HTTP $it" }
    if (probe.elapsedMs > 0L) parts += "${probe.elapsedMs}ms"
    probe.error?.takeIf { it.isNotBlank() }?.let { parts += sanitizeForDisplay(it) }
    return parts.joinToString(" · ")
}

/** 探测错误里可能带完整 URL 的异常消息;展示与复制前统一折成 host 或占位符 */
fun sanitizeForDisplay(text: String): String = URL_PATTERN.replace(text) { match ->
    val host = HOST_PATTERN.find(match.value)?.groupValues?.getOrNull(1)
    host ?: "（地址已隐藏）"
}

private val URL_PATTERN = Regex("https?://[^\\s\"']+")
private val HOST_PATTERN = Regex("^https?://([^/?#]+)")

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L
private const val BYTES_PER_KBIT = 1_000L
private const val KBIT_PER_MBIT = 1_000L
private const val DECIMAL_BASE = 10L

fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "未知"
    val totalSec = ms / MILLIS_PER_SECOND
    val hours = totalSec / SECONDS_PER_HOUR
    val minutes = (totalSec % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
    val seconds = totalSec % SECONDS_PER_MINUTE
    val secText = seconds.toString().padStart(2, '0')
    return if (hours > 0L) {
        "$hours:${minutes.toString().padStart(2, '0')}:$secText"
    } else {
        "$minutes:$secText"
    }
}

fun formatBitrate(bps: Long): String {
    if (bps <= 0L) return "未知码率"
    val kbps = bps / BYTES_PER_KBIT
    if (kbps < KBIT_PER_MBIT) return "$kbps kbps"
    val tenths = (kbps * DECIMAL_BASE + KBIT_PER_MBIT / 2L) / KBIT_PER_MBIT
    return "${tenths / DECIMAL_BASE}.${tenths % DECIMAL_BASE} Mbps"
}
