package com.videobrowsing.honeysuckle.feature.diagnostics

import com.videobrowsing.honeysuckle.core.model.CdnProbeResult
import com.videobrowsing.honeysuckle.core.model.QualityTier
import com.videobrowsing.honeysuckle.core.model.VideoCodec
import com.videobrowsing.honeysuckle.core.network.url.MediaUrlStatus
import com.videobrowsing.honeysuckle.core.network.url.inspectMediaUrl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CdnProbeClassificationTest {

    @Test
    fun legacyAcgvideoHostIsAcceptedAndUnknownHostStillRejected() {
        val legacy = inspectMediaUrl("https://upos-hz-mirrorcos.acgvideo.com/upgcxcode/video.m4s?sign=abc")
        assertEquals(MediaUrlStatus.OK, legacy.status)
        assertEquals("upos-hz-mirrorcos.acgvideo.com", legacy.host)

        val unknown = inspectMediaUrl("https://evil.example.com/video.m4s")
        assertEquals(MediaUrlStatus.HOST_NOT_ALLOWED, unknown.status)
    }

    @Test
    fun mountaintoysEdgeHostsFromDiagnosticReportAreAccepted() {
        val hosts = listOf(
            "qd0a822c.edge.mountaintoys.cn",
            "xy116x196x140x42xy.edge.mountaintoys.cn",
            "xy120x222x159x48xy.edge.mountaintoys.cn",
            "xy116x196x140x38xy.edge.mountaintoys.cn",
        )
        hosts.forEach { host ->
            val check = inspectMediaUrl("http://$host/upgcxcode/video.m4s?os=mcdn")
            assertEquals(MediaUrlStatus.OK, check.status, host)
            assertEquals("https://$host/upgcxcode/video.m4s?os=mcdn", check.url, host)
        }

        val lookalike = inspectMediaUrl("https://mountaintoys.cn.evil.example.com/video.m4s")
        assertEquals(MediaUrlStatus.HOST_NOT_ALLOWED, lookalike.status)
        val suffixTrick = inspectMediaUrl("https://notmountaintoys.cn/video.m4s")
        assertEquals(MediaUrlStatus.HOST_NOT_ALLOWED, suffixTrick.status)
    }

    @Test
    fun backupReachableKeepsCategoryOkOnlyWhenBackupCdnEnabled() {
        val diagnosis = okDiagnosis()
        val candidates = listOf(
            candidate("upos-sz-mirrorcos.bilivideo.com", backup = false, reachable = false, status = 503),
            candidate("upos-sz-mirrorali.bilivideo.com", backup = true, reachable = true, status = 206),
        )

        assertEquals(
            DiagnosisCategory.OK,
            classifyCategory(diagnosis, candidates, emptyList(), backupCdnEnabled = true),
        )
        assertEquals(
            DiagnosisCategory.NETWORK,
            classifyCategory(diagnosis, candidates, emptyList(), backupCdnEnabled = false),
        )
    }

    @Test
    fun allCandidatesFailedIsNetworkAndNarrativeMentionsBackups() {
        val candidates = listOf(
            candidate("upos-sz-mirrorcos.bilivideo.com", backup = false, reachable = false, status = 503),
            candidate("upos-sz-mirrorali.bilivideo.com", backup = true, reachable = false, status = 503),
        )
        val report = DiagnosticsReport(
            bvid = "BV1GJ411x7h7",
            prefs = prefs(backupCdnEnabled = true),
            videoProbe = candidates.first().probe,
            videoCandidates = candidates,
            category = DiagnosisCategory.NETWORK,
        )
        val narrative = narrativeOf(report)
        assertEquals("取流正常，但 CDN 节点不可达", narrative.title)
        assertTrue(narrative.summary.contains("1 个备用地址"))
        assertTrue(narrative.summary.contains("503"))
    }

    @Test
    fun disabledBackupWithReachableBackupExplainsSetting() {
        val candidates = listOf(
            candidate("upos-sz-mirrorcos.bilivideo.com", backup = false, reachable = false, status = 503),
            candidate("upos-sz-mirrorali.bilivideo.com", backup = true, reachable = true, status = 206),
        )
        val report = DiagnosticsReport(
            bvid = "BV1GJ411x7h7",
            prefs = prefs(backupCdnEnabled = false),
            videoProbe = candidates.first().probe,
            videoCandidates = candidates,
            category = DiagnosisCategory.NETWORK,
        )
        val narrative = narrativeOf(report)
        assertEquals("主 CDN 节点不可达，备用节点可用", narrative.title)
        assertTrue(narrative.advice.orEmpty().contains("备用 CDN"))
    }

    @Test
    fun backupReachableWithSettingOnNarratesAutoSwitch() {
        val candidates = listOf(
            candidate("upos-sz-mirrorcos.bilivideo.com", backup = false, reachable = false, status = 503),
            candidate("upos-sz-mirrorali.bilivideo.com", backup = true, reachable = true, status = 206),
        )
        val report = DiagnosticsReport(
            bvid = "BV1GJ411x7h7",
            prefs = prefs(backupCdnEnabled = true),
            videoProbe = candidates.first().probe,
            videoCandidates = candidates,
            category = DiagnosisCategory.OK,
        )
        val narrative = narrativeOf(report)
        assertTrue(narrative.summary.contains("备用节点可达"))
        assertTrue(narrative.summary.contains("自动切换"))
    }

    private fun candidate(host: String, backup: Boolean, reachable: Boolean, status: Int) = CdnCandidateProbe(
        host = host,
        backup = backup,
        probe = CdnProbeResult(
            reachable = reachable,
            httpStatus = status,
            elapsedMs = 130L,
            error = if (reachable) null else "HTTP $status Service Unavailable",
        ),
    )

    private fun okDiagnosis(): PlaybackDiagnosis {
        val video = videoTrack()
        val audio = audioTrack()
        val inspection = inspectionOf(
            videos = listOf(video),
            audios = listOf(audio),
            playback = playbackOf(videoTracks = listOf(video.toMedia()), audioTracks = listOf(audio.toMedia())),
        )
        return evaluatePlaybackDiagnosis(
            inspection = inspection,
            defaultQualityId = "1080p",
            videoCodecIds = setOf(VideoCodec.AVC.storageId),
            isTrackPlayable = { true },
        )
    }

    private fun prefs(backupCdnEnabled: Boolean) = DiagnosisPrefsSnapshot(
        defaultQuality = QualityTier.FULL_HD,
        codecIds = setOf(VideoCodec.AVC.storageId),
        codecPreference = listOf(VideoCodec.AVC),
        backupCdnEnabled = backupCdnEnabled,
    )
}
