package com.videobrowsing.honeysuckle.feature.diagnostics

internal fun networkNarrative(report: DiagnosticsReport): DiagnosisNarrative {
    val stage = report.failedStage
    if (stage != null) return stageNetworkNarrative(report, stage)
    val backupEnabled = report.prefs?.backupCdnEnabled ?: true
    val videoBlocked = probesBlocked(report.videoCandidates, report.videoProbe, backupEnabled)
    val audioBlocked = probesBlocked(report.audioCandidates, report.audioProbe, backupEnabled)
    return if (backupNodeReachable(report, videoBlocked, audioBlocked)) {
        backupDisabledNarrative(report, videoBlocked, audioBlocked)
    } else {
        allCdnFailedNarrative(report, videoBlocked, audioBlocked)
    }
}

private fun stageNetworkNarrative(report: DiagnosticsReport, stage: String): DiagnosisNarrative = DiagnosisNarrative(
    title = "请求没有到达平台或超时",
    summary = "在「$stage」阶段请求失败：${report.errorMessage ?: "网络异常"}。",
    advice = "检查网络、代理或 DNS 后重试；只影响单个视频时也可稍后再试，排除瞬时波动。",
)

private fun backupNodeReachable(report: DiagnosticsReport, videoBlocked: Boolean, audioBlocked: Boolean): Boolean {
    val videoSaved = videoBlocked && probesBackupReachable(report.videoCandidates, report.videoProbe)
    val audioSaved = audioBlocked && probesBackupReachable(report.audioCandidates, report.audioProbe)
    return videoSaved || audioSaved
}

private fun affectedKind(videoBlocked: Boolean, audioBlocked: Boolean): String = when {
    videoBlocked && audioBlocked -> "视频与音频"
    videoBlocked -> "视频"
    else -> "音频"
}

private fun blockedProbeOf(report: DiagnosticsReport, videoBlocked: Boolean): String {
    val probe = if (videoBlocked) report.videoProbe else report.audioProbe
    return probe?.let(::probeSummary) ?: "探测失败"
}

private fun backupDisabledNarrative(
    report: DiagnosticsReport,
    videoBlocked: Boolean,
    audioBlocked: Boolean,
): DiagnosisNarrative {
    val which = affectedKind(videoBlocked, audioBlocked)
    val candidates = if (videoBlocked) report.videoCandidates else report.audioCandidates
    return DiagnosisNarrative(
        title = "主 CDN 节点不可达，备用节点可用",
        summary = "${which}CDN 主轨 1KB 探测失败：${blockedProbeOf(report, videoBlocked)}；" +
            "同一轨的备用节点探测可达（共 ${candidates.size} 个候选地址）。选轨本身已经成功，" +
            "但设置里关闭了「备用 CDN」，播放器不会自动切换节点。",
        advice = "到「我的 → 应用设置 → 播放」开启「备用 CDN」后重试。",
    )
}

private fun failedCandidateCount(report: DiagnosticsReport, videoBlocked: Boolean, audioBlocked: Boolean): Int {
    val videoCount = if (videoBlocked) report.videoCandidates.size else 0
    val audioCount = if (audioBlocked) report.audioCandidates.size else 0
    return videoCount + audioCount
}

private fun allCdnFailedNarrative(
    report: DiagnosticsReport,
    videoBlocked: Boolean,
    audioBlocked: Boolean,
): DiagnosisNarrative {
    val which = affectedKind(videoBlocked, audioBlocked)
    val failedCount = failedCandidateCount(report, videoBlocked, audioBlocked)
    val candidateText = if (failedCount > 1) "主轨与 ${failedCount - 1} 个备用地址" else "主轨"
    return DiagnosisNarrative(
        title = "取流正常，但 CDN 节点不可达",
        summary = "${which}CDN $candidateText 1KB 探测均失败：${blockedProbeOf(report, videoBlocked)}。" +
            "选轨本身已经成功，问题发生在拉取媒体数据这一步。",
        advice = "切换网络或稍后重试（503 常是节点临时过载）；开启「备用 CDN」时，播放器会先换节点，再尝试其他候选轨。",
    )
}
