@file:Suppress("TooManyFunctions") // 诊断页按结论/设置/取流/档位/探测/轨明细各一张卡拆 Composable,合并会变成巨型函数

package com.videobrowsing.honeysuckle.feature.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.videobrowsing.honeysuckle.core.designsystem.component.HsySectionCard
import com.videobrowsing.honeysuckle.core.designsystem.component.HsyTopBar
import com.videobrowsing.honeysuckle.core.designsystem.icon.HsyIcons
import com.videobrowsing.honeysuckle.core.designsystem.theme.Hsy
import com.videobrowsing.honeysuckle.core.designsystem.ui.Button
import com.videobrowsing.honeysuckle.core.designsystem.ui.CircularProgressIndicator
import com.videobrowsing.honeysuckle.core.designsystem.ui.Icon
import com.videobrowsing.honeysuckle.core.designsystem.ui.OutlinedTextField
import com.videobrowsing.honeysuckle.core.designsystem.ui.Text
import com.videobrowsing.honeysuckle.core.model.CdnProbeResult
import com.videobrowsing.honeysuckle.core.model.MediaTrack
import com.videobrowsing.honeysuckle.core.model.PlayUrlInspection
import com.videobrowsing.honeysuckle.core.model.PlayUrlTrackInspection

@Composable
fun PlaybackDiagnosticsScreen(
    viewModel: PlaybackDiagnosticsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Hsy.colors.surface)
            .verticalScroll(rememberScrollState()),
    ) {
        HsyTopBar(title = "播放诊断", onBack = onBack)

        state.message?.let { message ->
            Text(
                text = message,
                style = Hsy.typography.bodySmall,
                color = Hsy.colors.accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        InputSection(state = state, onInputChange = viewModel::onInputChange, onStart = viewModel::onStart)
        if (state.running) LoadingSection()

        val report = state.report
        if (report != null) {
            ReportContent(
                report = report,
                onCopy = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(
                        ClipData.newPlainText("金银花播放诊断", report.toPlainText()),
                    )
                    viewModel.onReportCopied()
                },
            )
        } else if (!state.running) {
            CheckListCard()
        }

        Box(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun InputSection(state: PlaybackDiagnosticsUiState, onInputChange: (String) -> Unit, onStart: () -> Unit) {
    HsySectionCard(title = "检测对象") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            OutlinedTextField(
                value = state.input,
                onValueChange = onInputChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.running,
                singleLine = true,
                label = {
                    Text(
                        text = "BV 号或视频链接",
                        style = Hsy.typography.labelMedium,
                        color = Hsy.colors.onSurfaceVariant,
                    )
                },
                placeholder = {
                    Text(
                        text = "例如 BV1GJ411x7h7 或视频链接",
                        style = Hsy.typography.bodyMedium,
                        color = Hsy.colors.onSurfaceVariant,
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (!state.running) onStart() }),
                isError = state.inputError != null,
            )
            state.inputError?.let { error ->
                Text(
                    text = error,
                    style = Hsy.typography.bodySmall,
                    color = Hsy.colors.error,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Text(
                text = "检测会请求视频详情、一次 playurl，并对选中音视频轨的主地址与备用地址做 1KB Range 探测" +
                    "（每轨最多 5 个地址）；报告只显示 CDN 域名和轨道参数，不显示带签名的完整地址。",
                style = Hsy.typography.bodySmall,
                color = Hsy.colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(modifier = Modifier.padding(top = 12.dp)) {
                Button(onClick = onStart, enabled = !state.running && state.input.isNotBlank()) {
                    Text(
                        text = if (state.running) "检测中…" else "开始检测",
                        style = Hsy.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingSection() {
    HsySectionCard(title = "检测中") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator()
            Text(
                text = "正在获取视频详情、播放地址并探测 CDN…",
                style = Hsy.typography.bodyMedium,
                color = Hsy.colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CheckListCard() {
    HsySectionCard(title = "会检查什么") {
        BulletRow("网络", "视频详情、playurl 是否请求成功，以及 CDN 主地址与备用地址 1KB Range 探测")
        BulletRow("平台接口", "是否返回 DASH、视频/音频轨数量、平台推荐编码与试看标记")
        BulletRow("CDN 域名过滤", "平台下发的地址是否通过协议与 host 白名单校验")
        BulletRow("本机解码 / 编码设置", "MediaCodec 解码探测，以及勾选编码与轨道编码是否匹配")
        BulletRow("清晰度选择逻辑", "按线上同一套选轨规则，逐档推演能否挑出音视频一对")
    }
}

@Composable
private fun BulletRow(title: String, description: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 7.dp),
    ) {
        Text(text = title, style = Hsy.typography.titleSmall, color = Hsy.colors.onSurface)
        Text(
            text = description,
            style = Hsy.typography.bodySmall,
            color = Hsy.colors.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun ReportContent(report: DiagnosticsReport, onCopy: () -> Unit) {
    DetectionNarrativeCard(report)
    VideoInfoCard(report)
    report.inspection?.let { inspection ->
        FetchAndSelectionCard(report, inspection)
        QualityChecksCard(report)
        ProbeCard(report)
        VideoTracksCard(inspection, report.diagnosis)
        AudioTracksCard(inspection, report.diagnosis)
    }
    CopyCard(onCopy)
}

@Composable
private fun DetectionNarrativeCard(report: DiagnosticsReport) {
    val narrative = narrativeOf(report)
    val ok = report.category == DiagnosisCategory.OK
    val tint = if (ok) Hsy.colors.accent else Hsy.colors.error
    HsySectionCard(title = "诊断结论") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (ok) HsyIcons.check else HsyIcons.warning,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = tint,
                )
                Text(
                    text = report.category.displayName(),
                    style = Hsy.typography.titleMedium,
                    color = tint,
                )
            }
            Text(text = narrative.title, style = Hsy.typography.titleSmall, color = Hsy.colors.onSurface)
            Text(text = narrative.summary, style = Hsy.typography.bodyMedium, color = Hsy.colors.onSurface)
            narrative.advice?.let { advice ->
                Text(
                    text = "建议：$advice",
                    style = Hsy.typography.bodyMedium,
                    color = Hsy.colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun VideoInfoCard(report: DiagnosticsReport) {
    HsySectionCard(title = "视频与本机设置") {
        InfoRow(label = "BV 号", value = report.bvid)
        if (report.title.isNotBlank()) InfoRow(label = "标题", value = report.title)
        if (report.cid != null) {
            val part = report.partLabel?.takeIf { it.isNotBlank() } ?: "分 P"
            InfoRow(label = "分 P", value = "$part · cid=${report.cid}")
        }
        report.accessNote?.let { InfoRow(label = "权限 / 试看", value = it) }
        report.prefs?.let { prefs ->
            val resolved = report.diagnosis?.let { "（本次换算：${it.resolvedQualityLabel}）" }.orEmpty()
            InfoRow(label = "默认清晰度", value = "${prefs.defaultQuality.displayName}$resolved")
            val codecs = prefs.codecPreference.joinToString("、") { it.displayName }
            InfoRow(label = "视频编码设置", value = codecs)
            InfoRow(
                label = "备用 CDN",
                value = if (prefs.backupCdnEnabled) "开（主地址失败时尝试备用节点）" else "关",
            )
            InfoRow(
                label = "优先非 PCDN 节点",
                value = if (prefs.preferNonPcdnEnabled) "开（有常规节点时优先常规节点）" else "关",
            )
        }
        report.failedStage?.let { InfoRow(label = "失败阶段", value = "$it：${report.errorMessage.orEmpty()}") }
    }
}

@Composable
private fun FetchAndSelectionCard(report: DiagnosticsReport, inspection: PlayUrlInspection) {
    val diagnosis = report.diagnosis
    HsySectionCard(title = "取流与选轨") {
        val dash = if (inspection.hasDash) "有" else "无"
        val preview = if (inspection.isPreview) "是" else "否"
        InfoRow(
            label = "DASH 节点",
            value = "$dash · 时长 ${formatDurationMs(inspection.durationMs)} · 试看 $preview",
        )
        InfoRow(
            label = "视频轨",
            value = "原始 ${inspection.videos.size} 条，通过 URL 校验 ${inspection.acceptedVideoCount} 条",
        )
        InfoRow(
            label = "音频轨",
            value = "原始 ${inspection.audios.size} 条，通过 URL 校验 ${inspection.acceptedAudioCount} 条",
        )
        InfoRow(label = "平台推荐编码", value = codecDisplay(inspection.videoCodecid))
        if (diagnosis != null) {
            val primary = if (diagnosis.primaryCategory == DiagnosisCategory.OK) {
                "成功"
            } else {
                "失败（${diagnosis.primaryCategory.displayName()}）"
            }
            InfoRow(
                label = "默认路径",
                value = "${diagnosis.defaultTier.displayName} → ${diagnosis.resolvedQualityLabel} · $primary",
            )
            diagnosis.selected?.let { selected ->
                val videoHost = diagnosis.videoVerdicts.firstOrNull { it.selected }?.track?.host ?: "未知"
                InfoRow(
                    label = "选中视频",
                    value = "${videoLabel(selected.video)} · host=$videoHost",
                )
                val audioHost = inspection.audios
                    .firstOrNull { it.acceptedUrl == selected.audio.url }
                    ?.host
                    ?: "未知"
                InfoRow(
                    label = "选中音频",
                    value = "${audioBrief(selected.audio)} · host=$audioHost",
                )
            }
            val rejected = diagnosis.videoVerdicts.count { it.track.accepted && it.decodable == false }
            if (rejected > 0) InfoRow(label = "解码拒收", value = "$rejected 条通过 URL 校验的视频轨不可解码")
        }
    }
}

@Composable
private fun QualityChecksCard(report: DiagnosticsReport) {
    val diagnosis = report.diagnosis ?: return
    HsySectionCard(title = "清晰度档位可用性") {
        diagnosis.qualityChecks.forEach { check ->
            val current = if (check.qualityId == diagnosis.resolvedQualityId) "（当前）" else ""
            val status = check.failure?.let { "不可用 · ${it.displayName()}" } ?: "可用"
            InfoRow(
                label = "${check.label}$current",
                value = "候选 ${check.candidateCount}/${check.trackCount} 条 · $status",
                emphasize = check.failure != null,
            )
        }
    }
}

@Composable
private fun ProbeCard(report: DiagnosticsReport) {
    HsySectionCard(title = "CDN 探测（1KB Range）") {
        val noCandidates = report.videoProbe == null && report.audioProbe == null &&
            report.videoCandidates.isEmpty() && report.audioCandidates.isEmpty()
        if (noCandidates) {
            HintRow("没有通过 URL 校验的音视频轨，未执行探测")
            return@HsySectionCard
        }
        ProbeGroup(
            kind = "视频",
            primaryHost = report.videoProbeHost,
            primaryProbe = report.videoProbe,
            candidates = report.videoCandidates,
        )
        ProbeGroup(
            kind = "音频",
            primaryHost = report.audioProbeHost,
            primaryProbe = report.audioProbe,
            candidates = report.audioCandidates,
        )
    }
}

@Composable
private fun ProbeGroup(
    kind: String,
    primaryHost: String?,
    primaryProbe: CdnProbeResult?,
    candidates: List<CdnCandidateProbe>,
) {
    if (candidates.isEmpty()) {
        primaryProbe?.let { probe -> ProbeRow(label = "${kind}主轨", host = primaryHost, probe = probe) }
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
        ProbeRow(label = label, host = candidate.host, probe = candidate.probe)
    }
}

@Composable
private fun ProbeRow(label: String, host: String?, probe: CdnProbeResult) {
    val hostText = host?.takeIf { it.isNotBlank() } ?: "未知 host"
    val color = if (probe.reachable) Hsy.colors.onSurface else Hsy.colors.error
    InfoRow(label = "$label（$hostText）", value = probeSummary(probe), valueColor = color)
}

@Composable
private fun VideoTracksCard(inspection: PlayUrlInspection, diagnosis: PlaybackDiagnosis?) {
    if (inspection.videos.isEmpty()) {
        HsySectionCard(title = "视频轨明细") { HintRow("平台未下发视频轨") }
        return
    }
    HsySectionCard(title = "视频轨明细（${inspection.videos.size}）") {
        inspection.videos.forEachIndexed { index, raw ->
            if (index > 0) TrackDivider()
            val verdict = diagnosis?.videoVerdicts?.getOrNull(index)
            VideoTrackItem(raw, verdict)
        }
    }
}

@Composable
private fun VideoTrackItem(raw: PlayUrlTrackInspection, verdict: VideoTrackVerdict?) {
    val selected = verdict?.selected == true
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = videoTrackTitle(raw),
                style = Hsy.typography.bodyMedium,
                color = Hsy.colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (selected) Text("已选中", style = Hsy.typography.labelSmall, color = Hsy.colors.accent)
        }
        Text(
            text = "${raw.widthPx}x${raw.heightPx} · ${formatBitrate(raw.bandwidthBps)} · host=${hostText(raw.host)}",
            style = Hsy.typography.bodySmall,
            color = Hsy.colors.onSurfaceVariant,
        )
        val failed = !raw.accepted || verdict?.decodable == false || verdict?.codecAllowed == false
        Text(
            text = videoTrackStatus(raw, verdict),
            style = Hsy.typography.bodySmall,
            color = if (failed) Hsy.colors.error else Hsy.colors.onSurfaceVariant,
        )
        if (raw.backupHosts.isNotEmpty()) {
            Text(
                text = "备用 host：${raw.backupHosts.joinToString("、")}",
                style = Hsy.typography.bodySmall,
                color = Hsy.colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AudioTracksCard(inspection: PlayUrlInspection, diagnosis: PlaybackDiagnosis?) {
    if (inspection.audios.isEmpty()) {
        HsySectionCard(title = "音频轨明细") { HintRow("平台未下发音频轨") }
        return
    }
    HsySectionCard(title = "音频轨明细（${inspection.audios.size}）") {
        val selectedUrl = diagnosis?.selected?.audio?.url
        inspection.audios.forEachIndexed { index, raw ->
            if (index > 0) TrackDivider()
            AudioTrackItem(raw, selected = selectedUrl != null && raw.acceptedUrl == selectedUrl)
        }
    }
}

@Composable
private fun AudioTrackItem(raw: PlayUrlTrackInspection, selected: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "音频 ${raw.qualityId} · ${codecDisplay(raw.codecid, raw.codecs)}",
                style = Hsy.typography.bodyMedium,
                color = Hsy.colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (selected) Text("已选中", style = Hsy.typography.labelSmall, color = Hsy.colors.accent)
        }
        Text(
            text = "${formatBitrate(raw.bandwidthBps)} · host=${hostText(raw.host)}",
            style = Hsy.typography.bodySmall,
            color = Hsy.colors.onSurfaceVariant,
        )
        val status = if (raw.accepted) {
            "URL 校验通过"
        } else {
            "URL 校验：${raw.urlIssue.displayName()}"
        }
        Text(
            text = status,
            style = Hsy.typography.bodySmall,
            color = if (raw.accepted) Hsy.colors.onSurfaceVariant else Hsy.colors.error,
        )
        if (raw.backupHosts.isNotEmpty()) {
            Text(
                text = "备用 host：${raw.backupHosts.joinToString("、")}",
                style = Hsy.typography.bodySmall,
                color = Hsy.colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CopyCard(onCopy: () -> Unit) {
    HsySectionCard(title = "导出") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(
                text = "复制诊断报告可发给开发者定位；报告中只包含 CDN 域名与轨道参数。",
                style = Hsy.typography.bodySmall,
                color = Hsy.colors.onSurfaceVariant,
            )
            Row(modifier = Modifier.padding(top = 10.dp)) {
                Button(onClick = onCopy) {
                    Text(text = "复制诊断报告", style = Hsy.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    emphasize: Boolean = false,
    valueColor: Color = Hsy.colors.onSurface,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Text(text = label, style = Hsy.typography.labelMedium, color = Hsy.colors.onSurfaceVariant)
        Text(
            text = value,
            style = Hsy.typography.bodyMedium,
            color = if (emphasize) Hsy.colors.error else valueColor,
            modifier = Modifier.padding(top = 1.dp),
        )
    }
}

@Composable
private fun HintRow(text: String) {
    Text(
        text = text,
        style = Hsy.typography.bodyMedium,
        color = Hsy.colors.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun TrackDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(1.dp)
            .background(Hsy.colors.outlineVariant),
    )
}

private fun videoTrackTitle(raw: PlayUrlTrackInspection): String {
    val height = if (raw.heightPx > 0) "${raw.heightPx}P" else "未知档位"
    return "$height · ${codecDisplay(raw.codecid, raw.codecs)}"
}

private fun videoTrackStatus(raw: PlayUrlTrackInspection, verdict: VideoTrackVerdict?): String {
    if (!raw.accepted) return "URL 校验：${raw.urlIssue.displayName()}"
    if (verdict == null) return "URL 校验通过"
    return "URL 校验通过 · 本机解码：${playableLabel(verdict.decodable)} · " +
        "编码偏好：${codecAllowedLabel(verdict.codecAllowed)}"
}

private fun videoLabel(track: MediaTrack): String {
    val height = if (track.heightPx > 0) "${track.heightPx}P" else "未知档位"
    return "$height ${codecDisplay(track.codecid, track.codecs)} · ${track.widthPx}x${track.heightPx} · " +
        formatBitrate(track.bandwidthBps)
}

private fun audioBrief(track: MediaTrack): String =
    "${codecDisplay(track.codecid, track.codecs)} · ${formatBitrate(track.bandwidthBps)}"

private fun hostText(host: String): String = host.ifBlank { "未知" }
