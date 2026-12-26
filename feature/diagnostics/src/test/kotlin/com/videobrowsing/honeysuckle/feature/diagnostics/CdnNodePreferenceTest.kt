package com.videobrowsing.honeysuckle.feature.diagnostics

import com.videobrowsing.honeysuckle.core.network.url.isPcdnMediaUrl
import com.videobrowsing.honeysuckle.core.network.url.preferNonPcdnUrls
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CdnNodePreferenceTest {

    @Test
    fun pcdnHostsAndMcdnSignedUrlsAreRecognized() {
        listOf(
            "https://qd0a822c.edge.mountaintoys.cn:4483/upgcxcode/video.m4s?os=mcdn",
            "https://xy116x196x140x42xy.edge.mountaintoys.cn/video.m4s",
            "https://xy1.mcdn.bilivideo.cn:8082/video.m4s",
            "https://mcdn.bilivideo.com/video.m4s",
            "https://foo.szbdyd.com:9305/video.m4s",
            "https://upos-sz-mirrorcos.bilivideo.com/v1/resource/video.m4s?os=mcdn",
        ).forEach { url -> assertTrue(isPcdnMediaUrl(url), url) }

        listOf(
            "https://upos-sz-mirrorcos.bilivideo.com/upgcxcode/video.m4s?sign=abc",
            "https://cn-jxjj-ct-01-05.bilivideo.com/video.m4s",
            "https://upos-hz-mirrorcos.acgvideo.com/video.m4s",
        ).forEach { url -> assertFalse(isPcdnMediaUrl(url), url) }
    }

    @Test
    fun nonPcdnUrlsComeFirstAndKeepPlatformOrder() {
        val pcdnPrimary = "https://qd0a822c.edge.mountaintoys.cn:4483/video.m4s?os=mcdn"
        val regular1 = "https://upos-sz-mirrorcos.bilivideo.com/video.m4s?sign=a"
        val regular2 = "https://cn-jxjj-ct-01-05.bilivideo.com/video.m4s?sign=b"
        val pcdnBackup = "https://xy116x196x140x42xy.edge.mountaintoys.cn/video.m4s"

        val ordered = preferNonPcdnUrls(listOf(pcdnPrimary, regular1, regular2, pcdnBackup, regular1, ""))

        assertEquals(listOf(regular1, regular2, pcdnPrimary, pcdnBackup), ordered)
    }

    @Test
    fun allPcdnUrlsKeepPlatformOrder() {
        val first = "https://qd0a822c.edge.mountaintoys.cn/video.m4s"
        val second = "https://xy116x196x140x42xy.edge.mountaintoys.cn/video.m4s"
        assertEquals(listOf(first, second), preferNonPcdnUrls(listOf(first, second)))
    }
}
