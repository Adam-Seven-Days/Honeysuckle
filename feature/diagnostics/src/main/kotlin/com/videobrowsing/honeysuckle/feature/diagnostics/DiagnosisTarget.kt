package com.videobrowsing.honeysuckle.feature.diagnostics

/** 用户输入里解析出的检测目标:BV 号 + 可选的分 P 序号(默认 1) */
data class DiagnosisTarget(val bvid: String, val part: Int)

private val BVID_PATTERN = Regex("BV[0-9A-Za-z]{10}")
private val PART_PATTERN = Regex("[?&]p=(\\d+)")
private const val DEFAULT_PART = 1

/**
 * 接受裸 BV 号或整段视频链接。
 *
 * BV 号用不锚定的 `find` 提取,与 `VideoViewApi` 的入参口径一致,因此复制来的分享文案也能识别;
 * 链接里带 `?p=2` 时顺带定位到对应分 P。
 */
fun parseDiagnosisTarget(raw: String): DiagnosisTarget? {
    val trimmed = raw.trim()
    val bvid = BVID_PATTERN.find(trimmed)?.value ?: return null
    val part = PART_PATTERN.find(trimmed)
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
        ?.takeIf { it > 0 }
        ?: DEFAULT_PART
    return DiagnosisTarget(bvid = bvid, part = part)
}
