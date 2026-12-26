package com.videobrowsing.honeysuckle.core.data.playback

import com.videobrowsing.honeysuckle.core.common.HsyResult
import com.videobrowsing.honeysuckle.core.model.CdnProbeResult
import com.videobrowsing.honeysuckle.core.model.PlayUrlInspection

/** 播放诊断的读口:取原始取流快照,并探测 CDN 地址是否可达 */
interface PlaybackDiagnosticsRepository {

    suspend fun inspect(bvid: String, cid: Long): HsyResult<PlayUrlInspection>

    suspend fun probeCdn(url: String, bvid: String): CdnProbeResult
}
