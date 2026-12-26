package com.videobrowsing.honeysuckle.feature.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.videobrowsing.honeysuckle.core.common.AppError
import com.videobrowsing.honeysuckle.core.common.HsyResult
import com.videobrowsing.honeysuckle.core.common.userMessage
import com.videobrowsing.honeysuckle.core.data.detail.VideoDetailRepository
import com.videobrowsing.honeysuckle.core.data.playback.PlaybackDiagnosticsRepository
import com.videobrowsing.honeysuckle.core.datastore.general.AppPreferenceStore
import com.videobrowsing.honeysuckle.core.datastore.general.AppPreferences
import com.videobrowsing.honeysuckle.core.model.MediaTrack
import com.videobrowsing.honeysuckle.core.model.PlayUrlInspection
import com.videobrowsing.honeysuckle.core.model.QualityTier
import com.videobrowsing.honeysuckle.core.model.VideoAccessType
import com.videobrowsing.honeysuckle.core.model.VideoCodec
import com.videobrowsing.honeysuckle.core.model.VideoDetail
import com.videobrowsing.honeysuckle.core.model.VideoPart
import com.videobrowsing.honeysuckle.core.network.url.preferNonPcdnUrls
import com.videobrowsing.honeysuckle.core.player.VideoCodecSupport
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val MESSAGE_LINGER_MS = 3_000L

/** 单条轨最多探测 1 个主地址 + 4 个备用地址,避免备用列表很长时把诊断拖慢 */
private const val MAX_PROBE_CANDIDATES = 5
private const val STAGE_DETAIL = "获取视频详情"
private const val STAGE_PART = "解析视频分 P"
private const val STAGE_PLAYURL = "获取播放地址 (playurl)"
private const val INVALID_INPUT_MESSAGE = "未找到合法 BV 号，请输入 BV 号或视频链接"

data class PlaybackDiagnosticsUiState(
    val input: String = "",
    val running: Boolean = false,
    val inputError: String? = null,
    val report: DiagnosticsReport? = null,
    val message: String? = null,
)

/**
 * 播放诊断页的检测流程。
 *
 * 顺序固定为:读本机偏好 → 取视频详情拿 cid → 取原始 playurl 并保留被 URL 校验拦下的轨 →
 * 按线上选轨规则推演 → 对选中的（或失败时首个可用的）音视频主轨做 1KB Range 探测。
 * 任一步失败都落成一份可解释、可复制的报告，不靠抛异常把页面留成空白。
 */
