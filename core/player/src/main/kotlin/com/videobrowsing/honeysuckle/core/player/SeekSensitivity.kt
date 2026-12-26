package com.videobrowsing.honeysuckle.core.player

private const val FINE_SPAN_MS = 30_000L
private const val STANDARD_SPAN_MS = 60_000L
private const val FAST_SPAN_MS = 180_000L

/**
 * 横向拖动调节进度的灵敏度档位。
 *
 * 旧实现按"滑满一屏 = 整段视频时长"线性换算,半小时以上的视频轻扫几毫米就跳走几分钟,
 * 想微调到某个位置反而变得很难。这里改成按**滑满一屏对应的时间跨度**封顶,
 * 长视频用固定跨度换取精细度;短于跨度的视频仍按整段时长收口,不会出现拖不满的情况。
 *
 * 与其余档位同一持久化口径:[storageId] 是盘上的英文名,[displayName] 是屏上的中文。
 */
enum class SeekSensitivity(
    val storageId: String,
    val displayName: String,
    /** 滑满整个画面宽度对应的时间跨度上限;总时长更短时按总时长算 */
    val fullWidthSpanMs: Long,
) {
    FINE("fine", "精细", FINE_SPAN_MS),
    STANDARD("standard", "标准", STANDARD_SPAN_MS),
    FAST("fast", "快速", FAST_SPAN_MS),
    ;

    /** 这一把拖动实际换算的跨度:总时长超过档位上限就封顶,短于上限时就是整段时长 */
    fun spanMs(durationMs: Long): Long = durationMs.coerceAtLeast(0L).coerceAtMost(fullWidthSpanMs)

    companion object {
        val DEFAULT = STANDARD

        /** 认不出的存档(旧版本、手改)退标准档,不让一次坏值把横滑进度整个废掉 */
        fun fromStorageId(id: String): SeekSensitivity = entries.firstOrNull { it.storageId == id } ?: DEFAULT
    }
}
