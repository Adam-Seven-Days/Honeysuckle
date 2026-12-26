package com.videobrowsing.honeysuckle.feature.diagnostics

import com.videobrowsing.honeysuckle.core.model.MediaTrack
import com.videobrowsing.honeysuckle.core.model.PlayUrlInspection
import com.videobrowsing.honeysuckle.core.model.PlayUrlTrackInspection
import com.videobrowsing.honeysuckle.core.model.Playback
import com.videobrowsing.honeysuckle.core.model.TrackUrlIssue
import com.videobrowsing.honeysuckle.core.model.VideoCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PlaybackDiagnosisTest {

    @Test
    fun healthyPlaybackIsOk() {
        val avc1080 = videoTrack(codec = VideoCodec.AVC, qualityId = 80, heightPx = 1080)
        val audio = audioTrack()
        val inspection = inspectionOf(
            videos = listOf(avc1080),
            audios = listOf(audio),
            playback = playbackOf(videoTracks = listOf(avc1080.toMedia()), audioTracks = listOf(audio.toMedia())),
        )

        val result = evaluatePlaybackDiagnosis(
            inspection = inspection,
            defaultQualityId = "1080p",
            videoCodecIds = setOf("avc"),
            isTrackPlayable = { true },
        )

        assertEquals(DiagnosisCategory.OK, result.primaryCategory)
        assertEquals(DiagnosisCategory.OK, result.overallCategory)
        assertEquals(80, result.resolvedQualityId)
        assertEquals("1080P", result.resolvedQualityLabel)
        assertNotNull(result.selected)
        assertEquals(VideoCodec.AVC.codecid, result.selected.video.codecid)
        assertEquals(listOf(VideoCodec.AVC), result.codecPreference)
    }

    @Test
    fun missingDashIsPlatformApi() {
        val inspection = PlayUrlInspection(
            hasDash = false,
            durationMs = 0L,
            videoCodecid = 0,
            isPreview = false,
            videos = emptyList(),
            audios = emptyList(),
            playback = Playback(durationMs = 0L),
        )

        val result = evaluatePlaybackDiagnosis(
            inspection = inspection,
            defaultQualityId = "auto",
            videoCodecIds = setOf("avc"),
            isTrackPlayable = { true },
        )

        assertEquals(DiagnosisCategory.PLATFORM_API, result.primaryCategory)
        assertNull(result.selected)
    }

    @Test
    fun dashWithoutVideoIsPlatformApi() {
        val audio = audioTrack()
        val playback = Playback(durationMs = 1000L, audioTracks = listOf(audio.toMedia()))
        val inspection = inspectionOf(
            videos = emptyList(),
            audios = listOf(audio),
            playback = playback,
        )

        val result = evaluatePlaybackDiagnosis(
            inspection = inspection,
            defaultQualityId = "auto",
            videoCodecIds = setOf("avc"),
            isTrackPlayable = { true },
        )

        assertEquals(DiagnosisCategory.PLATFORM_API, result.primaryCategory)
    }

    @Test
    fun allUrlsRejectedIsCdnFilter() {
        val rejected = videoTrack().copy(urlIssue = TrackUrlIssue.HOST_NOT_ALLOWED, acceptedUrl = null)
        val audio = audioTrack()
        val inspection = inspectionOf(
            videos = listOf(rejected),
            audios = listOf(audio),
            playback = Playback(durationMs = 1000L, audioTracks = listOf(audio.toMedia())),
        )

        val result = evaluatePlaybackDiagnosis(
            inspection = inspection,
            defaultQualityId = "auto",
            videoCodecIds = setOf("avc"),
            isTrackPlayable = { true },
        )

        assertEquals(DiagnosisCategory.CDN_FILTER, result.primaryCategory)
        val report = DiagnosticsReport(
            bvid = "BV1GJ411x7h7",
            inspection = inspection,
            diagnosis = result,
            category = result.primaryCategory,
        )
        val narrative = narrativeOf(report)
        assertEquals("本机白名单拦掉了平台下发的 视频轨", narrative.title)
    }

    @Test
    fun noDecodableTrackIsDecoder() {
        val avc1080 = videoTrack(codec = VideoCodec.AVC, qualityId = 80, heightPx = 1080)
        val audio = audioTrack()
        val playback = Playback(
            durationMs = 1000L,
            videoTracks = listOf(avc1080.toMedia()),
            audioTracks = listOf(audio.toMedia()),
        )
        val inspection = inspectionOf(
            videos = listOf(avc1080),
            audios = listOf(audio),
            playback = playback,
        )

        val result = evaluatePlaybackDiagnosis(
            inspection = inspection,
            defaultQualityId = "1080p",
            videoCodecIds = setOf("avc"),
            isTrackPlayable = { false },
        )

        assertEquals(DiagnosisCategory.DECODER, result.primaryCategory)
        assertEquals(false, result.videoVerdicts.single().decodable)
    }

    @Test
    fun codecNotSelectedIsCodecSetting() {
        val hevc1080 = videoTrack(codec = VideoCodec.HEVC, qualityId = 80, heightPx = 1080)
        val audio = audioTrack()
        val playback = Playback(
            durationMs = 1000L,
            videoTracks = listOf(hevc1080.toMedia()),
            audioTracks = listOf(audio.toMedia()),
        )
        val inspection = inspectionOf(
            videos = listOf(hevc1080),
            audios = listOf(audio),
            playback = playback,
        )

        val result = evaluatePlaybackDiagnosis(
            inspection = inspection,
            defaultQualityId = "1080p",
            videoCodecIds = setOf("avc"),
            isTrackPlayable = { true },
        )

        assertEquals(DiagnosisCategory.CODEC_SETTING, result.primaryCategory)
        assertEquals(false, result.videoVerdicts.single().codecAllowed)
    }

    @Test
    fun missingAudioIsAudioMissing() {
        val avc1080 = videoTrack(codec = VideoCodec.AVC, qualityId = 80, heightPx = 1080)
        val playback = Playback(durationMs = 1000L, videoTracks = listOf(avc1080.toMedia()))
        val inspection = inspectionOf(
            videos = listOf(avc1080),
            audios = emptyList(),
            playback = playback,
        )

        val result = evaluatePlaybackDiagnosis(
            inspection = inspection,
            defaultQualityId = "1080p",
            videoCodecIds = setOf("avc"),
            isTrackPlayable = { true },
        )

        assertEquals(DiagnosisCategory.AUDIO_MISSING, result.primaryCategory)
    }

    @Test
    fun rejectedAudioIsCdnFilter() {
        val avc1080 = videoTrack(codec = VideoCodec.AVC, qualityId = 80, heightPx = 1080)
        val rejectedAudio = audioTrack().copy(urlIssue = TrackUrlIssue.HOST_NOT_ALLOWED, acceptedUrl = null)
        val playback = Playback(durationMs = 1000L, videoTracks = listOf(avc1080.toMedia()))
        val inspection = inspectionOf(
            videos = listOf(avc1080),
            audios = listOf(rejectedAudio),
            playback = playback,
        )

        val result = evaluatePlaybackDiagnosis(
            inspection = inspection,
            defaultQualityId = "1080p",
            videoCodecIds = setOf("avc"),
            isTrackPlayable = { true },
        )

        assertEquals(DiagnosisCategory.CDN_FILTER, result.primaryCategory)
    }

    @Test
    fun manualQualityFailureSurfacedInOverallCategory() {
        val avc1080 = videoTrack(codec = VideoCodec.AVC, qualityId = 80, heightPx = 1080)
        val hevc720 = videoTrack(codec = VideoCodec.HEVC, qualityId = 64, heightPx = 720)
        val audio = audioTrack()
        val playback = Playback(
            durationMs = 1000L,
            videoTracks = listOf(avc1080.toMedia(), hevc720.toMedia()),
            audioTracks = listOf(audio.toMedia()),
        )
        val inspection = inspectionOf(
            videos = listOf(avc1080, hevc720),
            audios = listOf(audio),
            playback = playback,
        )

        val result = evaluatePlaybackDiagnosis(
            inspection = inspection,
            defaultQualityId = "1080p",
            videoCodecIds = setOf("avc"),
            isTrackPlayable = { true },
        )

        assertEquals(DiagnosisCategory.OK, result.primaryCategory)
        assertEquals(DiagnosisCategory.CODEC_SETTING, result.overallCategory)
        val failed = result.qualityChecks.single { it.failure != null }
        assertEquals(64, failed.qualityId)
        assertEquals(DiagnosisCategory.CODEC_SETTING, failed.failure)
    }

    @Test
    fun codecPreferenceOrderFollowsSettings() {
        val hevc1080 = videoTrack(codec = VideoCodec.HEVC, qualityId = 80, heightPx = 1080)
        val avc1080 = videoTrack(codec = VideoCodec.AVC, qualityId = 80, heightPx = 1080)
        val audio = audioTrack()
        val playback = Playback(
            durationMs = 1000L,
            videoTracks = listOf(avc1080.toMedia(), hevc1080.toMedia()),
            audioTracks = listOf(audio.toMedia()),
        )
        val inspection = inspectionOf(
            videos = listOf(avc1080, hevc1080),
            audios = listOf(audio),
            playback = playback,
        )

        val result = evaluatePlaybackDiagnosis(
            inspection = inspection,
            defaultQualityId = "auto",
            videoCodecIds = setOf("avc", "hevc"),
            isTrackPlayable = { true },
        )

        assertEquals(listOf(VideoCodec.HEVC, VideoCodec.AVC), result.codecPreference)
        assertEquals(VideoCodec.HEVC.codecid, result.selected?.video?.codecid)
    }
}

