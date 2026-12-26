package com.videobrowsing.honeysuckle.core.network.url

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 平台 PCDN / 边缘中转节点的识别规则。
 *
 * 这些节点常由家宽或第三方边缘机房提供，前缀随地区、运营商、账号变化，所以按域名后缀或
 * 主机名里的 mcdn/pcdn 标记判断，不登记具体节点：
 *  - edge.mountaintoys.cn 系列（备案邮箱 @bilibili.com）；
 *  - mcdn.bilivideo.cn / .com 系列；
 *  - szbdyd.com 等第三方 PCDN。
 * 另外带 os=mcdn 参数的地址也是 PCDN 签名的中继地址（即便挂的是 upos 主域名）。
 */
private val PCDN_HOST_SUFFIXES = listOf(
    "mountaintoys.cn",
    "szbdyd.com",
    "smtcdns.net",
    "nexusedgeio.com",
)

/** 只看 host：是否属于 PCDN/边缘节点 */
fun isPcdnMediaHost(host: String): Boolean {
    val lower = host.lowercase()
    if (PCDN_HOST_SUFFIXES.any { lower == it || lower.endsWith(".$it") }) return true
    return lower.split('.').any { label -> label == "mcdn" || label == "pcdn" || label.startsWith("pcdn") }
}

/** 一条媒体地址是否属于 PCDN/边缘节点（host 或 os=mcdn 签名参数） */
fun isPcdnMediaUrl(raw: String): Boolean {
    val parsed = raw.toHttpUrlOrNull() ?: return false
    if (isPcdnMediaHost(parsed.host)) return true
    return parsed.queryParameter("os").equals("mcdn", ignoreCase = true)
}

/**
 * 同一条轨的候选地址排序：非 PCDN 地址排前面，同类之间保持平台原顺序。
 * 输入为主地址 + 备用地址；凭据校验由调用方在此之前完成。
 */
fun preferNonPcdnUrls(urls: List<String>): List<String> {
    val cleaned = urls.filter { it.isNotBlank() }.distinct()
    return cleaned.sortedBy { if (isPcdnMediaUrl(it)) 1 else 0 }
}
