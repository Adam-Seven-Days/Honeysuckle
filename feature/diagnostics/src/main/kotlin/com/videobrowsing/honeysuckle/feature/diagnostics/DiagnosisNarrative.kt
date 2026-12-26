package com.videobrowsing.honeysuckle.feature.diagnostics

/** 归因结论 → 一句标题、一段现场描述、一条下一步建议 */
fun narrativeOf(report: DiagnosticsReport): DiagnosisNarrative = when (report.category) {
    DiagnosisCategory.OK -> okNarrative(report)

    DiagnosisCategory.NETWORK -> networkNarrative(report)

    DiagnosisCategory.PLATFORM_API -> platformNarrative(report)

    DiagnosisCategory.CDN_FILTER -> cdnFilterNarrative(report)

    DiagnosisCategory.DECODER,
    DiagnosisCategory.CODEC_SETTING,
    DiagnosisCategory.QUALITY_SELECTION,
    -> selectionNarrative(report, report.category)

    DiagnosisCategory.AUDIO_MISSING -> audioMissingNarrative()
}

private fun okNarrative(report: DiagnosticsReport): DiagnosisNarrative {
    val videoReachable = probesAnyReachable(report.videoCandidates, report.videoProbe)
    val audioReachable = probesAnyReachable(report.audioCandidates, report.audioProbe)
    val probed = videoReachable || audioReachable
    val backupSaved = probesBackupReachable(report.videoCandidates, report.videoProbe) ||
        probesBackupReachable(report.audioCandidates, report.audioProbe)
    val probeClause = when {
        backupSaved -> "，主地址探测失败但备用节点可达，播放时会自动切换"
        probed -> "，CDN 主轨 1KB 探测也成功"
        else -> ""
    }
    return DiagnosisNarrative(
        title = "本次取流与选轨链路正常",
        summary = "平台下发、本机 CDN 域名校验、解码探测与选轨规则均未阻断$probeClause。",
        advice = "若播放页仍提示不可用，可重新检测对照；平台每次下发的清晰度/轨道集合可能随账号、风控或 CDN 分配变化。",
    )
}

private fun platformNarrative(report: DiagnosticsReport): DiagnosisNarrative {
    val stage = report.failedStage
    if (stage != null) {
        return DiagnosisNarrative(
            title = "平台接口返回异常",
            summary = "在「$stage」阶段平台返回异常：${report.errorMessage ?: "接口数据不可用"}。",
            advice = "稍后重试；若持续出现，检查视频是否下架、是否需要登录，或账号是否触发平台风控。",
        )
    }
    val inspection = report.inspection
    val detail = when {
        inspection == null -> "平台没有返回可取流的响应。"
        !inspection.hasDash -> "playurl 返回中没有 dash 节点，平台可能把取流降级成 durl 单文件或接口形状发生变化。"
        else -> "playurl 返回了 dash，但 dash.video 为空，平台没有下发视频轨（常见于风控、权限或试看限制）。"
    }
    return DiagnosisNarrative(
        title = "平台接口没有给出可用视频轨",
        summary = detail,
        advice = "稍后重试或登录后再试；若报告里「是否试看」为是，需先解决账号/付费权限。",
    )
}

private fun cdnFilterNarrative(report: DiagnosticsReport): DiagnosisNarrative {
    val inspection = report.inspection
    val videoRejected = inspection != null && inspection.acceptedVideoCount == 0
    val rejected = when {
        inspection == null -> emptyList()
        videoRejected -> inspection.videos
        else -> inspection.audios
    }
    val hosts = rejected
        .filterNot { it.accepted }
        .map { it.host.ifBlank { "未知域名" } }
        .distinct()
        .let { if (it.isEmpty()) "未知域名" else it.joinToString("、") }
    val rawCount = when {
        inspection == null -> 0
        videoRejected -> inspection.videos.size
        else -> inspection.audios.size
    }
    val kind = if (videoRejected) "视频轨" else "音频轨"
    return DiagnosisNarrative(
        title = "本机白名单拦掉了平台下发的 $kind",
        summary = "平台下发了 $rawCount 条$kind，但主地址的 CDN 域名（$hosts）不在本机白名单里，全部被过滤；" +
            "播放器因此拿不到候选轨，并提示「当前清晰度不可用」。",
        advice = "这不是网络或账号问题，而是客户端 CDN 域名白名单没有覆盖平台分配的新域名；请复制报告反馈。",
    )
}