@HiltViewModel
class PlaybackDiagnosticsViewModel @Inject constructor(
    private val videoDetailRepository: VideoDetailRepository,
    private val diagnosticsRepository: PlaybackDiagnosticsRepository,
    private val appPreferenceStore: AppPreferenceStore,
) : ViewModel() {

    private val mutableState = MutableStateFlow(PlaybackDiagnosticsUiState())
    val state: StateFlow<PlaybackDiagnosticsUiState> = mutableState.asStateFlow()

    private var diagnosisJob: Job? = null
    private var messageJob: Job? = null

    fun onInputChange(value: String) {
        mutableState.update { it.copy(input = value, inputError = null, report = null) }
    }

    fun onStart() {
        val current = mutableState.value
        if (current.running) return
        val target = parseDiagnosisTarget(current.input)
        if (target == null) {
            mutableState.update { it.copy(inputError = INVALID_INPUT_MESSAGE, report = null) }
            return
        }
        diagnosisJob?.cancel()
        mutableState.update { it.copy(running = true, inputError = null, report = null, message = null) }
        diagnosisJob = viewModelScope.launch {
            val report = diagnose(target)
            mutableState.update { it.copy(running = false, report = report) }
        }
    }

    fun onReportCopied() {
        showMessage("诊断报告已复制到剪贴板")
    }

    private suspend fun diagnose(target: DiagnosisTarget): DiagnosticsReport {
        val snapshot = appPreferenceStore.preferences.first().toSnapshot()
        return when (val result = videoDetailRepository.detail(target.bvid)) {
            is HsyResult.Success -> diagnoseWithDetail(target, result.value, snapshot)
            is HsyResult.Failure -> failureReport(target.bvid, STAGE_DETAIL, result.error, snapshot)
        }
    }

    private suspend fun diagnoseWithDetail(
        target: DiagnosisTarget,
        detail: VideoDetail,
        snapshot: DiagnosisPrefsSnapshot,
    ): DiagnosticsReport {
        val part = selectPart(detail.parts, target.part)
        if (part == null || part.cid <= 0L) {
            val message = if (part == null) "详情未返回分 P 信息" else "分 P cid 非法：${part.cid}"
            return partFailureReport(target.bvid, detail, message, snapshot)
        }
        val partLabel = "P${part.index} ${part.title}".trim()
        return when (val result = diagnosticsRepository.inspect(target.bvid, part.cid)) {
            is HsyResult.Failure -> failureReport(
                bvid = target.bvid,
                stage = STAGE_PLAYURL,
                error = result.error,
                prefs = snapshot,
                title = detail.brief.title,
                cid = part.cid,
                partLabel = partLabel,
                accessNote = accessNoteOf(detail),
            )

            is HsyResult.Success -> buildSuccessReport(target, detail, part, snapshot, result.value)
        }
    }

    private suspend fun buildSuccessReport(
        target: DiagnosisTarget,
        detail: VideoDetail,
        part: VideoPart,
        snapshot: DiagnosisPrefsSnapshot,
        inspection: PlayUrlInspection,
    ): DiagnosticsReport {
        val partLabel = "P${part.index} ${part.title}".trim()
        val diagnosis = withContext(Dispatchers.Default) {
            evaluatePlaybackDiagnosis(
                inspection = inspection,
                defaultQualityId = snapshot.defaultQuality.storageId,
                videoCodecIds = snapshot.codecIds,
                isTrackPlayable = VideoCodecSupport::isTrackPlayable,
            )
        }
        val targets = probeTargetsOf(inspection, diagnosis)
        val probes = probeTracks(target.bvid, targets, snapshot.preferNonPcdnEnabled)
        return DiagnosticsReport(
            bvid = target.bvid,
            title = detail.brief.title,
            cid = part.cid,
            partLabel = partLabel,
            accessNote = accessNoteWithPreview(accessNoteOf(detail), detail, inspection),
            prefs = snapshot,
            inspection = inspection,
            diagnosis = diagnosis,
            videoProbe = probes.video.firstOrNull()?.probe,
            audioProbe = probes.audio.firstOrNull()?.probe,
            videoProbeHost = targets.videoHost,
            audioProbeHost = targets.audioHost,
            videoCandidates = probes.video,
            audioCandidates = probes.audio,
            category = classifyCategory(
                diagnosis = diagnosis,
                videoCandidates = probes.video,
                audioCandidates = probes.audio,
                backupCdnEnabled = snapshot.backupCdnEnabled,
            ),
        )
    }

    /** 主轨道与备用地址都要探:只探主地址会把"主节点 503、备用节点可用"误报成整条 CDN 不可达 */
    private suspend fun probeTracks(bvid: String, targets: ProbeTargets, preferNonPcdn: Boolean): ProbeBundle =
        coroutineScope {
            val video = async { probeTrackCandidates(bvid, targets.video, preferNonPcdn) }
            val audio = async { probeTrackCandidates(bvid, targets.audio, preferNonPcdn) }
            ProbeBundle(video = video.await(), audio = audio.await())
        }

    private suspend fun probeTrackCandidates(
        bvid: String,
        track: MediaTrack?,
        preferNonPcdn: Boolean,
    ): List<CdnCandidateProbe> {
        if (track == null) return emptyList()
        val rawUrls = (listOf(track.url) + track.backupUrls)
            .filter { it.isNotBlank() }
            .distinct()
        // 与播放器同口径:开了「优先非 PCDN」就把非 PCDN 地址排前,第一项即播放器会先用的地址
        val ordered = if (preferNonPcdn) preferNonPcdnUrls(rawUrls) else rawUrls
        val urls = ordered.take(MAX_PROBE_CANDIDATES)
        return coroutineScope {
            urls.mapIndexed { index, url ->
                async {
                    CdnCandidateProbe(
                        host = url.toHttpUrlOrNull()?.host ?: "未知",
                        backup = index > 0,
                        probe = diagnosticsRepository.probeCdn(url, bvid),
                    )
                }
            }.awaitAll()
        }
    }

    private fun showMessage(text: String) {
        messageJob?.cancel()
        mutableState.update { it.copy(message = text) }
        messageJob = viewModelScope.launch {
            delay(MESSAGE_LINGER_MS)
            mutableState.update { it.copy(message = null) }
        }
    }
}

