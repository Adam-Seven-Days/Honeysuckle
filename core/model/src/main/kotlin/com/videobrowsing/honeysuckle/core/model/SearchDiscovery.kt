package com.videobrowsing.honeysuckle.core.model

/**
 * 搜索发现(搜索推荐)的一条推荐词。
 *
 * [keyword] 是点下去真正提交给搜索接口的词;[showName] 是平台建议展示的完整文字,
 * 可能比词本身多几个字(例如带话题后缀)。展示时优先用 [showName],为空再退回 [keyword]。
 */
data class SearchDiscoveryItem(
    val keyword: String,
    val showName: String = "",
) {
    /** 屏上要念的那一行字 */
    val displayText: String get() = showName.ifBlank { keyword }
}