private fun selectionNarrative(report: DiagnosticsReport, category: DiagnosisCategory): DiagnosisNarrative {
    val diagnosis = report.diagnosis
    return when {
        diagnosis == null -> DiagnosisNarrative("选轨失败", "没有可用的选轨推演结果。", null)

        diagnosis.primaryCategory == DiagnosisCategory.OK -> {
            val failing = diagnosis.qualityChecks.filter { it.failure != null }
            val list = failing.joinToString("、") { "${it.label}（${it.failure?.displayName() ?: "不可用"}）" }
            DiagnosisNarrative(
                title = "${category.displayName()}（部分清晰度不可用）",
                summary = "默认档位「${diagnosis.resolvedQualityLabel}」能选出轨道；但以下清晰度档没有可播候选：$list。" +
                    "在播放页切到这些档位时会触发「当前清晰度不可用」。",
                advice = adviceForSelection(category),
            )
        }

        else -> DiagnosisNarrative(
            title = selectionTitle(category),
            summary = selectionSummary(category, diagnosis, report),
            advice = adviceForSelection(category),
        )
    }
}

private fun selectionTitle(category: DiagnosisCategory): String = when (category) {
    DiagnosisCategory.DECODER -> "当前档位没有本机可解码的轨道"
    DiagnosisCategory.CODEC_SETTING -> "当前勾选的视频编码与轨道不匹配"
    else -> "当前清晰度没有可用候选轨"
}

private fun selectionSummary(
    category: DiagnosisCategory,
    diagnosis: PlaybackDiagnosis,
    report: DiagnosticsReport,
): String {
    val tierLabel = diagnosis.resolvedQualityLabel
    return when (category) {
        DiagnosisCategory.DECODER -> {
            val codecs = report.diagnosis?.videoVerdicts
                ?.filter { it.track.accepted && it.decodable == false }
                ?.map { codecDisplay(it.track.codecid) }
                ?.distinct()
                ?.joinToString("、")
                ?.ifBlank { "未知" }
            "当前档位「$tierLabel」的候选轨（$codecs）被本机 MediaCodec 探测判定为不可解码。"
        }

        DiagnosisCategory.CODEC_SETTING -> {
            val selected = diagnosis.codecPreference.joinToString("、") { it.displayName }
            val available = report.diagnosis?.videoVerdicts
                ?.filter { it.track.accepted && it.decodable == true }
                ?.map { codecDisplay(it.track.codecid) }
                ?.distinct()
                ?.joinToString("、")
                ?.ifBlank { "无" }
            "当前档位「$tierLabel」有可解码轨道，但平台实际编码（$available）与设置里勾选的编码（$selected）" +
                "没有交集，选轨被编码偏好过滤为空。"
        }

        else ->
            "默认档位「${diagnosis.defaultTier.displayName}」换算出的清晰度" +
                "（$tierLabel，id=${diagnosis.resolvedQualityId}）在平台返回的轨道里没有可播候选。"
    }
}

private fun adviceForSelection(category: DiagnosisCategory): String = when (category) {
    DiagnosisCategory.DECODER -> "在播放页换一个清晰度避开不支持的编码；若设备缺少 HEVC/AV1 解码器，请优先选择 AVC 轨。"
    DiagnosisCategory.CODEC_SETTING -> "到「我的 → 应用设置 → 播放 → 视频编码」勾选平台实际下发的编码（如 AVC），或勾选更多编码后重试。"
    else -> "把默认清晰度改为自动，或在播放页手动切换其他清晰度后重试。"
}

private fun audioMissingNarrative(): DiagnosisNarrative = DiagnosisNarrative(
    title = "平台没有返回音频轨",
    summary = "视频轨可以选出候选，但平台返回的 dash.audio 为空，凑不齐可播放的音视频一对。",
    advice = "常见于平台风控降级、试看或接口返回不完整；稍后重试或登录后再试。",
)
