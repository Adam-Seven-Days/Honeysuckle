package com.videobrowsing.honeysuckle.feature.diagnostics

import com.videobrowsing.honeysuckle.core.model.CdnProbeResult

/**
 * 按"主地址 + 备用地址 + 备用 CDN 开关"判断这条轨在播放器里是否真的会被卡住:
 *  - 主地址可达 → 不阻断;
 *  - 主地址失败但至少一条备用地址可达 → 只有开启「备用 CDN」才不阻断;
 *  - 所有地址都失败 → 阻断。
 * [candidates] 为空时退回旧口径,只看 [primaryProbe]。
 */
fun probesBlocked(
    candidates: List<CdnCandidateProbe>,
    primaryProbe: CdnProbeResult?,
    backupCdnEnabled: Boolean,
): Boolean {
    if (candidates.isEmpty()) return primaryProbe?.reachable == false
    val primary = candidates.firstOrNull { !it.backup }?.probe ?: primaryProbe
    if (primary?.reachable == true) return false
    val anyReachable = candidates.any { it.probe.reachable }
    return !anyReachable || !backupCdnEnabled
}

/** 选中轨的主地址与备用地址里是否至少有一个可达 */
fun probesAnyReachable(candidates: List<CdnCandidateProbe>, primaryProbe: CdnProbeResult?): Boolean =
    if (candidates.isNotEmpty()) candidates.any { it.probe.reachable } else primaryProbe?.reachable == true

/** 主地址探测失败,但至少一条备用地址可达(此时能否播取决于「备用 CDN」开关) */
fun probesBackupReachable(candidates: List<CdnCandidateProbe>, primaryProbe: CdnProbeResult?): Boolean =
    primaryProbe?.reachable == false && candidates.any { it.backup && it.probe.reachable }

/** 由选轨结论 + CDN 多地址探测结果得出最终归因;抽成纯函数便于单测 */
fun classifyCategory(
    diagnosis: PlaybackDiagnosis,
    videoCandidates: List<CdnCandidateProbe>,
    audioCandidates: List<CdnCandidateProbe>,
    backupCdnEnabled: Boolean,
): DiagnosisCategory {
    val base = diagnosis.overallCategory
    if (base != DiagnosisCategory.OK) return base
    val videoProbe = videoCandidates.firstOrNull { !it.backup }?.probe
    val audioProbe = audioCandidates.firstOrNull { !it.backup }?.probe
    val blocked = probesBlocked(videoCandidates, videoProbe, backupCdnEnabled) ||
        probesBlocked(audioCandidates, audioProbe, backupCdnEnabled)
    return if (blocked) DiagnosisCategory.NETWORK else DiagnosisCategory.OK
}
