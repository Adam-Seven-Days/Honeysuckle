package com.videobrowsing.honeysuckle.feature.diagnostics

import com.videobrowsing.honeysuckle.core.model.MediaTrack
import com.videobrowsing.honeysuckle.core.model.PlayUrlTrackInspection

internal fun DiagnosticsReport.appendSelectedTracks(
    builder: StringBuilder,
    result: PlaybackDiagnosis,
    video: MediaTrack,
    audio: MediaTrack,
) {
    val videoHost = result.videoVerdicts.firstOrNull { it.selected }?.track?.host ?: "未知"
    val videoBrief = listOf(
        "${video.heightPx}P".takeUnless { video.heightPx <= 0 } ?: "未知档位",
        codecDisplay(video.codecid, video.codecs),
        "${video.widthPx}x${video.heightPx}",
        formatBitrate(video.bandwidthBps),
        "host=$videoHost",
    ).joinToString(" ")
    builder.appendLine("选中视频: $videoBrief")
    val audioHost = inspection?.audios?.firstOrNull { it.acceptedUrl == audio.url }?.host ?: "未知"
    val audioBrief = listOf(
        "id=${audio.qualityId}",
        codecDisplay(audio.codecid, audio.codecs),
        formatBitrate(audio.bandwidthBps),
        "host=$audioHost",
    ).joinToString(" ")
    builder.appendLine("选中音频: $audioBrief")
}

internal fun DiagnosticsReport.appendTrackDetails(builder: StringBuilder) {
    val snapshot = inspection ?: return
    builder.appendLine("【轨道明细】")
    if (snapshot.videos.isEmpty() && snapshot.audios.isEmpty()) {
        builder.appendLine("  （平台未下发任何轨）")
        return
    }
    snapshot.videos.forEachIndexed { index, raw ->
        val verdict = diagnosis?.videoVerdicts?.getOrNull(index)
        builder.appendLine(videoTrackLine(raw, verdict))
    }
    snapshot.audios.forEach { raw ->
        builder.appendLine(audioTrackLine(raw))
    }
}

private fun DiagnosticsReport.videoTrackLine(raw: PlayUrlTrackInspection, verdict: VideoTrackVerdict?): String {
    val host = raw.host.ifBlank { "未知" }
    val parts = mutableListOf(
        "  [视频] id=${raw.qualityId}",
        "${raw.widthPx}x${raw.heightPx}",
        codecDisplay(raw.codecid, raw.codecs),
        formatBitrate(raw.bandwidthBps),
        "host=$host",
        "url=${raw.urlIssue.displayName()}",
    )
    if (verdict != null) {
        parts += "解码=${playableLabel(verdict.decodable)}"
        parts += "编码偏好=${codecAllowedLabel(verdict.codecAllowed)}"
    }
    if (raw.backupHosts.isNotEmpty()) parts += "备用host=${raw.backupHosts.joinToString("/")}"
    if (verdict?.selected == true) parts += "已选中"
    return parts.joinToString(" ")
}

private fun DiagnosticsReport.audioTrackLine(raw: PlayUrlTrackInspection): String {
    val host = raw.host.ifBlank { "未知" }
    val parts = mutableListOf(
        "  [音频] id=${raw.qualityId}",
        codecDisplay(raw.codecid, raw.codecs),
        formatBitrate(raw.bandwidthBps),
        "host=$host",
        "url=${raw.urlIssue.displayName()}",
    )
    if (raw.backupHosts.isNotEmpty()) parts += "备用host=${raw.backupHosts.joinToString("/")}"
    if (diagnosis?.selected?.audio?.url == raw.acceptedUrl && raw.acceptedUrl != null) {
        parts += "已选中"
    }
    return parts.joinToString(" ")
}

fun playableLabel(value: Boolean?): String = when (value) {
    true -> "可解"
    false -> "不可解"
    null -> "未检测"
}

fun codecAllowedLabel(value: Boolean?): String = when (value) {
    true -> "匹配"
    false -> "未勾选"
    null -> "未检测"
}
