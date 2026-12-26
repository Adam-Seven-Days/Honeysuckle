package com.videobrowsing.honeysuckle.feature.diagnostics

import com.videobrowsing.honeysuckle.core.model.CdnProbeResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiagnosticsReportTest {

    @Test
    fun parseBareBvid() {
        val target = parseDiagnosisTarget("BV1GJ411x7h7")
        assertEquals(DiagnosisTarget(bvid = "BV1GJ411x7h7", part = 1), target)
    }

    @Test
    fun parseSharedLinkWithPart() {
        val raw = "【标题】 https://www.bilibili.com/video/BV1GJ411x7h7/?p=3&share_source=copy"
        val target = parseDiagnosisTarget(raw)
        assertEquals(DiagnosisTarget(bvid = "BV1GJ411x7h7", part = 3), target)
    }

    @Test
    fun parseInvalidInputReturnsNull() {
        assertNull(parseDiagnosisTarget("https://www.bilibili.com/video/av12345"))
        assertNull(parseDiagnosisTarget("   "))
    }

    @Test
    fun sanitizeForDisplayHidesSignedUrlAndPath() {
        val raw = "Connect failed to https://upos-sz-mirrorcos.bilivideo.com/upgcxcode/secret.m4s?sign=abc"
        val sanitized = sanitizeForDisplay(raw)
        assertFalse(sanitized.contains("secret.m4s"))
        assertFalse(sanitized.contains("sign=abc"))
        assertTrue(sanitized.contains("upos-sz-mirrorcos.bilivideo.com"))
    }

    @Test
    fun plainTextReportDoesNotLeakSignedMediaUrls() {
        val video = videoTrack()
        val audio = audioTrack()
        val inspection = inspectionOf(
            videos = listOf(video),
            audios = listOf(audio),
            playback = playbackOf(
                videoTracks = listOf(video.toMedia()),
                audioTracks = listOf(audio.toMedia()),
            ),
        )
        val diagnosis = evaluatePlaybackDiagnosis(
            inspection = inspection,
            defaultQualityId = "1080p",
            videoCodecIds = setOf("avc"),
            isTrackPlayable = { true },
        )
        val report = DiagnosticsReport(
            bvid = "BV1GJ411x7h7",
            title = "测试视频",
            cid = 123L,
            partLabel = "P1 正片",
            prefs = DiagnosisPrefsSnapshot(
                defaultQuality = com.videobrowsing.honeysuckle.core.model.QualityTier.FULL_HD,
                codecIds = setOf("avc"),
                codecPreference = diagnosis.codecPreference,
                backupCdnEnabled = false,
            ),
            inspection = inspection,
            diagnosis = diagnosis,
            videoProbe = CdnProbeResult(reachable = true, httpStatus = 206, elapsedMs = 42L),
            audioProbe = CdnProbeResult(reachable = true, httpStatus = 206, elapsedMs = 35L),
            videoProbeHost = video.host,
            audioProbeHost = audio.host,
            category = DiagnosisCategory.OK,
        )

        val text = report.toPlainText()
        assertTrue(text.contains("结论: 未发现阻断"))
        assertTrue(text.contains("host=upos-sz-mirrorcos.bilivideo.com"))
        assertFalse(text.contains("sign=secret"))
        assertFalse(text.contains("video-80.m4s"))
        assertFalse(text.contains("audio.m4s"))
        assertFalse(text.contains("https://"))
    }

    @Test
    fun failedStageReportIsClassifiedAsNetwork() {
        val report = DiagnosticsReport(
            bvid = "BV1GJ411x7h7",
            failedStage = "获取视频详情",
            errorMessage = "网络连接失败",
            category = DiagnosisCategory.NETWORK,
        )
        val narrative = narrativeOf(report)
        assertEquals("请求没有到达平台或超时", narrative.title)
        assertTrue(report.toPlainText().contains("失败阶段: 获取视频详情"))
    }

    @Test
    fun formatBitrateAndDuration() {
        assertEquals("未知码率", formatBitrate(0L))
        assertEquals("192 kbps", formatBitrate(192_000L))
        assertEquals("2.0 Mbps", formatBitrate(2_000_000L))
        assertEquals("未知", formatDurationMs(0L))
        assertEquals("1:05", formatDurationMs(65_000L))
        assertEquals("1:01:05", formatDurationMs(3_665_000L))
    }
}