private data class ProbeTargets(
    val video: MediaTrack?,
    val videoHost: String?,
    val audio: MediaTrack?,
    val audioHost: String?,
)

private data class ProbeBundle(val video: List<CdnCandidateProbe>, val audio: List<CdnCandidateProbe>)

private fun probeTargetsOf(inspection: PlayUrlInspection, diagnosis: PlaybackDiagnosis): ProbeTargets {
    val selectedVideo = diagnosis.selected?.video
    val video = selectedVideo ?: inspection.playback.videoTracks.firstOrNull()
    val videoHost = when {
        selectedVideo != null -> diagnosis.videoVerdicts.firstOrNull { it.selected }?.track?.host
        video != null -> inspection.videos.firstOrNull { it.acceptedUrl == video.url }?.host
        else -> null
    }
    val audio = diagnosis.selected?.audio ?: inspection.playback.audioTracks.maxByOrNull { it.bandwidthBps }
    val audioHost = audio?.let { track -> inspection.audios.firstOrNull { it.acceptedUrl == track.url }?.host }
    return ProbeTargets(video = video, videoHost = videoHost, audio = audio, audioHost = audioHost)
}

private fun AppPreferences.toSnapshot(): DiagnosisPrefsSnapshot = DiagnosisPrefsSnapshot(
    defaultQuality = QualityTier.fromStorageId(defaultQualityId),
    codecIds = videoCodecIds,
    codecPreference = VideoCodec.orderedSelection(videoCodecIds),
    backupCdnEnabled = backupCdnEnabled,
    preferNonPcdnEnabled = preferNonPcdnEnabled,
)

private fun selectPart(parts: List<VideoPart>, requested: Int): VideoPart? =
    parts.firstOrNull { it.index == requested } ?: parts.getOrNull(requested - 1) ?: parts.firstOrNull()

private fun failureReport(
    bvid: String,
    stage: String,
    error: AppError,
    prefs: DiagnosisPrefsSnapshot,
    title: String = "",
    cid: Long? = null,
    partLabel: String? = null,
    accessNote: String? = null,
): DiagnosticsReport = DiagnosticsReport(
    bvid = bvid,
    title = title,
    cid = cid,
    partLabel = partLabel,
    accessNote = accessNote,
    failedStage = stage,
    errorMessage = error.userMessage(),
    prefs = prefs,
    category = categoryOf(error),
)

private fun partFailureReport(
    bvid: String,
    detail: VideoDetail,
    message: String,
    prefs: DiagnosisPrefsSnapshot,
): DiagnosticsReport = DiagnosticsReport(
    bvid = bvid,
    title = detail.brief.title,
    accessNote = accessNoteOf(detail),
    failedStage = STAGE_PART,
    errorMessage = message,
    prefs = prefs,
    category = DiagnosisCategory.PLATFORM_API,
)

private fun categoryOf(error: AppError): DiagnosisCategory = when (error) {
    is AppError.Network -> DiagnosisCategory.NETWORK
    is AppError.Server -> DiagnosisCategory.PLATFORM_API
    is AppError.Decode -> DiagnosisCategory.PLATFORM_API
    is AppError.Auth -> DiagnosisCategory.PLATFORM_API
    AppError.RateLimited -> DiagnosisCategory.PLATFORM_API
    is AppError.Unknown -> DiagnosisCategory.PLATFORM_API
}

private fun accessNoteOf(detail: VideoDetail): String? {
    val notes = buildList {
        if (detail.brief.accessType != VideoAccessType.FREE) {
            add("视频权限：${detail.brief.accessType.label}")
        }
        if (detail.canWatch == false) {
            add("详情标记当前账号无完整观看权限，平台可能只返回试看片段")
        }
    }
    return notes.takeIf { it.isNotEmpty() }?.joinToString("；")
}

private fun accessNoteWithPreview(base: String?, detail: VideoDetail, inspection: PlayUrlInspection): String? {
    val restricted = detail.brief.accessType != VideoAccessType.FREE && detail.canWatch == false
    val preview = inspection.isPreview || restricted
    if (!preview) return base
    val note = "平台本次返回的是试看片段"
    return if (base.isNullOrBlank()) note else "$base；$note"
}
