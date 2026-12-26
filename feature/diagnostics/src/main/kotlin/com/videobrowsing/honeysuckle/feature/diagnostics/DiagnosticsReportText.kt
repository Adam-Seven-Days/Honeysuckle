package com.videobrowsing.honeysuckle.feature.diagnostics

import com.videobrowsing.honeysuckle.core.model.CdnProbeResult

/** 复制到剪贴板的纯文本报告;只含 CDN host 与轨道参数,不含任何带签名的完整地址 */
fun DiagnosticsReport.toPlainText(): String {
    val builder = StringBuilder()
    builder.appendLine("金银花 · 播放诊断报告")
    appendHeader(builder)
    appendConclusion(builder)
    appendPrefs(builder)
    appendFetchSummary(builder)
    appendSelection(builder)
    appendTrackDetails(builder)
    appendProbes(builder)
    builder.appendLine("隐私说明: 报告不含带签名的完整媒体 URL，只包含 CDN 域名与轨道参数。")
    return builder.toString().trimEnd()
}

private fun DiagnosticsReport.appendHeader(builder: StringBuilder) {
    builder.appendLine("BV 号: $bvid")
    if (title.isNotBlank()) builder.appendLine("标题: $title")
    val cidText = cid?.let { " (cid=$it)" }.orEmpty()
    if (partLabel != null || cid != null) builder.appendLine("分 P: ${partLabel ?: "-"}$cidText")
    accessNote?.let { builder.appendLine("权限/试看: $it") }
}

private fun DiagnosticsReport.appendConclusion(builder: StringBuilder) {
    val narrative = narrativeOf(this)
    builder.appendLine("结论: ${category.displayName()}")
    builder.appendLine("概述: ${narrative.title}")
    builder.appendLine("说明: ${narrative.summary}")
    narrative.advice?.let { builder.appendLine("建议: $it") }
    failedStage?.let { builder.appendLine("失败阶段: $it") }
    errorMessage?.let { builder.appendLine("错误文案: $it") }
}

private fun DiagnosticsReport.appendPrefs(builder: StringBuilder) {
    val snapshot = prefs ?: return
    builder.appendLine("【本机设置】")
    builder.appendLine("默认清晰度: ${snapshot.defaultQuality.displayName}")
    val codecs = snapshot.codecPreference.joinToString("、") { it.displayName }
    builder.appendLine("视频编码设置: $codecs")
    builder.appendLine("备用 CDN: ${if (snapshot.backupCdnEnabled) "开" else "关"}")
    builder.appendLine("优先非 PCDN 节点: ${if (snapshot.preferNonPcdnEnabled) "开" else "关"}")
}

private fun DiagnosticsReport.appendFetchSummary(builder: StringBuilder) {
    val snapshot = inspection ?: return
    builder.appendLine("【取流结果】")
    val dash = if (snapshot.hasDash) "有" else "无"
    val preview = if (snapshot.isPreview) "是" else "否"
    builder.appendLine("DASH 节点: $dash；时长: ${formatDurationMs(snapshot.durationMs)}；试看: $preview")
    builder.appendLine("平台推荐编码: ${codecDisplay(snapshot.videoCodecid)}")
    builder.appendLine("视频轨: 原始 ${snapshot.videos.size} 条，通过 URL 校验 ${snapshot.acceptedVideoCount} 条")
    builder.appendLine("音频轨: 原始 ${snapshot.audios.size} 条，通过 URL 校验 ${snapshot.acceptedAudioCount} 条")
}

private fun DiagnosticsReport.appendSelection(builder: StringBuilder) {
    val result = diagnosis ?: return
    builder.appendLine("【选轨推演】")
    builder.appendLine(
        "默认档位: ${result.defaultTier.displayName}；换算档位: " +
            "${result.resolvedQualityLabel} (id=${result.resolvedQualityId})",
    )
    val preferred = result.codecPreference.joinToString(" -> ") { it.displayName }
    builder.appendLine("编码偏好: $preferred")
    val primary = if (result.primaryCategory == DiagnosisCategory.OK) {
        "成功"
    } else {
        "失败（${result.primaryCategory.displayName()}）"
    }
    builder.appendLine("默认路径结果: $primary")
    result.selected?.let { selection ->
        appendSelectedTracks(builder, result, selection.video, selection.audio)
    }
    builder.appendLine("清晰度档位可用性:")
    result.qualityChecks.forEach { check ->
        val mark = if (check.qualityId == result.resolvedQualityId) "（当前）" else ""
        val status = check.failure?.let { "不可用 · ${it.displayName()}" } ?: "可用"
        builder.appendLine(
            "  - ${check.label}$mark: 候选 ${check.candidateCount}/${check.trackCount} 条 · $status",
        )
    }
}

private fun DiagnosticsReport.appendProbes(builder: StringBuilder) {
    builder.appendLine("【CDN 探测 (Range: bytes=0-1023)】")
    val empty = videoProbe == null && audioProbe == null &&
        videoCandidates.isEmpty() && audioCandidates.isEmpty()
    if (empty) {
        builder.appendLine("未执行：没有通过 URL 校验的轨道")
        return
    }
    appendProbeGroup(builder, "视频", videoProbeHost, videoProbe, videoCandidates)
    appendProbeGroup(builder, "音频", audioProbeHost, audioProbe, audioCandidates)
}

private fun appendProbeGroup(
    builder: StringBuilder,
    kind: String,
    primaryHost: String?,
    primaryProbe: CdnProbeResult?,
    candidates: List<CdnCandidateProbe>,
) {
    if (candidates.isEmpty()) {
        appendProbeLine(builder, "${kind}主轨", primaryHost, primaryProbe)
        return
    }
    var backupIndex = 0
    candidates.forEach { candidate ->
        val label = if (candidate.backup) {
            backupIndex += 1
            "${kind}备用 $backupIndex"
        } else {
            "${kind}主轨"
        }
        appendProbeLine(builder, label, candidate.host, candidate.probe)
    }
}

private fun appendProbeLine(builder: StringBuilder, label: String, host: String?, probe: CdnProbeResult?) {
    val hostText = host?.takeIf { it.isNotBlank() } ?: "未知 host"
    val result = probe?.let { probeSummary(it) } ?: "未执行"
    builder.appendLine("$label ($hostText): $result")
}