internal fun videoTrack(
    codec: VideoCodec = VideoCodec.AVC,
    qualityId: Int = 80,
    heightPx: Int = 1080,
    widthPx: Int = 1920,
    bandwidthBps: Long = 2_000_000L,
): PlayUrlTrackInspection = PlayUrlTrackInspection(
    qualityId = qualityId,
    codecs = codec.name.lowercase(),
    mimeType = codec.mimeType,
    widthPx = widthPx,
    heightPx = heightPx,
    bandwidthBps = bandwidthBps,
    codecid = codec.codecid,
    host = "upos-sz-mirrorcos.bilivideo.com",
    urlIssue = TrackUrlIssue.NONE,
    backupHosts = listOf("upos-sz-mirrorali.bilivideo.com"),
    acceptedUrl = "https://upos-sz-mirrorcos.bilivideo.com/video-$qualityId.m4s?sign=secret",
)

internal fun audioTrack(): PlayUrlTrackInspection = PlayUrlTrackInspection(
    qualityId = 30280,
    codecs = "mp4a",
    mimeType = "audio/mp4",
    widthPx = 0,
    heightPx = 0,
    bandwidthBps = 192_000L,
    codecid = 0,
    host = "upos-sz-mirrorcos.bilivideo.com",
    urlIssue = TrackUrlIssue.NONE,
    backupHosts = emptyList(),
    acceptedUrl = "https://upos-sz-mirrorcos.bilivideo.com/audio.m4s?sign=secret",
)

internal fun PlayUrlTrackInspection.toMedia(): MediaTrack = MediaTrack(
    url = acceptedUrl.orEmpty(),
    qualityId = qualityId,
    codecs = codecs,
    mimeType = mimeType,
    bandwidthBps = bandwidthBps,
    widthPx = widthPx,
    heightPx = heightPx,
    codecid = codecid,
)

internal fun inspectionOf(
    videos: List<PlayUrlTrackInspection>,
    audios: List<PlayUrlTrackInspection>,
    playback: Playback,
): PlayUrlInspection = PlayUrlInspection(
    hasDash = true,
    durationMs = playback.durationMs,
    videoCodecid = VideoCodec.AVC.codecid,
    isPreview = false,
    videos = videos,
    audios = audios,
    playback = playback,
)

internal fun playbackOf(
    videoTracks: List<MediaTrack> = emptyList(),
    audioTracks: List<MediaTrack> = emptyList(),
): Playback = Playback(durationMs = 1000L, videoTracks = videoTracks, audioTracks = audioTracks)
